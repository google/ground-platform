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
package org.openforis.collectone.server.media

import io.grpc.Status
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import openforis.collectone.v1.data.PrepareMediaUploadRequest

/** The media transfer RPCs' request checks and object naming ([MediaTransfers]). */
class MediaTransfersTest {
  /** Objects by key, as their sizes; URLs name the method and the key. */
  private class FakeStore : MediaStore {
    val sizes = mutableMapOf<String, Long>()

    override fun uriOf(key: String) = "fake://$key"

    override fun keyOf(uri: String) =
      uri.takeIf { it.startsWith("fake://") }?.removePrefix("fake://")

    override suspend fun sizeOf(key: String) = sizes[key]

    override suspend fun uploadUrl(key: String, contentType: String) = "PUT $key as $contentType"

    override suspend fun downloadUrl(key: String) = "GET $key"

    override suspend fun delete(key: String) {
      sizes.remove(key)
    }
  }

  private val store = FakeStore()
  private val transfers = MediaTransfers(store)
  private val sha = "ab".repeat(32)
  private val key = "surveys/$SURVEY/submissions/$SUBMISSION/$sha"

  private fun upload(
    surveyId: String = SURVEY,
    submissionId: String = SUBMISSION,
    sha256: String = sha,
    mimeType: String = "image/jpeg",
    byteSize: Long = 1_000,
  ) =
    PrepareMediaUploadRequest(
      survey_id = surveyId,
      submission_id = submissionId,
      sha256_hash = sha256,
      mime_type = mimeType,
      byte_size = byteSize,
    )

  @Test
  fun aNewFile_getsAnUploadUrlForItsNameWithinItsSubmission() = runTest {
    val response = transfers.prepareUpload(upload())

    assertFalse(response.already_exists)
    assertEquals("PUT $key as image/jpeg", response.upload_url)
    assertEquals("fake://$key", response.media_uri)
  }

  @Test
  fun aFileStoredWithTheExpectedSize_alreadyExists() = runTest {
    store.sizes[key] = 1_000

    val response = transfers.prepareUpload(upload())

    assertTrue(response.already_exists)
    assertEquals("", response.upload_url)
    assertEquals("fake://$key", response.media_uri)
  }

  @Test
  fun aFileStoredWithAnotherSize_isUploadedAgain() = runTest {
    // An upload that was cut short.
    store.sizes[key] = 400

    val response = transfers.prepareUpload(upload())

    assertFalse(response.already_exists)
    assertEquals("PUT $key as image/jpeg", response.upload_url)
  }

  @Test
  fun theSameFileInAnotherSurvey_isAnotherObject() = runTest {
    store.sizes[key] = 1_000

    val response = transfers.prepareUpload(upload(surveyId = OTHER_SURVEY))

    assertFalse(response.already_exists)
    assertEquals("fake://surveys/$OTHER_SURVEY/submissions/$SUBMISSION/$sha", response.media_uri)
  }

  @Test
  fun theSameFileOfAnotherSubmission_isAnotherObject() = runTest {
    store.sizes[key] = 1_000

    val response = transfers.prepareUpload(upload(submissionId = OTHER_SUBMISSION))

    assertFalse(response.already_exists)
    assertEquals(
      "fake://surveys/$SURVEY/submissions/$OTHER_SUBMISSION/$sha",
      response.media_uri,
    )
  }

  @Test
  fun malformedUploads_areRefused() = runTest {
    val malformed =
      listOf(
        upload(sha256 = "ab"),
        upload(sha256 = "AB".repeat(32)),
        upload(sha256 = "../" + "a".repeat(61)),
        upload(surveyId = ""),
        upload(surveyId = "../other"),
        upload(surveyId = "a/b"),
        upload(submissionId = ""),
        upload(submissionId = "submission-1"),
        upload(submissionId = "../$SUBMISSION"),
        upload(submissionId = "$SUBMISSION/x"),
        upload(mimeType = ""),
        upload(mimeType = "jpeg"),
        upload(mimeType = "image/jpeg\r\nx-evil: 1"),
        upload(byteSize = 0),
        upload(byteSize = -1),
        upload(byteSize = MediaTransfers.MAX_BYTE_SIZE + 1),
      )
    for (request in malformed) {
      assertFailsWith<IllegalArgumentException>(request.toString()) {
        transfers.prepareUpload(request)
      }
    }
    assertEquals(
      MediaTransfers.MAX_BYTE_SIZE,
      upload(byteSize = MediaTransfers.MAX_BYTE_SIZE).byte_size,
    )
    transfers.prepareUpload(upload(byteSize = MediaTransfers.MAX_BYTE_SIZE))
  }

  @Test
  fun uploadedMedia_getsADownloadUrl() = runTest {
    store.sizes[key] = 1_000
    val media = assertNotNull(transfers.objectOf(SURVEY, "fake://$key"))

    assertEquals(MediaObject(key, SUBMISSION, sha), media)
    assertEquals("GET $key", transfers.downloadUrl(media).download_url)
  }

  @Test
  fun mediaThatHasNotBeenUploaded_isNotFound() = runTest {
    val media = assertNotNull(transfers.objectOf(SURVEY, "fake://$key"))

    val failure = assertFailsWith<StatusException> { transfers.downloadUrl(media) }

    assertEquals(Status.Code.NOT_FOUND, failure.status.code)
    assertEquals(MediaTransfers.notFound().status.description, failure.status.description)
  }

  @Test
  fun mediaStoredBeforeObjectsWereNamedAfterSubmissions_belongsToNone() {
    val legacy = "surveys/$SURVEY/$sha"

    assertEquals(MediaObject(legacy, null, sha), transfers.objectOf(SURVEY, "fake://$legacy"))
  }

  @Test
  fun mediaOfAnotherSurvey_orNotMediaAtAll_isNoObject() {
    val notOfThisSurvey =
      listOf(
        "fake://surveys/$OTHER_SURVEY/submissions/$SUBMISSION/$sha",
        "fake://surveys/$OTHER_SURVEY/$sha",
        "fake://surveys/$SURVEY/../$OTHER_SURVEY/$sha",
        "fake://surveys/$SURVEY/../$OTHER_SURVEY/submissions/$SUBMISSION/$sha",
        "fake://surveys/$SURVEY/",
        "fake://surveys/$SURVEY/$sha/extra",
        "fake://surveys/$SURVEY/submissions/$sha",
        "fake://surveys/$SURVEY/submissions/$SUBMISSION/",
        "fake://surveys/$SURVEY/submissions/$SUBMISSION/$sha/extra",
        "fake://surveys/$SURVEY/submissions/../$sha",
        "fake://surveys/$SURVEY/submissions/submission-1/$sha",
        "fake://backups/secret",
        "other://$key",
        "",
      )
    for (uri in notOfThisSurvey) assertNull(transfers.objectOf(SURVEY, uri), uri)
    assertNull(transfers.objectOf("", "fake://$key"))
    assertNull(transfers.objectOf("a/b", "fake://surveys/a/b/$sha"))
  }

  private companion object {
    const val SURVEY = "00000036-1a1c-5c51-997f-28b67d813aa3"
    const val OTHER_SURVEY = "00000037-0000-5c51-997f-28b67d813aa3"
    const val SUBMISSION = "00000041-0000-4c51-897f-28b67d813aa3"
    const val OTHER_SUBMISSION = "00000042-0000-4c51-897f-28b67d813aa3"
  }
}
