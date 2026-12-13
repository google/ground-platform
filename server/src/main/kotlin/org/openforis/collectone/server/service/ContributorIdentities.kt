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

import org.openforis.collectone.core.access.SurveyRole
import org.openforis.collectone.proto.common.AuditInfo
import org.openforis.collectone.proto.data.DataMutationResult
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.data.MutationLogRecord
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordMetadata

/**
 * What a caller sees of the contributor identities (collector names, email addresses, the
 * identifiers of the collector's device, and the record of the collector's session) on one survey's
 * submissions (`docs/product/terminology.md`, "Contributor identity privacy across all tiers"):
 * survey organizers see every contributor's identity, and any other caller sees it only on the
 * submissions it created. Organization managers and administrators hold the organizer role.
 *
 * Every submission that leaves the server goes through [viewOf], so the rule doesn't depend on the
 * client hiding the fields. A caller can't change what it doesn't see: every submission a caller
 * changes goes through [keepingHidden], so a client that sends back a record it received without
 * those fields doesn't erase them.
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
   * comes without the contributor's name and email, without the device identifiers and the audit
   * file reference of its metadata, without the audit log of the collector's session, and without
   * its raw payload (opaque bytes, which may hold any of these). Whoever the contributor is, a
   * caller who doesn't see every identity gets no email address in the audit info (see [viewOf] of
   * [AuditInfo]).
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
          metadata = submission.metadata?.withoutContributorFields(),
          record =
            submission.record?.let {
              it.copy(metadata = it.metadata?.withoutContributorFields(), audit_log = null)
            },
          raw_payload = null,
        )
      }
    return visible.copy(audit_info = visible.audit_info?.let(::viewOf))
  }

  /**
   * [written], the submission a mutation from the caller makes of [stored], with the fields
   * [viewOf] hides from the caller as they are in [stored]. The caller's copy of the submission
   * came without them, so what its mutation says about them isn't a change it meant to make. The
   * payload follows the same rule: a raw payload the caller doesn't see stays, and the caller can't
   * put one in place of a record whose audit log it doesn't see. A deleted submission holds none of
   * these fields, so one written in its place is taken as it is.
   */
  fun keepingHidden(stored: SubmissionRecord?, written: SubmissionRecord): SubmissionRecord {
    if (stored == null || stored.is_deleted) return written
    if (showsFor(stored.audit_info?.created_by.orEmpty())) return written
    val polygonCollectors = stored.geometry_polygons.associate { it.id to it.collector_name }
    val storedRecord = stored.record
    val keepsStoredPayload = stored.raw_payload != null || written.raw_payload != null
    return written.copy(
      collector_name = stored.collector_name,
      collector_email = stored.collector_email,
      geometry_polygons =
        written.geometry_polygons.map {
          it.copy(collector_name = polygonCollectors[it.id] ?: it.collector_name)
        },
      metadata = written.metadata.withContributorFieldsOf(stored.metadata),
      record = if (keepsStoredPayload) storedRecord else written.record.keepingHidden(storedRecord),
      raw_payload = stored.raw_payload,
    )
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

/**
 * [this] without the fields that identify the device, SIM, or phone line it was recorded on, and
 * without the reference to the audit file of the collector's session.
 */
private fun RecordMetadata.withoutContributorFields(): RecordMetadata =
  copy(device_id = "", subscriber_id = "", sim_serial = "", phone_number = "", audit_file_uri = "")

/**
 * [this] with the fields [withoutContributorFields] drops as they are in [stored]; null when that
 * leaves no metadata at all.
 */
private fun RecordMetadata?.withContributorFieldsOf(stored: RecordMetadata?): RecordMetadata? =
  (this ?: RecordMetadata())
    .copy(
      device_id = stored?.device_id.orEmpty(),
      subscriber_id = stored?.subscriber_id.orEmpty(),
      sim_serial = stored?.sim_serial.orEmpty(),
      phone_number = stored?.phone_number.orEmpty(),
      audit_file_uri = stored?.audit_file_uri.orEmpty(),
    )
    .takeUnless { this == null && it == RecordMetadata() }

/**
 * [this] with the audit log and the metadata fields of [stored] that a caller who doesn't see the
 * contributor's identity doesn't get; null when that leaves no record at all.
 */
private fun RecordInstance?.keepingHidden(stored: RecordInstance?): RecordInstance? {
  val base = this ?: RecordInstance()
  return base
    .copy(
      metadata = base.metadata.withContributorFieldsOf(stored?.metadata),
      audit_log = stored?.audit_log,
    )
    .takeUnless { this == null && it == RecordInstance() }
}

/** What a caller with [role] on a survey sees of its contributor identities. */
internal fun Access.contributorIdentities(role: SurveyRole): ContributorIdentities =
  ContributorIdentities(seesAll = role.atLeast(SurveyRole.SURVEY_ORGANIZER), callerId = userId)
