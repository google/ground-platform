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
package org.openforis.collectone.app.data.datasource.local.attachments

import okio.ByteString.Companion.toByteString
import org.openforis.collectone.app.domain.repository.PendingMediaUpload
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.core.forms.media.InMemoryMediaContent
import org.openforis.collectone.core.forms.media.MediaAttachment

/**
 * In-memory [SubmissionAttachmentRepository] for browser targets (`webApp` and `mobileWebApp`)
 * where there is no local filesystem. Keeps captured attachments in memory so [MediaUploader] can
 * upload them to the server and the UI can preview them immediately during the session.
 */
class InMemorySubmissionAttachmentRepository : SubmissionAttachmentRepository {
  private data class StoredEntry(
    val surveyId: String,
    val submissionId: String,
    val attachment: MediaAttachment,
    val sha256: String,
    val sizeBytes: Long,
    val isUploaded: Boolean,
  )

  private val bySubmission = LinkedHashMap<String, MutableList<StoredEntry>>()

  override suspend fun save(
    submissionId: String,
    surveyId: String,
    attachments: List<MediaAttachment>,
  ) {
    val entries = attachments.map { attachment ->
      val bytes = attachment.toByteArray().toByteString()
      val copy = attachment.copy(content = InMemoryMediaContent(bytes))
      StoredEntry(
        surveyId = surveyId,
        submissionId = submissionId,
        attachment = copy,
        sha256 = bytes.sha256().hex(),
        sizeBytes = bytes.size.toLong(),
        isUploaded = false,
      )
    }
    bySubmission[submissionId] = entries.toMutableList()
  }

  override suspend fun attachmentsOf(submissionId: String): List<MediaAttachment> =
    bySubmission[submissionId]?.map { it.attachment }.orEmpty()

  override suspend fun pendingUploads(): List<PendingMediaUpload> =
    bySubmission.values.flatten().mapNotNull { entry ->
      if (entry.isUploaded || entry.surveyId.isEmpty() || entry.sha256.isEmpty())
        return@mapNotNull null
      PendingMediaUpload(
        submissionId = entry.submissionId,
        surveyId = entry.surveyId,
        fileName = entry.attachment.fileName,
        mimeType = entry.attachment.mimeType,
        sha256 = entry.sha256,
        sizeBytes = entry.sizeBytes,
        content = entry.attachment.content,
      )
    }

  override suspend fun markUploaded(submissionId: String, fileName: String) {
    val entries = bySubmission[submissionId] ?: return
    val idx = entries.indexOfFirst { it.attachment.fileName == fileName }
    if (idx >= 0) {
      entries[idx] = entries[idx].copy(isUploaded = true)
    }
  }

  override suspend fun delete(submissionId: String) {
    bySubmission.remove(submissionId)
  }

  override suspend fun deleteAll() {
    bySubmission.clear()
  }
}
