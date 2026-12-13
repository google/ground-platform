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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.client.media.GrpcMediaUploadPreparer
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.remote.SeedUserDataService
import org.openforis.collectone.app.data.sync.OutboxDrainer
import org.openforis.collectone.app.data.sync.OutboxRecorder
import org.openforis.collectone.app.domain.model.CapturedScreenshot
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.model.FeedbackPlatform
import org.openforis.collectone.app.domain.repository.FEEDBACK_MEDIA_SURVEY_ID
import org.openforis.collectone.app.domain.repository.PendingMediaUpload
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.proto.feedback.FeedbackCategory as ProtoFeedbackCategory
import org.openforis.collectone.proto.feedback.FeedbackPlatform as ProtoFeedbackPlatform
import org.openforis.collectone.proto.feedback.FeedbackServiceServer
import org.openforis.collectone.proto.feedback.ListFeedbackRequest
import org.openforis.collectone.proto.feedback.ListFeedbackResponse
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadRequest
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadResponse
import org.openforis.collectone.proto.feedback.SubmitFeedbackRequest
import org.openforis.collectone.proto.feedback.SubmitFeedbackResponse
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewRequest
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewResponse

class FeedbackRepositoryImplTest {

  private class InMemoryAttachments : SubmissionAttachmentRepository {
    val saved = mutableListOf<Triple<String, String, List<MediaAttachment>>>()

    override suspend fun save(
      submissionId: String,
      surveyId: String,
      attachments: List<MediaAttachment>,
    ) {
      saved += Triple(submissionId, surveyId, attachments)
    }

    override suspend fun attachmentsOf(submissionId: String): List<MediaAttachment> =
      saved.filter { it.first == submissionId }.flatMap { it.third }

    override suspend fun pendingUploads(): List<PendingMediaUpload> = emptyList()

    override suspend fun markUploaded(submissionId: String, fileName: String) = Unit

    override suspend fun delete(submissionId: String) {
      saved.removeAll { it.first == submissionId }
    }

    override suspend fun deleteAll() {
      saved.clear()
    }
  }

  @Test
  fun submit_queuesFeedbackMutationAndSavesOptionalScreenshot() = runTest {
    val store = InMemoryLocalStore()
    val attachments = InMemoryAttachments()
    var queuedNotifications = 0
    val repo =
      FeedbackRepositoryImpl(
        store = store,
        outbox = OutboxRecorder(newId = { "mut-1" }),
        attachments = attachments,
        onFeedbackQueued = { queuedNotifications++ },
        newFeedbackId = { "fb-001" },
      )
    val screenshotBytes = byteArrayOf(1, 2, 3, 4, 5)
    val expectedSha = screenshotBytes.toByteString().sha256().hex()

    val feedbackId =
      repo.submit(
        FeedbackDraft(
          category = FeedbackCategory.BUG,
          description = "Search bar freezes",
          uiElementId = "mobile.map.search_bar",
          diagnostics =
            DeviceDiagnostics(
              deviceName = "Pixel 8",
              osVersion = "Android 15 (API 35)",
              appVersion = "2.1.0",
              platform = FeedbackPlatform.ANDROID,
              buildNumber = "a1b2c3d",
            ),
          screenshot = CapturedScreenshot(bytes = screenshotBytes, mimeType = "image/jpeg"),
        )
      )

    assertEquals("fb-001", feedbackId)
    assertEquals(1, queuedNotifications)

    val outbox = store.transaction { outbox() }
    assertEquals(1, outbox.size)
    val entry = outbox.single()
    assertEquals(MutationTarget.Feedback, entry.target)
    val payload = entry.payload as MutationPayload.Feedback
    assertEquals("fb-001", payload.mutation.feedback_id)
    assertEquals(ProtoFeedbackCategory.FEEDBACK_CATEGORY_BUG, payload.mutation.category)
    assertEquals("Search bar freezes", payload.mutation.description)
    assertEquals("mobile.map.search_bar", payload.mutation.ui_element_id)
    assertEquals(expectedSha, payload.mutation.screenshot_sha256)
    assertEquals("image/jpeg", payload.mutation.screenshot_mime_type)
    assertEquals("Pixel 8", payload.mutation.diagnostics?.device_name)
    assertEquals(
      ProtoFeedbackPlatform.FEEDBACK_PLATFORM_ANDROID,
      payload.mutation.diagnostics?.platform,
    )
    assertEquals("a1b2c3d", payload.mutation.diagnostics?.build_number)

    assertEquals(1, attachments.saved.size)
    val (savedId, savedSurveyId, savedFiles) = attachments.saved.single()
    assertEquals("fb-001", savedId)
    assertEquals(FEEDBACK_MEDIA_SURVEY_ID, savedSurveyId)
    assertEquals(1, savedFiles.size)
    assertEquals("image/jpeg", savedFiles.single().mimeType)
  }

