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

import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import okio.ByteString.Companion.toByteString
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.mapper.toKotlinInstant
import org.openforis.collectone.app.data.mapper.toWireInstant
import org.openforis.collectone.app.data.sync.OutboxRecorder
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.model.FeedbackPlatform
import org.openforis.collectone.app.domain.model.FeedbackPriority
import org.openforis.collectone.app.domain.model.FeedbackReportItem
import org.openforis.collectone.app.domain.model.FeedbackReviewStatus
import org.openforis.collectone.app.domain.model.FeedbackReviewUpdate
import org.openforis.collectone.app.domain.repository.FEEDBACK_MEDIA_SURVEY_ID
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.proto.feedback.DeviceDiagnostics as ProtoDeviceDiagnostics
import org.openforis.collectone.proto.feedback.FeedbackCategory as ProtoFeedbackCategory
import org.openforis.collectone.proto.feedback.FeedbackMutation
import org.openforis.collectone.proto.feedback.FeedbackPlatform as ProtoFeedbackPlatform
import org.openforis.collectone.proto.feedback.FeedbackPriority as ProtoFeedbackPriority
import org.openforis.collectone.proto.feedback.FeedbackReportEntry
import org.openforis.collectone.proto.feedback.FeedbackReviewStatus as ProtoFeedbackReviewStatus
import org.openforis.collectone.proto.feedback.ListFeedbackRequest
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewRequest

/**
 * Queues in-app feedback reports in [LocalStore]'s SQLDelight outbox as [FeedbackMutation] entries
 * and stores optional screenshots in [SubmissionAttachmentRepository] under
 * [FEEDBACK_MEDIA_SURVEY_ID] so `SyncCoordinator` and `MediaUploader` upload them once online.
 */
