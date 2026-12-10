/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.app.data.repository

import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import okio.ByteString.Companion.toByteString
import openforis.collectone.v1.feedback.DeviceDiagnostics as ProtoDeviceDiagnostics
import openforis.collectone.v1.feedback.FeedbackCategory as ProtoFeedbackCategory
import openforis.collectone.v1.feedback.FeedbackMutation
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.sync.OutboxRecorder
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.repository.FEEDBACK_MEDIA_SURVEY_ID
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.core.forms.media.MediaAttachment

/**
 * Queues in-app feedback reports in [LocalStore]'s SQLDelight outbox as [FeedbackMutation] entries
 * and stores optional screenshots in [SubmissionAttachmentRepository] under
 * [FEEDBACK_MEDIA_SURVEY_ID] so `SyncCoordinator` and `MediaUploader` upload them once online.
 */
class FeedbackRepositoryImpl(
  private val store: LocalStore,
  private val outbox: OutboxRecorder = OutboxRecorder(),
  private val attachments: SubmissionAttachmentRepository? = null,
  private val onFeedbackQueued: () -> Unit = {},
  private val clock: Clock = Clock.System,
  private val newFeedbackId: () -> String = ::randomFeedbackId,
) : FeedbackRepository {

  override suspend fun submit(draft: FeedbackDraft): String {
    val description = draft.description.trim()
    require(description.isNotEmpty()) { "Feedback description is required" }
    val elementId = draft.uiElementId.trim()
    require(elementId.isNotEmpty()) { "UI element identifier is required" }

    val feedbackId = newFeedbackId()
    val screenshot = draft.screenshot
    var screenshotSha256 = ""
    var screenshotMimeType = ""
    if (screenshot != null && screenshot.bytes.isNotEmpty()) {
      val byteString = screenshot.bytes.toByteString()
      screenshotSha256 = byteString.sha256().hex()
      screenshotMimeType = screenshot.mimeType
      val extension = extensionForMime(screenshot.mimeType)
      attachments?.save(
        submissionId = feedbackId,
        surveyId = FEEDBACK_MEDIA_SURVEY_ID,
        attachments =
          listOf(
            MediaAttachment(
              fileName = "feedback_${feedbackId}.$extension",
              mimeType = screenshot.mimeType,
              bytes = byteString,
              capturedAtEpochMillis = clock.now().toEpochMilliseconds(),
              widthPx = screenshot.widthPx,
              heightPx = screenshot.heightPx,
            )
          ),
      )
    }

    val mutation =
      FeedbackMutation(
        feedback_id = feedbackId,
        category =
          when (draft.category) {
            FeedbackCategory.BUG -> ProtoFeedbackCategory.FEEDBACK_CATEGORY_BUG
            FeedbackCategory.IMPROVEMENT -> ProtoFeedbackCategory.FEEDBACK_CATEGORY_IMPROVEMENT
          },
        description = description,
        ui_element_id = elementId,
        diagnostics =
          ProtoDeviceDiagnostics(
            device_name = draft.diagnostics.deviceName,
            os_version = draft.diagnostics.osVersion,
            app_version = draft.diagnostics.appVersion,
          ),
        screenshot_sha256 = screenshotSha256,
        screenshot_mime_type = screenshotMimeType,
        anonymous = draft.anonymous,
      )

    store.transaction {
      outbox.record(
        tx = this,
        target = MutationTarget.Feedback,
        recordKey = "feedback/$feedbackId",
        payload = MutationPayload.Feedback(mutation),
      )
    }
    onFeedbackQueued()
    return feedbackId
  }

  private fun extensionForMime(mimeType: String): String =
    when (mimeType.lowercase()) {
      "image/png" -> "png"
      "image/webp" -> "webp"
      else -> "jpg"
    }

  companion object {
    @OptIn(ExperimentalUuidApi::class) fun randomFeedbackId(): String = Uuid.random().toString()
  }
}
