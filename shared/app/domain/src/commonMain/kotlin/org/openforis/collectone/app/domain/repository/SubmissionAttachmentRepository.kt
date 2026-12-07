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
package org.openforis.collectone.app.domain.repository

import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.media.MediaContent

/**
 * The media (photos, video, audio, files) of the submissions recorded on this device, kept on the
 * device from the moment a form is submitted until it has been uploaded.
 *
 * A submission's record holds only the file name of each media answer; the media itself is kept
 * here, under the submission's ID, through restarts. Each file is uploaded to the server's media
 * storage on its own ([pendingUploads]); once it is there ([markUploaded]) the device's copy is
 * deleted.
 */
interface SubmissionAttachmentRepository {
  /**
   * Takes over [attachments] as the media of the submission [submissionId] of [surveyId], replacing
   * any saved for it before. The content of each attachment is moved or copied into the
   * repository's storage and the storage it owned is released, so the caller must not discard the
   * attachments afterwards.
   */
  suspend fun save(submissionId: String, surveyId: String, attachments: List<MediaAttachment>)

  /**
   * The media of [submissionId] that is still on the device, in the order it was saved: none once
   * it has all been uploaded, or if there never was any.
   */
  suspend fun attachmentsOf(submissionId: String): List<MediaAttachment>

  /** The files that haven't been uploaded yet, oldest submission first. */
  suspend fun pendingUploads(): List<PendingMediaUpload>

  /** Records that [fileName] of [submissionId] is in the server's storage, and deletes it here. */
  suspend fun markUploaded(submissionId: String, fileName: String)

  /** Deletes the media of [submissionId], if any. */
  suspend fun delete(submissionId: String)

  /** Deletes the media of every submission, when the device's data changes hands. */
  suspend fun deleteAll()
}

/** A media file of a submission that is waiting to be uploaded. */
data class PendingMediaUpload(
  val submissionId: String,
  val surveyId: String,
  val fileName: String,
  val mimeType: String,
  /** SHA-256 of the file's bytes, as 64 lowercase hexadecimal digits: its name in storage. */
  val sha256: String,
  val sizeBytes: Long,
  val content: MediaContent,
)
