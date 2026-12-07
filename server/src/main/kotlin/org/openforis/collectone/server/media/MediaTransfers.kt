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
import openforis.collectone.v1.data.GetMediaDownloadUrlRequest
import openforis.collectone.v1.data.GetMediaDownloadUrlResponse
import openforis.collectone.v1.data.PrepareMediaUploadRequest
import openforis.collectone.v1.data.PrepareMediaUploadResponse

/**
 * The media transfer RPCs over a [MediaStore]. Callers check the caller's role on the survey first;
 * this checks the request and names the object.
 *
 * Media is content-addressed within its survey: the object of a file is `surveys/<survey
 * ID>/<SHA-256 of its bytes>`, so the same file is stored once, a retried upload can't make a
 * second copy, and a client knows a file's name before it has uploaded it.
 */
class MediaTransfers(private val store: MediaStore) {

  /**
   * Where to upload the file [request] describes, or that it is already there.
   *
   * Calling this again after the upload is how a client confirms it: `already_exists` is true only
   * once the store holds an object of the expected size under the file's name. An object of another
   * size (an upload that was cut short) doesn't count, and the client uploads again.
   */
  suspend fun prepareUpload(request: PrepareMediaUploadRequest): PrepareMediaUploadResponse {
    val key = keyOf(request.survey_id, request.sha256_hash)
    require(MIME_TYPE.matches(request.mime_type)) { "mime_type must be a MIME type" }
    require(request.byte_size in 1..MAX_BYTE_SIZE) {
      "byte_size must be between 1 and $MAX_BYTE_SIZE"
    }
    val isStored = store.sizeOf(key) == request.byte_size
    return PrepareMediaUploadResponse(
      upload_url = if (isStored) "" else store.uploadUrl(key, request.mime_type),
      media_uri = store.uriOf(key),
      already_exists = isStored,
    )
  }

  /**
   * Where to download the media [request] names. Fails with `INVALID_ARGUMENT` when the URI isn't
   * media of the request's survey (so a role on one survey never reaches another's media), and with
   * `NOT_FOUND` when the media hasn't been uploaded.
   */
  suspend fun downloadUrl(request: GetMediaDownloadUrlRequest): GetMediaDownloadUrlResponse {
    val key = store.keyOf(request.media_uri)
    val prefix = surveyPrefix(request.survey_id)
    require(key != null && key.startsWith(prefix) && SHA256.matches(key.removePrefix(prefix))) {
      "media_uri doesn't name media of this survey"
    }
    if (store.sizeOf(key) == null) {
      throw Status.NOT_FOUND.withDescription("This media hasn't been uploaded").asException()
    }
    return GetMediaDownloadUrlResponse(download_url = store.downloadUrl(key))
  }

  private fun keyOf(surveyId: String, sha256: String): String {
    require(SHA256.matches(sha256)) { "sha256_hash must be 64 lowercase hexadecimal digits" }
    return surveyPrefix(surveyId) + sha256
  }

  private fun surveyPrefix(surveyId: String): String {
    require(SURVEY_ID.matches(surveyId)) { "survey_id isn't a survey ID" }
    return "surveys/$surveyId/"
  }

  companion object {
    /** The largest file a client may upload: 1 GiB. */
    const val MAX_BYTE_SIZE = 1L shl 30

    private val SHA256 = Regex("[0-9a-f]{64}")
    // Survey IDs are UUIDs; anything else must not become part of an object name.
    private val SURVEY_ID = Regex("[0-9A-Za-z-]{1,64}")
    private val MIME_TYPE = Regex("[A-Za-z0-9!#$&^_.+-]{1,64}/[A-Za-z0-9!#$&^_.+-]{1,64}")
  }
}