class FeedbackRepositoryImpl(
  private val store: LocalStore,
  private val outbox: OutboxRecorder = OutboxRecorder(),
  private val attachments: SubmissionAttachmentRepository? = null,
  private val grpcClient: CollectOneGrpcClient? = null,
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
            platform = draft.diagnostics.platform.toProto(),
            build_number = draft.diagnostics.buildNumber,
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

  @Suppress("TooGenericExceptionCaught")
  override suspend fun listReports(
    submittedAfterEpochMillis: Long?,
    submittedBeforeEpochMillis: Long?,
  ): Result<List<FeedbackReportItem>> {
    val client =
      grpcClient ?: return Result.failure(IllegalStateException("User data service not configured"))
    return try {
      val response =
        client.listFeedback(
          ListFeedbackRequest(
            submitted_after =
              submittedAfterEpochMillis?.let { Instant.fromEpochMilliseconds(it).toWireInstant() },
            submitted_before =
              submittedBeforeEpochMillis?.let { Instant.fromEpochMilliseconds(it).toWireInstant() },
          )
        )
      Result.success(response.entries.mapNotNull { it.toDomain() })
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  @Suppress("TooGenericExceptionCaught")
  override suspend fun updateReview(
    feedbackId: String,
    update: FeedbackReviewUpdate,
  ): Result<FeedbackReportItem> {
    val client =
      grpcClient ?: return Result.failure(IllegalStateException("User data service not configured"))
    return try {
      val response =
        client.updateFeedbackReview(
          UpdateFeedbackReviewRequest(
            feedback_id = feedbackId,
            review_status = update.reviewStatus.toProto(),
            priority =
              if (update.reviewStatus == FeedbackReviewStatus.ACCEPTED) {
                update.priority.toProto()
              } else {
                ProtoFeedbackPriority.FEEDBACK_PRIORITY_UNSPECIFIED
              },
            admin_notes = update.adminNotes.trim(),
          )
        )
      val saved =
        response.entry?.toDomain()
          ?: return Result.failure(IllegalStateException("Server returned no updated report"))
      Result.success(saved)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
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

private fun FeedbackReportEntry.toDomain(): FeedbackReportItem? {
  val r = report ?: return null
  val submittedInstant = r.submitted_at ?: r.commit_timestamp ?: r.client_timestamp
  return FeedbackReportItem(
    feedbackId = r.feedback_id,
    category =
      when (r.category) {
        ProtoFeedbackCategory.FEEDBACK_CATEGORY_IMPROVEMENT -> FeedbackCategory.IMPROVEMENT
        else -> FeedbackCategory.BUG
      },
    description = r.description,
    uiElementId = r.ui_element_id,
    diagnostics =
      DeviceDiagnostics(
        deviceName = r.diagnostics?.device_name.orEmpty(),
        osVersion = r.diagnostics?.os_version.orEmpty(),
        appVersion = r.diagnostics?.app_version.orEmpty(),
        platform = r.diagnostics?.platform?.toDomain(),
        buildNumber = r.diagnostics?.build_number.orEmpty(),
      ),
    submittedAtEpochMillis = submittedInstant?.toKotlinInstant()?.toEpochMilliseconds() ?: 0L,
    anonymous = r.anonymous,
    reporterName = r.reporter_name,
    reporterEmail = r.reporter_email,
    screenshotDownloadUrl = screenshot_download_url,
    reviewStatus =
      when (r.review_status) {
        ProtoFeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_ACCEPTED -> FeedbackReviewStatus.ACCEPTED
        ProtoFeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_REJECTED -> FeedbackReviewStatus.REJECTED
        else -> FeedbackReviewStatus.PENDING
      },
    priority =
      when (r.priority) {
        ProtoFeedbackPriority.FEEDBACK_PRIORITY_P0 -> FeedbackPriority.P0
        ProtoFeedbackPriority.FEEDBACK_PRIORITY_P1 -> FeedbackPriority.P1
        ProtoFeedbackPriority.FEEDBACK_PRIORITY_P2 -> FeedbackPriority.P2
        else -> null
      },
    adminNotes = r.admin_notes,
    reviewedByEmail = r.reviewed_by_email,
    reviewedAtEpochMillis = r.reviewed_at?.toKotlinInstant()?.toEpochMilliseconds(),
  )
}

private fun FeedbackReviewStatus.toProto(): ProtoFeedbackReviewStatus =
  when (this) {
    FeedbackReviewStatus.PENDING -> ProtoFeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_PENDING
    FeedbackReviewStatus.ACCEPTED -> ProtoFeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_ACCEPTED
    FeedbackReviewStatus.REJECTED -> ProtoFeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_REJECTED
  }

private fun FeedbackPriority?.toProto(): ProtoFeedbackPriority =
  when (this) {
    FeedbackPriority.P0 -> ProtoFeedbackPriority.FEEDBACK_PRIORITY_P0
    FeedbackPriority.P1 -> ProtoFeedbackPriority.FEEDBACK_PRIORITY_P1
    FeedbackPriority.P2 -> ProtoFeedbackPriority.FEEDBACK_PRIORITY_P2
    null -> ProtoFeedbackPriority.FEEDBACK_PRIORITY_UNSPECIFIED
  }

private fun FeedbackPlatform?.toProto(): ProtoFeedbackPlatform =
  when (this) {
    FeedbackPlatform.WEB -> ProtoFeedbackPlatform.FEEDBACK_PLATFORM_WEB
    FeedbackPlatform.MOBILE_WEB -> ProtoFeedbackPlatform.FEEDBACK_PLATFORM_MOBILE_WEB
    FeedbackPlatform.IOS -> ProtoFeedbackPlatform.FEEDBACK_PLATFORM_IOS
    FeedbackPlatform.ANDROID -> ProtoFeedbackPlatform.FEEDBACK_PLATFORM_ANDROID
    null -> ProtoFeedbackPlatform.FEEDBACK_PLATFORM_UNSPECIFIED
  }

private fun ProtoFeedbackPlatform.toDomain(): FeedbackPlatform? =
  when (this) {
    ProtoFeedbackPlatform.FEEDBACK_PLATFORM_WEB -> FeedbackPlatform.WEB
    ProtoFeedbackPlatform.FEEDBACK_PLATFORM_MOBILE_WEB -> FeedbackPlatform.MOBILE_WEB
    ProtoFeedbackPlatform.FEEDBACK_PLATFORM_IOS -> FeedbackPlatform.IOS
    ProtoFeedbackPlatform.FEEDBACK_PLATFORM_ANDROID -> FeedbackPlatform.ANDROID
    ProtoFeedbackPlatform.FEEDBACK_PLATFORM_UNSPECIFIED -> null
  }
