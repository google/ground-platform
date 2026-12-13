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
package org.openforis.collectone.app.client.media

import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.data.sync.media.MediaUploadPreparer
import org.openforis.collectone.app.data.sync.media.PreparedMediaUpload
import org.openforis.collectone.app.domain.repository.FEEDBACK_MEDIA_SURVEY_ID
import org.openforis.collectone.app.domain.repository.PendingMediaUpload
import org.openforis.collectone.proto.data.PrepareMediaUploadRequest
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadRequest

/** [MediaUploadPreparer] over the user data service. */
class GrpcMediaUploadPreparer(private val client: CollectOneGrpcClient) : MediaUploadPreparer {
  override suspend fun prepare(upload: PendingMediaUpload): PreparedMediaUpload {
    if (upload.surveyId == FEEDBACK_MEDIA_SURVEY_ID) {
      val response =
        client.prepareFeedbackMediaUpload(
          PrepareFeedbackMediaUploadRequest(
            feedback_id = upload.submissionId,
            sha256_hash = upload.sha256,
            mime_type = upload.mimeType,
            byte_size = upload.sizeBytes,
          )
        )
      return PreparedMediaUpload(response.upload_url, response.already_exists)
    }
    val response =
      client.prepareMediaUpload(
        PrepareMediaUploadRequest(
          survey_id = upload.surveyId,
          submission_id = upload.submissionId,
          sha256_hash = upload.sha256,
          mime_type = upload.mimeType,
          byte_size = upload.sizeBytes,
        )
      )
    return PreparedMediaUpload(response.upload_url, response.already_exists)
  }
}
