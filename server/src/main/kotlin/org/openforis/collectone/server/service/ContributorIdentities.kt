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

import openforis.collectone.v1.common.AuditInfo
import openforis.collectone.v1.data.DataMutationResult
import openforis.collectone.v1.data.ListSubmissionsRequest
import openforis.collectone.v1.data.MutationLogRecord
import openforis.collectone.v1.data.SubmissionRecord
import openforis.collectone.v1.forms.RecordMetadata
import org.openforis.collectone.core.access.SurveyRole

/**
 * What a caller sees of the contributor identities (collector names, email addresses, and the
 * identifiers of the collector's device) on one survey's submissions
 * (`docs/product/terminology.md`, "Contributor identity privacy across all tiers"): survey
 * organizers see every contributor's identity, and any other caller sees it only on the submissions
 * it created. Organization managers and administrators hold the organizer role.
 *
 * Every submission that leaves the server goes through [viewOf], so the rule doesn't depend on the
 * client hiding the fields.
 */
internal class ContributorIdentities(private val seesAll: Boolean, private val callerId: String) {
  /** Whether the caller sees identities only on its own submissions. */
  val hidesOthers: Boolean
    get() = !seesAll

  /** Whether the caller sees the identity on a submission created by user [createdBy]. */
  fun showsFor(createdBy: String): Boolean =
    seesAll || (callerId.isNotBlank() && createdBy == callerId)

  /**
   * [submission] as the caller may see it. Unless the caller sees its contributor's identity, it
   * comes without the contributor's name and email and without the device identifiers of its
   * metadata. Whoever the contributor is, a caller who doesn't see every identity gets no email
   * address in the audit info (see [viewOf] of [AuditInfo]).
   */
  fun viewOf(submission: SubmissionRecord): SubmissionRecord {
    if (seesAll) return submission
    val visible =
      if (showsFor(submission.audit_info?.created_by.orEmpty())) {
        submission
      } else {
        submission.copy(
          collector_name = "",
          collector_email = "",
          geometry_polygons = submission.geometry_polygons.map { it.copy(collector_name = "") },
          metadata = submission.metadata?.withoutDeviceIdentifiers(),
          record =
            submission.record?.let { it.copy(metadata = it.metadata?.withoutDeviceIdentifiers()) },
        )
      }
    return visible.copy(audit_info = visible.audit_info?.let(::viewOf))
  }

  /**
   * [audit] as a caller who doesn't see every identity may see it. `created_by` and
   * `last_modified_by` are opaque user IDs, which clients compare with their own and which stay.
   * Seed rows and rows written for the development fallback caller hold an email address there
   * instead, which is dropped unless it is the caller's own ID.
   */
  private fun viewOf(audit: AuditInfo): AuditInfo =
    audit.copy(
      created_by = userIdOnly(audit.created_by),
      last_modified_by = userIdOnly(audit.last_modified_by),
    )

  private fun userIdOnly(user: String): String = if ('@' in user && user != callerId) "" else user

  /** [result] with its submission, if any, as the caller may see it. */
  fun viewOf(result: DataMutationResult): DataMutationResult {
    val submission = result.submission ?: return result
    return result.copy(submission = viewOf(submission))
  }

  /**
   * [log] as the caller may see it: without its actor's name unless the caller sees the identity on
   * the submission the log is about, whose creator [submissionCreator] looks up by submission ID.
   */
  fun viewOf(log: MutationLogRecord, submissionCreator: (String) -> String?): MutationLogRecord {
    if (seesAll || log.actor_name.isEmpty()) return log
    val createdBy = log.submission_id?.takeIf { it.isNotBlank() }?.let(submissionCreator)
    return if (createdBy != null && showsFor(createdBy)) log else log.copy(actor_name = "")
  }

  companion object {
    private val IDENTITY_KEYS = setOf("collector_name", "collector_email")

    /** Whether [request] filters or sorts submissions by a contributor identity field. */
    fun usedInQuery(request: ListSubmissionsRequest): Boolean =
      request.filter.keys.any { it in IDENTITY_KEYS } ||
        request.order_by.trim().lowercase().split(Regex("\\s+")).firstOrNull() in IDENTITY_KEYS
  }
}

/** [this] without the fields that identify the device, SIM, or phone line it was recorded on. */
private fun RecordMetadata.withoutDeviceIdentifiers(): RecordMetadata =
  copy(device_id = "", subscriber_id = "", sim_serial = "", phone_number = "")

/** What a caller with [role] on a survey sees of its contributor identities. */
internal fun Access.contributorIdentities(role: SurveyRole): ContributorIdentities =
  ContributorIdentities(seesAll = role.atLeast(SurveyRole.SURVEY_ORGANIZER), callerId = userId)
