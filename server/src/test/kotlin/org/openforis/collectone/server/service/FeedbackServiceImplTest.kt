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
package org.openforis.collectone.server.service

import com.squareup.wire.Instant
import io.grpc.Status
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.openforis.collectone.proto.feedback.DeviceDiagnostics
import org.openforis.collectone.proto.feedback.FeedbackCategory
import org.openforis.collectone.proto.feedback.FeedbackMutation
import org.openforis.collectone.proto.feedback.FeedbackPlatform
import org.openforis.collectone.proto.feedback.FeedbackPriority
import org.openforis.collectone.proto.feedback.FeedbackReviewStatus
import org.openforis.collectone.proto.feedback.ListFeedbackRequest
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadRequest
import org.openforis.collectone.proto.feedback.SubmitFeedbackRequest
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewRequest
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.media.MediaStore

class FeedbackServiceImplTest {

  private class FakeMediaStore : MediaStore {
    val sizes = mutableMapOf<String, Long>()

    override suspend fun sizeOf(key: String): Long? = sizes[key]

    override suspend fun uploadUrl(key: String, contentType: String): String =
      "https://storage.example/upload/$key?ct=$contentType"

    override suspend fun downloadUrl(key: String): String = "https://storage.example/download/$key"

    override fun uriOf(key: String): String = "gs://test-bucket/$key"

    override fun keyOf(uri: String): String? =
      uri.removePrefix("gs://test-bucket/").takeIf { it != uri }

    override suspend fun delete(key: String) {
      sizes.remove(key)
    }
  }

  private val caller =
    Caller(
      userId = "user-feedback-1",
      email = "user@example.com",
      emailVerified = true,
      displayName = "Alex Tester",
    )

  private fun sampleMutation(
    feedbackId: String = "00000000-0000-0000-0000-000000000001",
    clientSeq: Long = 1L,
    screenshotSha256: String = "",
    screenshotMimeType: String = "",
    anonymous: Boolean = false,
  ) =
    FeedbackMutation(
      feedback_id = feedbackId,
      category = FeedbackCategory.FEEDBACK_CATEGORY_BUG,
      description = "Map layers button does not open sheet",
      ui_element_id = "mobile.map.layers_button",
      diagnostics =
        DeviceDiagnostics(
          device_name = "Pixel 8",
          os_version = "Android 15 (API 35)",
          app_version = "2.1.0",
          platform = FeedbackPlatform.FEEDBACK_PLATFORM_ANDROID,
          build_number = "a1b2c3d",
        ),
      screenshot_sha256 = screenshotSha256,
      screenshot_mime_type = screenshotMimeType,
      mutation_id = "mut-$clientSeq",
      client_id = "client-1",
      client_seq = clientSeq,
      anonymous = anonymous,
    )

  @Test
  fun submitFeedback_persistsReportAndDeduplicatesReplay() = runTest {
    val store = InMemoryDataStore()
    val media = FakeMediaStore()
    val service = FeedbackServiceImpl(store, media)
    val sha = "a".repeat(64)

    withContext(CallerElement(caller)) {
      val first =
        service.SubmitFeedback(
          SubmitFeedbackRequest(
            mutations =
              listOf(sampleMutation(screenshotSha256 = sha, screenshotMimeType = "image/jpeg"))
          )
        )
      assertEquals(1, first.results.size)
      assertFalse(first.results.single().duplicate)

      val replay =
        service.SubmitFeedback(
          SubmitFeedbackRequest(
            mutations =
              listOf(sampleMutation(screenshotSha256 = sha, screenshotMimeType = "image/jpeg"))
          )
        )
      assertEquals(1, replay.results.size)
      assertTrue(replay.results.single().duplicate)
    }

    val reports = store.read { it.feedbackReports() }
    assertEquals(1, reports.size)
    val stored = reports.single()
    assertEquals("mobile.map.layers_button", stored.ui_element_id)
    assertEquals("user-feedback-1", stored.reporter_user_id)
    assertEquals("user@example.com", stored.reporter_email)
    assertEquals("Alex Tester", stored.reporter_name)
    assertFalse(stored.anonymous)
    assertEquals("gs://test-bucket/feedback/$sha", stored.screenshot_media_uri)
    assertEquals("Pixel 8", stored.diagnostics?.device_name)
  }

