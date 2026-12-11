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

import org.openforis.collectone.app.domain.model.CapturedScreenshot
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.model.FeedbackReportItem
import org.openforis.collectone.app.domain.model.FeedbackReviewUpdate

/**
 * Sentinel survey ID tagging feedback screenshots stored in [SubmissionAttachmentRepository] so
 * [org.openforis.collectone.app.client.media.GrpcMediaUploadPreparer] routes them to
 * `FeedbackService.PrepareFeedbackMediaUpload`.
 */
const val FEEDBACK_MEDIA_SURVEY_ID = "__feedback__"

/** Queues in-app feedback reports (and optional screenshots) locally for upload once online. */
interface FeedbackRepository {
  /**
   * Persists [draft] as an offline feedback mutation and saves its optional screenshot for upload.
   * Returns the generated `feedback_id`.
   */
  suspend fun submit(draft: FeedbackDraft): String

  /**
   * Lists submitted user feedback reports for platform administrators, newest first, optionally
   * constrained to inclusive submission epoch-millisecond bounds.
   */
  suspend fun listReports(
    submittedAfterEpochMillis: Long? = null,
    submittedBeforeEpochMillis: Long? = null,
  ): Result<List<FeedbackReportItem>> =
    Result.failure(UnsupportedOperationException("Feedback review is not available"))

  /** Updates admin triage fields (status, priority, notes) on [feedbackId]. */
  suspend fun updateReview(
    feedbackId: String,
    update: FeedbackReviewUpdate,
  ): Result<FeedbackReportItem> =
    Result.failure(UnsupportedOperationException("Feedback review is not available"))
}

/** Supplies device name, OS version, and app version for feedback diagnostics. */
fun interface DeviceInfoProvider {
  fun diagnostics(): DeviceDiagnostics
}

/** Captures the current screen into compressed image bytes before the feedback sheet opens. */
fun interface ScreenCaptureClient {
  suspend fun capture(): CapturedScreenshot?
}
