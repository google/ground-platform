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
import org.openforis.collectone.core.impact.ALL_USERS_ORGANIZATION_ID
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.CachedProfile
import org.openforis.collectone.proto.survey.MembershipStatus
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationCreationPolicy
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationRole
import org.openforis.collectone.proto.survey.QuotaTier
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.data.CollectOneStoreReader
import org.openforis.collectone.server.web.permissionDenied

typealias SurveyRole = org.openforis.collectone.core.access.SurveyRole

/**
 * A caller's access to surveys and organizations (`docs/technical/backend/spanner-schema.md`,
 * "Sharing Policies and Access"), evaluated on [reader]'s snapshot.
 *
 * Delegates role evaluation, membership, and policy checks to [AccessControl].
 *
 * Without a caller there is no access: a null [caller] is not an administrator, has no role on any
 * survey, belongs to no organization, reads no library, and its (absent) email isn't verified. The
 * one exception is [linkReadRole], for links that can't carry credentials.
 */
internal class Access(private val reader: CollectOneStoreReader, private val caller: Caller?) {

  private fun matchesCaller(userId: String, email: String): Boolean {
    val c = caller ?: return false
    return (userId.isNotBlank() && userId == c.userId) ||
      (c.emailVerified && email.isNotBlank() && email.trim().lowercase() == c.normalizedEmail)
  }

  val isAdmin: Boolean by lazy {
    caller != null &&
      (caller.isDefault ||
        caller.isAdmin ||
        reader.organization(ALL_USERS_ORGANIZATION_ID)?.members.orEmpty().any {
          matchesCaller(it.user_id, it.email) &&
            it.status == MembershipStatus.MEMBERSHIP_STATUS_ACTIVE &&
            it.role == OrganizationRole.ORGANIZATION_ROLE_MANAGER
        })
  }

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
    else
      AccessControl.surveyRole(
        survey = survey,
        acl = acl,
        caller = accessCaller,
        organization =
          survey?.organization_id?.takeIf { it.isNotBlank() }?.let { reader.organization(it) },
      )

  /** The caller's role on survey [surveyId]. */
  fun surveyRole(surveyId: String): SurveyRole =
    surveyRole(reader.survey(surveyId), reader.acl(surveyId))

  /**
   * The role with which survey [survey] may be read over a link that can't carry credentials (the
   * KML documents Google Earth fetches, and the entity status its balloons show): the caller's own
   * role, or [SurveyRole.VIEWER] when the caller has none (or there is no caller) and the sharing
   * policy makes the survey readable without signing in ([AccessControl.readableWithoutSignIn]).
   * Nothing else may use it: it is the only place a null [caller] gets a role.
   */
  fun linkReadRole(survey: SurveyDef?, acl: SurveyAcl?): SurveyRole {
    val own = surveyRole(survey, acl)
    return when {
      own.canView -> own
      survey != null && AccessControl.readableWithoutSignIn(acl?.sharing_policy) ->
        SurveyRole.VIEWER
      else -> SurveyRole.NONE
    }
  }

  /**
   * Whether survey [survey] belongs in the caller's survey list: owned, on the ACL, or shared with
   * the caller's organization. Link and public surveys aren't listed.
   */
  fun listsSurvey(survey: SurveyDef, acl: SurveyAcl?): Boolean =
    AccessControl.listsSurvey(
      survey = survey,
      acl = acl,
      caller = accessCaller,
      organization =
        survey.organization_id.takeIf { it.isNotBlank() }?.let { reader.organization(it) },
    )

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

  /** The caller's membership of organization [organization], if any. */
  fun membership(organization: Organization?): OrganizationMember? =
    AccessControl.membership(organization, accessCaller)

  fun isActiveMember(organizationId: String): Boolean =
    organizationId.isNotBlank() &&
      AccessControl.isActiveMember(reader.organization(organizationId), accessCaller)

  /** Whether the caller manages organization [organization] (or is an administrator). */
  fun manages(organization: Organization?): Boolean =
    AccessControl.managesOrganization(organization, accessCaller)

  /** Whether the caller can see organization [organization]'s members and private settings. */
  fun belongsTo(organization: Organization?): Boolean =
    AccessControl.belongsToOrganization(organization, accessCaller)

