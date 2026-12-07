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
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import openforis.collectone.v1.data.GetMediaDownloadUrlRequest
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
  private val key = "surveys/$SURVEY/$sha"

  private fun upload(
    surveyId: String = SURVEY,
    sha256: String = sha,
    mimeType: String = "image/jpeg",
    byteSize: Long = 1_000,
  ) =
    PrepareMediaUploadRequest(
      survey_id = surveyId,
      submission_id = "submission-1",
      sha256_hash = sha256,
      mime_type = mimeType,
      byte_size = byteSize,
    )

  @Test
  fun aNewFile_getsAnUploadUrlForItsContentAddressedName() = runTest {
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
    assertEquals("fake://surveys/$OTHER_SURVEY/$sha", response.media_uri)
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

    val response =
      transfers.downloadUrl(
        GetMediaDownloadUrlRequest(survey_id = SURVEY, media_uri = "fake://$key")
      )

    assertEquals("GET $key", response.download_url)
  }

  @Test
  fun mediaThatHasNotBeenUploaded_isNotFound() = runTest {
    val failure =
      assertFailsWith<StatusException> {
        transfers.downloadUrl(
          GetMediaDownloadUrlRequest(survey_id = SURVEY, media_uri = "fake://$key")
        )
      }

    assertEquals(Status.Code.NOT_FOUND, failure.status.code)
  }

  @Test
  fun mediaOfAnotherSurvey_orNotMediaAtAll_isRefused() = runTest {
    store.sizes[key] = 1_000
    store.sizes["surveys/$OTHER_SURVEY/$sha"] = 1_000
    val notOfThisSurvey =
      listOf(
        "fake://surveys/$OTHER_SURVEY/$sha",
        "fake://surveys/$SURVEY/../$OTHER_SURVEY/$sha",
        "fake://surveys/$SURVEY/",
        "fake://surveys/$SURVEY/$sha/extra",
        "fake://backups/secret",
        "other://$key",
        "",
      )
    for (uri in notOfThisSurvey) {
      assertFailsWith<IllegalArgumentException>(uri) {
        transfers.downloadUrl(GetMediaDownloadUrlRequest(survey_id = SURVEY, media_uri = uri))
      }
    }
  }

  private companion object {
    const val SURVEY = "00000036-1a1c-5c51-997f-28b67d813aa3"
    const val OTHER_SURVEY = "00000037-0000-5c51-997f-28b67d813aa3"
  }
}