  @Test
  fun submitFeedback_anonymousOmitsReporterIdentity() = runTest {
    val store = InMemoryDataStore()
    val service = FeedbackServiceImpl(store)

    withContext(CallerElement(caller)) {
      service.SubmitFeedback(
        SubmitFeedbackRequest(mutations = listOf(sampleMutation(anonymous = true)))
      )
    }

    val stored = store.read { it.feedbackReports() }.single()
    assertTrue(stored.anonymous)
    assertEquals("", stored.reporter_user_id)
    assertEquals("", stored.reporter_email)
    assertEquals("", stored.reporter_name)
  }

  @Test
  fun submitFeedback_rejectsBlankDescriptionOrUnspecifiedCategory() = runTest {
    val store = InMemoryDataStore()
    val service = FeedbackServiceImpl(store)

    withContext(CallerElement(caller)) {
      assertFailsWith<IllegalArgumentException> {
        service.SubmitFeedback(
          SubmitFeedbackRequest(mutations = listOf(sampleMutation().copy(description = "   ")))
        )
      }
      assertFailsWith<IllegalArgumentException> {
        service.SubmitFeedback(
          SubmitFeedbackRequest(
            mutations =
              listOf(
                sampleMutation().copy(category = FeedbackCategory.FEEDBACK_CATEGORY_UNSPECIFIED)
              )
          )
        )
      }
    }
  }

  @Test
  fun prepareFeedbackMediaUpload_returnsSignedUrlAndConfirmsExistingObject() = runTest {
    val store = InMemoryDataStore()
    val media = FakeMediaStore()
    val service = FeedbackServiceImpl(store, media)
    val sha = "b".repeat(64)
    val request =
      PrepareFeedbackMediaUploadRequest(
        feedback_id = "00000000-0000-0000-0000-000000000002",
        sha256_hash = sha,
        mime_type = "image/jpeg",
        byte_size = 4096L,
      )

    withContext(CallerElement(caller)) {
      val first = service.PrepareFeedbackMediaUpload(request)
      assertFalse(first.already_exists)
      assertTrue(first.upload_url.contains("feedback/$sha"))
      assertEquals("gs://test-bucket/feedback/$sha", first.media_uri)

      media.sizes["feedback/$sha"] = 4096L
      val confirmed = service.PrepareFeedbackMediaUpload(request)
      assertTrue(confirmed.already_exists)
      assertEquals("", confirmed.upload_url)
    }
  }

  @Test
  fun prepareFeedbackMediaUpload_withoutMediaStore_throwsUnimplemented() = runTest {
    val service = FeedbackServiceImpl(InMemoryDataStore(), mediaStore = null)
    val error =
      assertFailsWith<StatusException> {
        withContext(CallerElement(caller)) {
          service.PrepareFeedbackMediaUpload(
            PrepareFeedbackMediaUploadRequest(
              feedback_id = "00000000-0000-0000-0000-000000000002",
              sha256_hash = "c".repeat(64),
              mime_type = "image/png",
              byte_size = 100L,
            )
          )
        }
      }
    assertEquals(Status.Code.UNIMPLEMENTED, error.status.code)
  }

  private val adminCaller =
    Caller(
      userId = "admin-1",
      email = "admin@example.com",
      emailVerified = true,
      displayName = "Platform Admin",
      isAdmin = true,
    )

  @Test
  fun listAndUpdateFeedback_requiresPlatformAdmin() = runTest {
    val service = FeedbackServiceImpl(InMemoryDataStore(), FakeMediaStore())

    val listErr =
      assertFailsWith<StatusException> {
        withContext(CallerElement(caller)) { service.ListFeedback(ListFeedbackRequest()) }
      }
    assertEquals(Status.Code.PERMISSION_DENIED, listErr.status.code)

    val updateErr =
      assertFailsWith<StatusException> {
        withContext(CallerElement(caller)) {
          service.UpdateFeedbackReview(
            UpdateFeedbackReviewRequest(
              feedback_id = "00000000-0000-0000-0000-000000000001",
              review_status = FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_ACCEPTED,
            )
          )
        }
      }
    assertEquals(Status.Code.PERMISSION_DENIED, updateErr.status.code)
  }

