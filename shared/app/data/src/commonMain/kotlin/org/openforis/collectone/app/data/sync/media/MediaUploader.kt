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
package org.openforis.collectone.app.data.sync.media

import co.touchlab.kermit.Logger
import okio.IOException
import org.openforis.collectone.app.client.grpc.GrpcWebException
import org.openforis.collectone.app.domain.repository.PendingMediaUpload
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.core.forms.media.MediaContent

private val log = Logger.withTag("MediaUploader")

/** What the server answered about a file: where to upload it, or that it is already stored. */
data class PreparedMediaUpload(val uploadUrl: String, val alreadyExists: Boolean)

/** Asks the server where to upload a file (`DataService.PrepareMediaUpload`). */
fun interface MediaUploadPreparer {
  /** Fails with [GrpcWebException] when the server refuses or can't be reached. */
  suspend fun prepare(upload: PendingMediaUpload): PreparedMediaUpload
}

/** Sends a file to a signed upload URL. */
fun interface MediaHttpUploader {
  /**
   * `PUT`s [content] to [url] as [contentType], streaming it. Fails with [MediaUploadException]
   * when the storage refuses or can't be reached.
   */
  suspend fun put(url: String, contentType: String, content: MediaContent)
}

/** An upload to media storage failed. */
class MediaUploadException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Uploads the media of submissions from the device to the server's media storage, one file at a
 * time, oldest first.
 *
 * For each file it asks the server where to upload it, sends it there, and asks again: the server
 * confirms a file only once its storage holds it at the expected size, and only then is the
 * device's copy deleted. Every step can be repeated, so a file whose upload fails (no connection,
 * the server refusing) stays on the device and is tried again on the next run; one failure ends the
 * run, since the files after it would most likely fail the same way.
 */
class MediaUploader(
  private val attachments: SubmissionAttachmentRepository,
  private val preparer: MediaUploadPreparer,
  private val http: MediaHttpUploader,
) {
  /** Uploads the files that are waiting. Returns how many were confirmed and deleted here. */
  suspend fun uploadPending(): Int =
    try {
      uploadEach(attachments.pendingUploads())
    } catch (e: IOException) {
      // The device's own storage failed (reading the manifests, recording an upload).
      log.w(e) { "Couldn't read or update the media waiting on the device" }
      0
    }

  private suspend fun uploadEach(pending: List<PendingMediaUpload>): Int {
    var uploaded = 0
    for (upload in pending) {
      // One failure ends the run.
      if (!tryUpload(upload)) break
      attachments.markUploaded(upload.submissionId, upload.fileName)
      uploaded++
    }
    return uploaded
  }

  /** Uploads [upload], or logs why it couldn't be and returns false. */
  private suspend fun tryUpload(upload: PendingMediaUpload): Boolean =
    try {
      upload(upload)
      true
    } catch (e: GrpcWebException) {
      log.w(e) { "Couldn't prepare the upload of ${upload.fileName}; retrying on the next sync" }
      false
    } catch (e: MediaUploadException) {
      log.w(e) { "Couldn't upload ${upload.fileName}; retrying on the next sync" }
      false
    }

  private suspend fun upload(upload: PendingMediaUpload) {
    val prepared = preparer.prepare(upload)
    if (prepared.alreadyExists) return
    http.put(prepared.uploadUrl, upload.mimeType, upload.content)
    if (!preparer.prepare(upload).alreadyExists) {
      throw MediaUploadException("The server doesn't hold ${upload.fileName} after its upload")
    }
  }
}
