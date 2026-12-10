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

import io.grpc.Status
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import openforis.collectone.v1.feedback.DeviceDiagnostics
import openforis.collectone.v1.feedback.FeedbackCategory
import openforis.collectone.v1.feedback.FeedbackMutation
import openforis.collectone.v1.feedback.PrepareFeedbackMediaUploadRequest
import openforis.collectone.v1.feedback.SubmitFeedbackRequest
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
}
