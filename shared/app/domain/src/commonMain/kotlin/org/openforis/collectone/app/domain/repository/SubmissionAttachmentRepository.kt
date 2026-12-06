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

/**
 * The media (photos, video, audio, files) of the submissions recorded on this device, kept on the
 * device from the moment a form is submitted.
 *
 * A submission's record holds only the file name of each media answer; the media itself is kept
 * here, under the submission's ID. It stays through restarts and after the submission's record has
 * synced, because nothing uploads media yet: until something does, this is the only copy.
 */
interface SubmissionAttachmentRepository {
  /**
   * Takes over [attachments] as the media of the submission [submissionId], replacing any saved for
   * it before. The content of each attachment is moved or copied into the repository's storage and
   * the storage it owned is released, so the caller must not discard the attachments afterwards.
   */
  suspend fun save(submissionId: String, attachments: List<MediaAttachment>)

  /** The media saved for [submissionId], in the order it was saved; empty if there is none. */
  suspend fun attachmentsOf(submissionId: String): List<MediaAttachment>

  /** Deletes the media of [submissionId], if any. */
  suspend fun delete(submissionId: String)

  /** Deletes the media of every submission, when the device's data changes hands. */
  suspend fun deleteAll()
}
