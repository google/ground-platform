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

import org.openforis.collectone.core.access.AccessCaller
import org.openforis.collectone.core.access.AccessControl
import org.openforis.collectone.core.access.SurveyRole
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.CachedProfile
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.data.CollectOneStoreReader
import org.openforis.collectone.server.web.permissionDenied

typealias SurveyRole = org.openforis.collectone.core.access.SurveyRole

/**
 * A caller's access to surveys (`docs/technical/backend/spanner-schema.md`, "Sharing Policies and
 * Access"), evaluated on [reader]'s snapshot.
 *
 * Delegates role evaluation and policy checks to [AccessControl].
 *
 * Without a caller there is no access: a null [caller] is not an administrator, has no role on any
 * survey, and its (absent) email isn't verified.
 */
internal class Access(private val reader: CollectOneStoreReader, private val caller: Caller?) {

  val isAdmin: Boolean by lazy { caller != null && (caller.isDefault || caller.isAdmin) }

  val accessCaller: AccessCaller by lazy {
    AccessCaller(
      userId = caller?.userId.orEmpty(),
      email = caller?.email.orEmpty(),
      emailVerified = caller?.emailVerified ?: false,
      isAdmin = isAdmin,
    )
  }

  /** The caller's user ID, or empty for a null caller. */
  val userId: String
    get() = caller?.userId.orEmpty()

  /** Whether [userId] or [email] identify the caller (emails only once verified). */
  fun isCaller(userId: String, email: String): Boolean = accessCaller.matches(userId, email)

  /** The caller's role on survey [survey] with ACL [acl]. */
  fun surveyRole(survey: SurveyDef?, acl: SurveyAcl?): SurveyRole =
    // Checked here because public and link sharing grant a role to every caller.
    if (caller == null) SurveyRole.NONE
    else AccessControl.surveyRole(survey = survey, acl = acl, caller = accessCaller)

  /** The caller's role on survey [surveyId]. */
  fun surveyRole(surveyId: String): SurveyRole =
    surveyRole(reader.survey(surveyId), reader.acl(surveyId))

  /**
   * Whether survey [survey] belongs in the caller's survey list: owned or on the ACL. Link and
   * public surveys aren't listed.
   */
  fun listsSurvey(survey: SurveyDef, acl: SurveyAcl?): Boolean =
    AccessControl.listsSurvey(survey = survey, acl = acl, caller = accessCaller)

  /** Fails with `PERMISSION_DENIED` unless the caller has at least [role] on survey [surveyId]. */
  fun requireSurvey(surveyId: String, role: SurveyRole): SurveyRole {
    val actual = surveyRole(surveyId)
    if (!actual.atLeast(role)) throw denied("survey $surveyId")
    return actual
  }

  /**
   * Whether the caller sees only records it created in survey [surveyId]
   * (`PEER_DATA_VISIBILITY_OWN_ONLY` peer data visibility, below organizer).
   */
  fun seesOwnRecordsOnly(surveyId: String, role: SurveyRole): Boolean =
    AccessControl.seesOwnRecordsOnly(reader.acl(surveyId)?.peer_data_visibility, role)

  /**
   * [acl] as a caller with [role] may see it: collaborator entries only for organizers, and
   * including a non-default [Caller.isAdmin] as an accepted survey organizer so the client UI
   * allows editing surveys.
   */
  fun viewOf(acl: SurveyAcl, role: SurveyRole): SurveyAcl {
    if (!role.atLeast(SurveyRole.SURVEY_ORGANIZER)) return acl.copy(entries = emptyList())
    val c = syntheticAdminCaller() ?: return acl
    if (isAcceptedOrganizer(acl)) return acl
    val existingIdx = acl.entries.indexOfFirst { isCaller(it.user_id, it.email) }
    val adminEntry =
      AclEntry(
        user_id = c.userId,
        email = c.email,
        role = Role.ROLE_SURVEY_ORGANIZER,
        invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED,
        profile = CachedProfile(display_name = c.displayName, avatar_url = c.photoUrl),
      )
    val updatedEntries =
      if (existingIdx >= 0) {
        acl.entries.toMutableList().apply { set(existingIdx, adminEntry) }
      } else {
        acl.entries + adminEntry
      }
    return acl.copy(entries = updatedEntries)
  }

  private fun syntheticAdminCaller(): Caller? = caller?.takeIf {
    !it.isDefault && isAdmin && it.email.isNotBlank()
  }

  private fun isAcceptedOrganizer(acl: SurveyAcl): Boolean =
    isCaller(acl.owner_id, acl.owner_id) ||
      acl.entries.any {
        isCaller(it.user_id, it.email) &&
          it.invitation_status == AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED &&
          it.role == Role.ROLE_SURVEY_ORGANIZER
      }

  companion object {
    fun denied(what: String) = permissionDenied("No access to $what")
  }
}
