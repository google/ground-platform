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

import openforis.collectone.v1.data.GetMediaDownloadUrlRequest
import openforis.collectone.v1.data.GetMediaDownloadUrlResponse
import openforis.collectone.v1.data.PrepareMediaUploadRequest
import openforis.collectone.v1.data.PrepareMediaUploadResponse
import openforis.collectone.v1.data.SubmissionRecord
import org.openforis.collectone.core.access.SurveyRole
import org.openforis.collectone.server.auth.currentCaller
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.data.CollectOneStoreReader
import org.openforis.collectone.server.media.MediaObject
import org.openforis.collectone.server.media.MediaStore
import org.openforis.collectone.server.media.MediaTransfers

/**
 * The media transfer RPCs of `DataService`: who may upload the media of a submission, and who may
 * download it. Media is stored per submission ([MediaTransfers]), and a submission's rules decide:
 * - **Upload**: a data collector, for a submission the server doesn't hold yet (media may arrive
 *   before its submission) or one the caller may change: its own, or any for a survey organizer.
 * - **Download**: a caller `GetSubmission` would give the submission to (a viewer; only the
 *   submission's creator below organizer when data collectors see their own records only; never a
 *   deleted submission). The audit file of the collector's session, and the media of a submission
 *   whose answers are a raw payload, go only to callers who see the submission's contributor
 *   ([ContributorIdentities]): survey organizers and the creator. Media stored before objects were
 *   named after their submission belongs to none, so only survey organizers, who see every
 *   submission of the survey whole, get it.
 *
 * Every download the caller may not have is refused the same way ([MediaTransfers.notFound]), so
 * the answer doesn't tell which objects and submissions exist.
 */
internal class SubmissionMedia(private val store: CollectOneStore, mediaStore: MediaStore?) {
  private val transfers = mediaStore?.let(::MediaTransfers)

  /** The transfers, or `UNIMPLEMENTED` when the server has no media storage. */
  private fun requireStorage(): MediaTransfers =
    transfers ?: throw UnsupportedOperationException(MEDIA_STORAGE_UNAVAILABLE)

  suspend fun prepareUpload(request: PrepareMediaUploadRequest): PrepareMediaUploadResponse {
    val caller = currentCaller()
    val storage = store.read { r ->
      val access = Access(r, caller)
      val role = access.requireSurvey(request.survey_id, SurveyRole.DATA_COLLECTOR)
      val storage = requireStorage()
      storage.check(request)
      val creator =
        r.submission(request.survey_id, request.submission_id)?.audit_info?.created_by.orEmpty()
      // As for changing the submission itself.
      if (
        !role.atLeast(SurveyRole.SURVEY_ORGANIZER) &&
          creator.isNotBlank() &&
          creator != access.userId
      ) {
        throw Access.denied(
          "submissions created by another collector in survey ${request.survey_id}"
        )
      }
      storage
    }
    return storage.prepareUpload(request)
  }

  suspend fun downloadUrl(request: GetMediaDownloadUrlRequest): GetMediaDownloadUrlResponse {
    val caller = currentCaller()
    val (storage, media) =
      store.read { r ->
        val access = Access(r, caller)
        val role = access.requireSurvey(request.survey_id, SurveyRole.VIEWER)
        val storage = requireStorage()
        r.checkNotTrashed(request.survey_id)
        val media =
          storage.objectOf(request.survey_id, request.media_uri)?.takeIf {
            access.reads(r, request.survey_id, role, it)
          } ?: throw MediaTransfers.notFound()
        storage to media
      }
    return storage.downloadUrl(media)
  }

  /** Whether the caller, with [role] on survey [surveyId], may download [media]. */
  private fun Access.reads(
    reader: CollectOneStoreReader,
    surveyId: String,
    role: SurveyRole,
    media: MediaObject,
  ): Boolean {
    val identities = contributorIdentities(role)
    // Media of no submission: for those who see every submission whole.
    val submissionId = media.submissionId ?: return !identities.hidesOthers
    val submission = reader.submission(surveyId, submissionId)?.takeUnless { it.is_deleted }
    val createdBy = submission?.audit_info?.created_by.orEmpty()
    val seesSubmission =
      submission != null && (!seesOwnRecordsOnly(surveyId, role) || createdBy == userId)
    val forContributorOnly =
      submission?.raw_payload != null || submission?.namesAsAuditFile(media) == true
    return seesSubmission && (identities.showsFor(createdBy) || !forContributorOnly)
  }

  /**
   * Whether [media] is the audit file of this submission: its `audit_file_uri` (in the submission's
   * metadata or its record's) is the object's URI or otherwise holds the object's SHA-256. A
   * reference that is only a file name can't be told from an answer's.
   */
  private fun SubmissionRecord.namesAsAuditFile(media: MediaObject): Boolean =
    listOfNotNull(metadata?.audit_file_uri, record?.metadata?.audit_file_uri).any {
      media.sha256 in it
    }
}

private const val MEDIA_STORAGE_UNAVAILABLE = "This server has no media storage"
