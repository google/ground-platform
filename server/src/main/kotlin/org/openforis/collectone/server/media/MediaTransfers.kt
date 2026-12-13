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
import org.openforis.collectone.proto.data.GetMediaDownloadUrlResponse
import org.openforis.collectone.proto.data.PrepareMediaUploadRequest
import org.openforis.collectone.proto.data.PrepareMediaUploadResponse

/**
 * A stored media object, as its URI names it: the submission it was uploaded for and the SHA-256 of
 * its bytes.
 */
data class MediaObject(val key: String, val submissionId: String, val sha256: String)

/**
 * The media transfer RPCs over a [MediaStore]. Callers decide who may upload for a submission and
 * who may download an object ([objectOf] tells them which submission an object belongs to); this
 * checks the request and names the object.
 *
 * Media belongs to the submission it was uploaded for, and is content-addressed within it: the
 * object of a file is `surveys/<survey ID>/submissions/<submission ID>/<SHA-256 of its bytes>`. So
 * a retried upload can't make a second copy, a client knows a file's name before it has uploaded
 * it, and the name alone says whose rules decide who reads it. The same bytes uploaded for two
 * submissions are two objects: sharing one would let anyone who learns a file's hash claim it for a
 * submission of their own and read it. An object named any other way is no media ([objectOf]).
 */
class MediaTransfers(private val store: MediaStore) {

  /** Fails with [IllegalArgumentException] unless [request] describes a file that can be stored. */
  fun check(request: PrepareMediaUploadRequest) {
    keyOf(request)
  }

  /**
   * Where to upload the file [request] describes, or that it is already there.
   *
   * Calling this again after the upload is how a client confirms it: `already_exists` is true only
   * once the store holds an object of the expected size under the file's name. An object of another
   * size (an upload that was cut short) doesn't count, and the client uploads again.
   */
  suspend fun prepareUpload(request: PrepareMediaUploadRequest): PrepareMediaUploadResponse {
    val key = keyOf(request)
    val isStored = store.sizeOf(key) == request.byte_size
    return PrepareMediaUploadResponse(
      upload_url = if (isStored) "" else store.uploadUrl(key, request.mime_type),
      media_uri = store.uriOf(key),
      already_exists = isStored,
    )
  }

  /**
   * The object [mediaUri] names, or null when it isn't the URI of media of survey [surveyId] (so a
   * role on one survey never reaches another's media). Says nothing about whether it is stored.
   */
  fun objectOf(surveyId: String, mediaUri: String): MediaObject? {
    if (!SURVEY_ID.matches(surveyId)) return null
    val key = store.keyOf(mediaUri) ?: return null
    val prefix = surveyPrefix(surveyId)
    if (!key.startsWith(prefix)) return null
    val name = key.removePrefix(prefix)
    val ofSubmission = SUBMISSION_OBJECT.matchEntire(name) ?: return null
    return MediaObject(key, ofSubmission.groupValues[1], ofSubmission.groupValues[2])
  }

  /**
   * The object identified by [surveyId], [submissionId], and [sha256], or null when any identifier
   * is malformed. Says nothing about whether it is stored.
   */
  fun objectOf(surveyId: String, submissionId: String, sha256: String): MediaObject? {
    if (
      !SURVEY_ID.matches(surveyId) ||
        !SUBMISSION_ID.matches(submissionId) ||
        !SHA256.matches(sha256)
    ) {
      return null
    }
    return MediaObject(
      key = surveyPrefix(surveyId) + "$SUBMISSIONS$submissionId/$sha256",
      submissionId = submissionId,
      sha256 = sha256,
    )
  }

  /** Where to download [media]. Fails with [notFound] when it isn't stored. */
  suspend fun downloadUrl(media: MediaObject): GetMediaDownloadUrlResponse {
    if (store.sizeOf(media.key) == null) throw notFound()
    return GetMediaDownloadUrlResponse(download_url = store.downloadUrl(media.key))
  }

  private fun keyOf(request: PrepareMediaUploadRequest): String {
    require(SURVEY_ID.matches(request.survey_id)) { "survey_id isn't a survey ID" }
    require(SUBMISSION_ID.matches(request.submission_id)) { "submission_id must be a UUID" }
    require(SHA256.matches(request.sha256_hash)) {
      "sha256_hash must be 64 lowercase hexadecimal digits"
    }
    require(MIME_TYPE.matches(request.mime_type)) { "mime_type must be a MIME type" }
    require(request.byte_size in 1..MAX_BYTE_SIZE) {
      "byte_size must be between 1 and $MAX_BYTE_SIZE"
    }
    val submission = "$SUBMISSIONS${request.submission_id}/"
    return surveyPrefix(request.survey_id) + submission + request.sha256_hash
  }

  private fun surveyPrefix(surveyId: String): String = "surveys/$surveyId/"

  companion object {
    /** The largest file a client may upload: 1 GiB. */
    const val MAX_BYTE_SIZE = 1L shl 30

    /**
     * The one answer for media a caller may not have, whatever the reason (not media of the survey,
     * not stored, or of a submission the caller may not read), so that the answer doesn't tell
     * which objects and submissions exist.
     */
    fun notFound(): StatusException =
      Status.NOT_FOUND.withDescription("No such media").asException()

    private const val SUBMISSIONS = "submissions/"
    private const val UUID = "[0-9A-Fa-f]{8}(?:-[0-9A-Fa-f]{4}){3}-[0-9A-Fa-f]{12}"
    private val SHA256 = Regex("[0-9a-f]{64}")
    // Survey IDs are UUIDs; anything else must not become part of an object name.
    private val SURVEY_ID = Regex("[0-9A-Za-z-]{1,64}")
    // Submission IDs are UUIDs, and the store looks submissions up by them.
    private val SUBMISSION_ID = Regex(UUID)
    private val SUBMISSION_OBJECT = Regex("$SUBMISSIONS($UUID)/([0-9a-f]{64})")
    private val MIME_TYPE = Regex("[A-Za-z0-9!#$&^_.+-]{1,64}/[A-Za-z0-9!#$&^_.+-]{1,64}")
  }
}
