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

import com.squareup.wire.Instant
import io.grpc.Status
import org.openforis.collectone.proto.feedback.FeedbackCategory
import org.openforis.collectone.proto.feedback.FeedbackMutation
import org.openforis.collectone.proto.feedback.FeedbackPriority
import org.openforis.collectone.proto.feedback.FeedbackReport
import org.openforis.collectone.proto.feedback.FeedbackReportEntry
import org.openforis.collectone.proto.feedback.FeedbackReviewStatus
import org.openforis.collectone.proto.feedback.FeedbackServiceServer
import org.openforis.collectone.proto.feedback.ListFeedbackRequest
import org.openforis.collectone.proto.feedback.ListFeedbackResponse
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadRequest
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadResponse
import org.openforis.collectone.proto.feedback.SubmitFeedbackRequest
import org.openforis.collectone.proto.feedback.SubmitFeedbackResponse
import org.openforis.collectone.proto.feedback.SubmitFeedbackResult
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewRequest
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewResponse
import org.openforis.collectone.server.auth.currentCaller
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.media.MediaStore
import org.openforis.collectone.server.web.invalidArgument
import org.openforis.collectone.server.web.notFound
import org.openforis.collectone.server.web.permissionDenied

/**
 * Serves [FeedbackServiceServer]: persists offline-queued in-app feedback reports in
 * [CollectOneStore] with `client_id` + `client_seq` idempotency, and issues content-addressed
 * signed upload URLs for optional pre-sheet screenshots via [MediaStore].
 */