  @Test
  fun submit_withoutScreenshot_skipsAttachmentStorage() = runTest {
    val store = InMemoryLocalStore()
    val attachments = InMemoryAttachments()
    val repo =
      FeedbackRepositoryImpl(
        store = store,
        attachments = attachments,
        newFeedbackId = { "fb-002" },
      )

    repo.submit(
      FeedbackDraft(
        category = FeedbackCategory.IMPROVEMENT,
        description = "Add larger font option",
        uiElementId = "mobile.settings.theme_toggle",
        diagnostics = DeviceDiagnostics("Pixel 8", "Android 15", "2.1.0"),
        screenshot = null,
      )
    )

    assertTrue(attachments.saved.isEmpty())
    val payload = store.transaction { outbox().single().payload as MutationPayload.Feedback }
    assertEquals("", payload.mutation.screenshot_sha256)
    assertEquals(ProtoFeedbackCategory.FEEDBACK_CATEGORY_IMPROVEMENT, payload.mutation.category)
  }

  @Test
  fun submit_rejectsBlankDescription() = runTest {
    val repo = FeedbackRepositoryImpl(store = InMemoryLocalStore())
    assertFailsWith<IllegalArgumentException> {
      repo.submit(
        FeedbackDraft(
          category = FeedbackCategory.BUG,
          description = "   ",
          uiElementId = "mobile.map.search_bar",
          diagnostics = DeviceDiagnostics("Pixel 8", "Android 15", "2.1.0"),
        )
      )
    }
  }

  @Test
  fun outboxDrainer_sendsFeedbackMutationAndClearsOutbox() = runTest {
    val store = InMemoryLocalStore()
    val repo = FeedbackRepositoryImpl(store = store, newFeedbackId = { "fb-003" })
    repo.submit(
      FeedbackDraft(
        category = FeedbackCategory.BUG,
        description = "Offline crash",
        uiElementId = "mobile.form.submit_button",
        diagnostics = DeviceDiagnostics("Pixel 8", "Android 15", "2.1.0"),
      )
    )

    val received = mutableListOf<SubmitFeedbackRequest>()
    val preparedMedia = mutableListOf<PrepareFeedbackMediaUploadRequest>()
    val fakeFeedbackService =
      object : FeedbackServiceServer {
        override suspend fun SubmitFeedback(
          request: SubmitFeedbackRequest
        ): SubmitFeedbackResponse {
          received += request
          return SubmitFeedbackResponse()
        }

        override suspend fun PrepareFeedbackMediaUpload(
          request: PrepareFeedbackMediaUploadRequest
        ): PrepareFeedbackMediaUploadResponse {
          preparedMedia += request
          return PrepareFeedbackMediaUploadResponse(
            upload_url = "https://upload.example/fb",
            media_uri = "gs://bucket/feedback/${request.sha256_hash}",
            already_exists = false,
          )
        }

        override suspend fun ListFeedback(request: ListFeedbackRequest): ListFeedbackResponse =
          ListFeedbackResponse()

        override suspend fun UpdateFeedbackReview(
          request: UpdateFeedbackReviewRequest
        ): UpdateFeedbackReviewResponse = UpdateFeedbackReviewResponse()
      }

    val seed = SeedUserDataService()
    val grpcClient =
      CollectOneGrpcClient(
        surveyService = seed,
        organizationService = seed,
        libraryService = seed,
        dataService = seed,
        syncService = seed,
        feedbackService = fakeFeedbackService,
      )
    val drainer = OutboxDrainer(store = store, grpcClient = grpcClient)
    val result = drainer.drain()

    assertEquals(1, result.sent)
    assertEquals(0, result.rejected)
    assertTrue(store.transaction { outbox().isEmpty() })
    assertEquals(1, received.size)
    assertEquals("fb-003", received.single().mutations.single().feedback_id)

    val preparer = GrpcMediaUploadPreparer(grpcClient)
    val prepared =
      preparer.prepare(
        PendingMediaUpload(
          submissionId = "fb-003",
          surveyId = FEEDBACK_MEDIA_SURVEY_ID,
          fileName = "feedback_fb-003.jpg",
          mimeType = "image/jpeg",
          sha256 = "a".repeat(64),
          sizeBytes = 512L,
          content =
            org.openforis.collectone.core.forms.media.InMemoryMediaContent(
              okio.ByteString.of(1, 2, 3)
            ),
        )
      )
    assertEquals("https://upload.example/fb", prepared.uploadUrl)
    assertEquals(1, preparedMedia.size)
    assertEquals("fb-003", preparedMedia.single().feedback_id)
  }
}