  /**
   * [organization] as the caller may see it:
   * - Managers and administrators see it complete, with the invite tokens of pending invites.
   * - Other active members see every member, without the invite tokens of anyone else: a token lets
   *   its holder accept the invite, so only those who manage invites see it.
   * - Everyone else (invited, requested, or not a member) sees only their own membership, with
   *   their own invite token.
   *
   * When the authenticator marks a non-default caller as an administrator ([Caller.isAdmin]), the
   * view includes them as an active manager so the client UI reflects their administrative access.
   */
  fun viewOf(organization: Organization): Organization {
    if (!isAdmin && membership(organization)?.status != MembershipStatus.MEMBERSHIP_STATUS_ACTIVE) {
      return organization.copy(
        members = organization.members.filter { isCaller(it.user_id, it.email) }
      )
    }
    if (!manages(organization)) {
      return organization.copy(
        members =
          organization.members.map {
            if (isCaller(it.user_id, it.email)) it else it.copy(invite_token = "")
          }
      )
    }
    val c = syntheticAdminCaller() ?: return organization
    if (isActiveManager(organization)) return organization
    val existingIdx = organization.members.indexOfFirst { isCaller(it.user_id, it.email) }
    val adminMember =
      OrganizationMember(
        user_id = c.userId,
        email = c.email,
        role = OrganizationRole.ORGANIZATION_ROLE_MANAGER,
        status = MembershipStatus.MEMBERSHIP_STATUS_ACTIVE,
        profile = CachedProfile(display_name = c.displayName, avatar_url = c.photoUrl),
      )
    val updatedMembers =
      if (existingIdx >= 0) {
        organization.members.toMutableList().apply { set(existingIdx, adminMember) }
      } else {
        organization.members + adminMember
      }
    return organization.copy(members = updatedMembers)
  }

  /**
   * [acl] as a caller with [role] may see it: collaborator entries only for organizers, and
   * including a non-default [Caller.isAdmin] as an accepted survey organizer so the client UI
   * allows editing personal and organization surveys.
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

  private fun isActiveManager(organization: Organization): Boolean =
    membership(organization)?.let {
      it.status == MembershipStatus.MEMBERSHIP_STATUS_ACTIVE &&
        it.role == OrganizationRole.ORGANIZATION_ROLE_MANAGER
    } == true

  private fun isAcceptedOrganizer(acl: SurveyAcl): Boolean =
    isCaller(acl.owner_id, acl.owner_id) ||
      acl.entries.any {
        isCaller(it.user_id, it.email) &&
          it.invitation_status == AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED &&
          it.role == Role.ROLE_SURVEY_ORGANIZER
      }

  /** Whether the caller can read the library of organization [organizationId]. */
  fun readsLibrary(organizationId: String): Boolean =
    // Checked here because the shared library is readable by every caller.
    caller != null &&
      AccessControl.readsLibrary(
        organization = reader.organization(organizationId),
        organizationId = organizationId,
        caller = accessCaller,
        allUsersOrgId = ALL_USERS_ORGANIZATION_ID,
      )

  /**
   * Whether the caller is allowed to create a new organization under the platform policy stored on
   * [ALL_USERS_ORGANIZATION_ID].
   */
  fun canCreateOrganization(): Boolean {
    val c = caller ?: return false
    if (isAdmin) return true
    val allUsers = reader.organization(ALL_USERS_ORGANIZATION_ID)
    val policy =
      allUsers?.organization_creation_policy
        ?: OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_UNSPECIFIED
    val globalTier = allUsers?.quota_limits?.tier ?: QuotaTier.QUOTA_TIER_UNSPECIFIED
    val email = if (c.emailVerified) c.normalizedEmail else ""
    val memberOrgs = reader.memberOrganizationIds(c, email).mapNotNull(reader::organization)
    return AccessControl.canCreateOrganization(
      caller = accessCaller,
      policy = policy,
      memberOrganizations = memberOrgs,
      globalQuotaTier = globalTier,
      allUsersOrgId = ALL_USERS_ORGANIZATION_ID,
    )
  }

  companion object {
    fun denied(what: String) = permissionDenied("No access to $what")
  }
}