  @Test
  fun listFeedback_filtersByDateRangeAndIncludesSignedScreenshotUrl() = runTest {
    val store = InMemoryDataStore()
    val media = FakeMediaStore()
    val service = FeedbackServiceImpl(store, media)
    val sha = "d".repeat(64)

    lateinit var firstTs: Instant
    lateinit var secondTs: Instant
    withContext(CallerElement(caller)) {
      firstTs =
        service
          .SubmitFeedback(
            SubmitFeedbackRequest(
              mutations =
                listOf(
                  sampleMutation(
                    feedbackId = "00000000-0000-0000-0000-000000000010",
                    clientSeq = 1L,
                    screenshotSha256 = sha,
                    screenshotMimeType = "image/jpeg",
                  )
                )
            )
          )
          .commit_timestamp!!
      secondTs =
        service
          .SubmitFeedback(
            SubmitFeedbackRequest(
              mutations =
                listOf(
                  sampleMutation(
                    feedbackId = "00000000-0000-0000-0000-000000000011",
                    clientSeq = 2L,
                  )
                )
            )
          )
          .commit_timestamp!!
    }

    withContext(CallerElement(adminCaller)) {
      val all = service.ListFeedback(ListFeedbackRequest()).entries
      assertEquals(2, all.size)
      assertEquals("00000000-0000-0000-0000-000000000011", all[0].report!!.feedback_id)
      assertEquals("00000000-0000-0000-0000-000000000010", all[1].report!!.feedback_id)
      assertEquals("https://storage.example/download/feedback/$sha", all[1].screenshot_download_url)

      val recentOnly = service.ListFeedback(ListFeedbackRequest(submitted_after = secondTs)).entries
      assertEquals(1, recentOnly.size)
      assertEquals("00000000-0000-0000-0000-000000000011", recentOnly.single().report!!.feedback_id)

      val olderOnly = service.ListFeedback(ListFeedbackRequest(submitted_before = firstTs)).entries
      assertEquals(1, olderOnly.size)
      assertEquals("00000000-0000-0000-0000-000000000010", olderOnly.single().report!!.feedback_id)
    }
  }

  @Test
  fun updateFeedbackReview_updatesStatusPriorityNotesAndPreservesSubmittedAt() = runTest {
    val store = InMemoryDataStore()
    val service = FeedbackServiceImpl(store, FakeMediaStore())
    val id = "00000000-0000-0000-0000-000000000020"

    withContext(CallerElement(caller)) {
      service.SubmitFeedback(SubmitFeedbackRequest(mutations = listOf(sampleMutation(id))))
    }
    val originalCommitTs = store.read { it.feedbackReport(id)!!.commit_timestamp }

    withContext(CallerElement(adminCaller)) {
      val accepted =
        service
          .UpdateFeedbackReview(
            UpdateFeedbackReviewRequest(
              feedback_id = id,
              review_status = FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_ACCEPTED,
              priority = FeedbackPriority.FEEDBACK_PRIORITY_P1,
              admin_notes = "  Reproduced on web console  ",
            )
          )
          .entry!!
          .report!!
      assertEquals(FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_ACCEPTED, accepted.review_status)
      assertEquals(FeedbackPriority.FEEDBACK_PRIORITY_P1, accepted.priority)
      assertEquals("Reproduced on web console", accepted.admin_notes)
      assertEquals("admin@example.com", accepted.reviewed_by_email)
      assertEquals(originalCommitTs, accepted.submitted_at)

      // Rejecting clears any previously set priority.
      val rejected =
        service
          .UpdateFeedbackReview(
            UpdateFeedbackReviewRequest(
              feedback_id = id,
              review_status = FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_REJECTED,
              priority = FeedbackPriority.FEEDBACK_PRIORITY_P0,
              admin_notes = "Duplicate",
            )
          )
          .entry!!
          .report!!
      assertEquals(FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_REJECTED, rejected.review_status)
      assertEquals(FeedbackPriority.FEEDBACK_PRIORITY_UNSPECIFIED, rejected.priority)
      assertEquals("Duplicate", rejected.admin_notes)
      assertEquals(originalCommitTs, rejected.submitted_at)
    }
  }

  @Test
  fun updateFeedbackReview_unknownId_throwsNotFound() = runTest {
    val service = FeedbackServiceImpl(InMemoryDataStore(), FakeMediaStore())
    val err =
      assertFailsWith<StatusException> {
        withContext(CallerElement(adminCaller)) {
          service.UpdateFeedbackReview(
            UpdateFeedbackReviewRequest(
              feedback_id = "00000000-0000-0000-0000-000000000099",
              review_status = FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_ACCEPTED,
            )
          )
        }
      }
    assertEquals(Status.Code.NOT_FOUND, err.status.code)
  }
}