class FeedbackServiceImpl(
  private val store: CollectOneStore,
  private val mediaStore: MediaStore? = null,
) : FeedbackServiceServer {

  override suspend fun SubmitFeedback(request: SubmitFeedbackRequest): SubmitFeedbackResponse {
    if (request.mutations.isEmpty()) {
      return SubmitFeedbackResponse(commit_timestamp = store.watermark())
    }
    request.mutations.forEach(::validateMutation)
    val caller = currentCaller()
    val committed = store.write { tx ->
      val maxSeqByClient = mutableMapOf<String, Long>()
      request.mutations.map { mutation ->
        val clientId = mutation.client_id
        val isDuplicate =
          if (clientId.isNotBlank() && mutation.client_seq > 0L) {
            val maxApplied =
              maxSeqByClient.getOrPut(clientId) {
                tx
                  .appliedWatermarks(clientId)
                  .firstOrNull { it.scope == FEEDBACK_SCOPE }
                  ?.client_seq ?: 0L
              }
            mutation.client_seq <= maxApplied
          } else {
            false
          }
        if (!isDuplicate) {
          val mediaUri =
            if (mutation.screenshot_sha256.isNotBlank() && mediaStore != null) {
              mediaStore.uriOf(feedbackMediaKey(mutation.screenshot_sha256))
            } else {
              ""
            }
          tx.putFeedbackReport(
            FeedbackReport(
              feedback_id = mutation.feedback_id,
              category = mutation.category,
              description = mutation.description.trim(),
              ui_element_id = mutation.ui_element_id.trim(),
              diagnostics = mutation.diagnostics,
              screenshot_sha256 = mutation.screenshot_sha256,
              screenshot_mime_type = mutation.screenshot_mime_type,
              screenshot_media_uri = mediaUri,
              reporter_user_id = if (mutation.anonymous) "" else caller.userId,
              reporter_email = if (mutation.anonymous) "" else caller.email.trim(),
              reporter_name = if (mutation.anonymous) "" else caller.displayName.trim(),
              anonymous = mutation.anonymous,
              client_timestamp = mutation.client_timestamp,
            )
          )
          if (clientId.isNotBlank() && mutation.client_seq > 0L) {
            tx.recordApplied(FEEDBACK_SCOPE, clientId, mutation.client_seq)
            maxSeqByClient[clientId] = mutation.client_seq
          }
        }
        SubmitFeedbackResult(feedback_id = mutation.feedback_id, duplicate = isDuplicate)
      }
    }
    val commitTs = committed.commitTimestamp
    return SubmitFeedbackResponse(
      results = committed.value.map { it.copy(commit_timestamp = commitTs) },
      commit_timestamp = commitTs,
    )
  }

  override suspend fun PrepareFeedbackMediaUpload(
    request: PrepareFeedbackMediaUploadRequest
  ): PrepareFeedbackMediaUploadResponse {
    val activeMediaStore =
      mediaStore
        ?: throw Status.UNIMPLEMENTED.withDescription("Media storage isn't configured")
          .asException()
    require(FEEDBACK_ID_PATTERN.matches(request.feedback_id)) {
      "feedback_id must be 1..64 alphanumeric or hyphen characters"
    }
    require(SHA256_PATTERN.matches(request.sha256_hash)) {
      "sha256_hash must be 64 lowercase hexadecimal digits"
    }
    require(IMAGE_MIME_PATTERN.matches(request.mime_type)) {
      "mime_type must be an image/* MIME type"
    }
    require(request.byte_size in 1..MAX_SCREENSHOT_BYTES) {
      "byte_size must be between 1 and $MAX_SCREENSHOT_BYTES"
    }
    val key = feedbackMediaKey(request.sha256_hash)
    val isStored = activeMediaStore.sizeOf(key) == request.byte_size
    return PrepareFeedbackMediaUploadResponse(
      upload_url = if (isStored) "" else activeMediaStore.uploadUrl(key, request.mime_type),
      media_uri = activeMediaStore.uriOf(key),
      already_exists = isStored,
    )
  }

  override suspend fun ListFeedback(request: ListFeedbackRequest): ListFeedbackResponse {
    val caller = currentCaller()
    val reports = store.read { reader ->
      if (!Access(reader, caller).isAdmin) {
        throw permissionDenied("Only platform administrators can list user feedback")
      }
      reader.feedbackReports()
    }
    val after = request.submitted_after
    val before = request.submitted_before
    val filtered =
      reports
        .filter { report ->
          val submittedAt = effectiveSubmittedAt(report)
          val afterOk = after == null || (submittedAt != null && !submittedAt.isBefore(after))
          val beforeOk = before == null || (submittedAt != null && !submittedAt.isAfter(before))
          afterOk && beforeOk
        }
        .sortedWith(
          compareByDescending<FeedbackReport> { effectiveSubmittedAt(it) ?: Instant.EPOCH }
            .thenBy { it.feedback_id }
        )
    return ListFeedbackResponse(entries = filtered.map { toEntry(it) })
  }

  override suspend fun UpdateFeedbackReview(
    request: UpdateFeedbackReviewRequest
  ): UpdateFeedbackReviewResponse {
    if (!FEEDBACK_ID_PATTERN.matches(request.feedback_id)) {
      throw invalidArgument("feedback_id must be 1..64 alphanumeric or hyphen characters")
    }
    val notes = request.admin_notes.trim()
    if (notes.length > MAX_ADMIN_NOTES_LENGTH) {
      throw invalidArgument("admin_notes must be at most $MAX_ADMIN_NOTES_LENGTH characters")
    }
    val normalizedStatus =
      when (request.review_status) {
        FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_UNSPECIFIED ->
          FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_PENDING
        else -> request.review_status
      }
    val normalizedPriority =
      if (normalizedStatus == FeedbackReviewStatus.FEEDBACK_REVIEW_STATUS_ACCEPTED) {
        request.priority
      } else {
        FeedbackPriority.FEEDBACK_PRIORITY_UNSPECIFIED
      }
    val caller = currentCaller()
    val committed = store.write { tx ->
      if (!Access(tx, caller).isAdmin) {
        throw permissionDenied("Only platform administrators can review user feedback")
      }
      val existing =
        tx.feedbackReport(request.feedback_id)
          ?: throw notFound("Feedback report not found: ${request.feedback_id}")
      val originalSubmittedAt = effectiveSubmittedAt(existing)
      val updated =
        existing.copy(
          review_status = normalizedStatus,
          priority = normalizedPriority,
          admin_notes = notes,
          reviewed_by_email = caller.email.trim(),
          reviewed_at = tx.now,
          submitted_at = originalSubmittedAt,
        )
      tx.putFeedbackReport(updated)
      updated
    }
    val saved = committed.value.copy(commit_timestamp = committed.commitTimestamp)
    return UpdateFeedbackReviewResponse(entry = toEntry(saved))
  }

  private suspend fun toEntry(report: FeedbackReport): FeedbackReportEntry {
    val downloadUrl =
      if (report.screenshot_sha256.isNotBlank() && mediaStore != null) {
        mediaStore.downloadUrl(feedbackMediaKey(report.screenshot_sha256))
      } else {
        ""
      }
    return FeedbackReportEntry(report = report, screenshot_download_url = downloadUrl)
  }

  private fun effectiveSubmittedAt(report: FeedbackReport): Instant? =
    report.submitted_at ?: report.commit_timestamp ?: report.client_timestamp

  private fun validateMutation(mutation: FeedbackMutation) {
    require(FEEDBACK_ID_PATTERN.matches(mutation.feedback_id)) {
      "feedback_id must be 1..64 alphanumeric or hyphen characters"
    }
    require(
      mutation.category == FeedbackCategory.FEEDBACK_CATEGORY_BUG ||
        mutation.category == FeedbackCategory.FEEDBACK_CATEGORY_IMPROVEMENT
    ) {
      "category must be FEEDBACK_CATEGORY_BUG or FEEDBACK_CATEGORY_IMPROVEMENT"
    }
    val description = mutation.description.trim()
    require(description.isNotEmpty() && description.length <= MAX_DESCRIPTION_LENGTH) {
      "description must be between 1 and $MAX_DESCRIPTION_LENGTH characters"
    }
    val elementId = mutation.ui_element_id.trim()
    require(elementId.isNotEmpty() && elementId.length <= MAX_UI_ELEMENT_ID_LENGTH) {
      "ui_element_id must be between 1 and $MAX_UI_ELEMENT_ID_LENGTH characters"
    }
    if (mutation.screenshot_sha256.isNotBlank()) {
      require(SHA256_PATTERN.matches(mutation.screenshot_sha256)) {
        "screenshot_sha256 must be 64 lowercase hexadecimal digits"
      }
      require(IMAGE_MIME_PATTERN.matches(mutation.screenshot_mime_type)) {
        "screenshot_mime_type must be an image/* MIME type"
      }
    }
  }

  private fun feedbackMediaKey(sha256: String): String = "feedback/$sha256"

  companion object {
    const val FEEDBACK_SCOPE = "feedback"
    const val MAX_DESCRIPTION_LENGTH = 4_000
    const val MAX_ADMIN_NOTES_LENGTH = 4_000
    const val MAX_UI_ELEMENT_ID_LENGTH = 256
    const val MAX_SCREENSHOT_BYTES = 2L * 1024L * 1024L

    private val FEEDBACK_ID_PATTERN = Regex("[0-9A-Za-z-]{1,64}")
    private val SHA256_PATTERN = Regex("[0-9a-f]{64}")
    private val IMAGE_MIME_PATTERN = Regex("image/[A-Za-z0-9.+-]{1,64}")
  }
}
