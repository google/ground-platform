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
package org.openforis.collectone.core.access

import org.openforis.collectone.core.mutation.SurveyMutations
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.MembershipStatus
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationCreationPolicy
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationRole
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.QuotaTier
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef

/**
 * Caller identity used for evaluating access control across backend services and frontend clients.
 */
public data class AccessCaller(
  val userId: String = "",
  val email: String = "",
  val emailVerified: Boolean = false,
  val isAdmin: Boolean = false,
) {
  val normalizedEmail: String = email.trim().lowercase()

  /**
   * Whether [targetUserId] or [targetEmail] identify this caller. Email matches are only honored
   * when [emailVerified] is true.
   */
  public fun matches(targetUserId: String?, targetEmail: String?): Boolean {
    if (!targetUserId.isNullOrBlank() && userId.isNotBlank() && targetUserId == userId) {
      return true
    }
    if (emailVerified && !targetEmail.isNullOrBlank() && normalizedEmail.isNotBlank()) {
      return targetEmail.trim().lowercase() == normalizedEmail
    }
    return false
  }

  /**
   * Whether [ownerId] identifies this caller. Owner IDs containing `@` are treated strictly as
   * email addresses (requiring [emailVerified]); all other values are matched strictly against
   * [userId].
   */
  public fun matchesOwner(ownerId: String?): Boolean {
    if (ownerId.isNullOrBlank()) return false
    return if ('@' in ownerId) {
      matches(targetUserId = null, targetEmail = ownerId)
    } else {
      matches(targetUserId = ownerId, targetEmail = null)
    }
  }
}

/** Survey access capability level from least permissive to owner. */
public enum class SurveyRole {
  NONE,
  VIEWER,
  DATA_COLLECTOR,
  SURVEY_ORGANIZER,
  OWNER;

  public fun atLeast(other: SurveyRole): Boolean = ordinal >= other.ordinal

  public val canView: Boolean
    get() = atLeast(VIEWER)

  public val canCollectData: Boolean
    get() = atLeast(DATA_COLLECTOR)

  public val canManage: Boolean
    get() = atLeast(SURVEY_ORGANIZER)
}

/**
 * Shared, cross-platform access control evaluation logic for surveys, organizations, and datasets.
 */
public object AccessControl {

  public const val ALL_USERS_ORGANIZATION_ID: String =
    org.openforis.collectone.core.impact.ALL_USERS_ORGANIZATION_ID

  public fun Role.toSurveyRole(): SurveyRole =
    when (this) {
      Role.ROLE_VIEWER -> SurveyRole.VIEWER
      Role.ROLE_DATA_COLLECTOR -> SurveyRole.DATA_COLLECTOR
      Role.ROLE_SURVEY_ORGANIZER -> SurveyRole.SURVEY_ORGANIZER
      else -> SurveyRole.NONE
    }

  /**
   * Resolves the effective sharing role from [defaultRole], defaulting to [Role.ROLE_VIEWER] (least
   * privilege) if unspecified or invalid.
   */
  public fun effectiveSharingRole(defaultRole: Role?): Role =
    defaultRole?.takeIf { it in SurveyMutations.SHARING_ROLES } ?: Role.ROLE_VIEWER

  /** The caller's membership in [organization], if any. */
  public fun membership(organization: Organization?, caller: AccessCaller): OrganizationMember? =
    organization?.members.orEmpty().firstOrNull { caller.matches(it.user_id, it.email) }

  /** Whether the caller is an active member or manager of [organization]. */
  public fun isActiveMember(organization: Organization?, caller: AccessCaller): Boolean =
    caller.isAdmin ||
      membership(organization, caller)?.status == MembershipStatus.MEMBERSHIP_STATUS_ACTIVE

  /** Whether the caller is an active manager of [organization], or a platform administrator. */
  public fun managesOrganization(organization: Organization?, caller: AccessCaller): Boolean =
    caller.isAdmin ||
      membership(organization, caller)?.let {
        it.status == MembershipStatus.MEMBERSHIP_STATUS_ACTIVE &&
          it.role == OrganizationRole.ORGANIZATION_ROLE_MANAGER
      } == true

  /**
   * Whether the caller belongs to [organization] (active, invited, or requested), or is an
   * administrator.
   */
  public fun belongsToOrganization(organization: Organization?, caller: AccessCaller): Boolean =
    caller.isAdmin || membership(organization, caller) != null

  /** Whether the caller can read the library of organization [organizationId]. */
  public fun readsLibrary(
    organization: Organization?,
    organizationId: String,
    caller: AccessCaller,
    allUsersOrgId: String = ALL_USERS_ORGANIZATION_ID,
  ): Boolean =
    organizationId.isBlank() ||
      organizationId == allUsersOrgId ||
      caller.isAdmin ||
      isActiveMember(organization, caller)

  /**
   * Whether [caller] is allowed to create a new organization under [policy].
   *
   * Platform administrators can always create organizations. Under
   * [OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_SPONSORED_USERS], non-admin callers
   * must have Sponsored-tier access (either because [globalQuotaTier] is
   * [QuotaTier.QUOTA_TIER_SPONSORED] or because they are an active member of at least one
   * non-deleted, non-synthetic organization in [memberOrganizations] whose effective tier is
   * [QuotaTier.QUOTA_TIER_SPONSORED]).
   */
  public fun canCreateOrganization(
    caller: AccessCaller,
    policy: OrganizationCreationPolicy,
    memberOrganizations: Iterable<Organization>,
    globalQuotaTier: QuotaTier = QuotaTier.QUOTA_TIER_UNSPECIFIED,
    allUsersOrgId: String = ALL_USERS_ORGANIZATION_ID,
  ): Boolean {
    if (caller.isAdmin) return true
    return when (policy) {
      OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_ADMINS_ONLY -> false
      OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_SPONSORED_USERS ->
        globalQuotaTier == QuotaTier.QUOTA_TIER_SPONSORED ||
          memberOrganizations.any { org ->
            org.organization_id != allUsersOrgId &&
              !org.is_deleted &&
              isActiveMember(org, caller) &&
              org.quota_limits?.tier != QuotaTier.QUOTA_TIER_BASIC
          }
      OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_ANYONE,
      OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_UNSPECIFIED -> true
    }
  }

  /**
   * Evaluates the caller's [SurveyRole] on [survey] governed by [acl] and optional [organization].
   */
  public fun surveyRole(
    survey: SurveyDef?,
    acl: SurveyAcl?,
    caller: AccessCaller,
    organization: Organization? = null,
  ): SurveyRole {
    if (caller.isAdmin) return SurveyRole.OWNER
    if (survey == null) return SurveyRole.NONE
    if (caller.matchesOwner(survey.owner_id) || caller.matchesOwner(acl?.owner_id)) {
      return SurveyRole.OWNER
    }
    val sharingRole = effectiveSharingRole(acl?.default_role)
    val grants = buildList {
      acl
        ?.entries
        .orEmpty()
        .filter { caller.matches(it.user_id, it.email) && it.isActiveGrant() }
        .forEach { add(it.role) }
      if (survey.organization_id.isNotBlank() && managesOrganization(organization, caller)) {
        add(Role.ROLE_SURVEY_ORGANIZER)
      }
      when (acl?.sharing_policy) {
        SharingPolicy.SHARING_POLICY_ORGANIZATION ->
          if (isActiveMember(organization, caller)) add(sharingRole)
        SharingPolicy.SHARING_POLICY_PUBLIC,
        SharingPolicy.SHARING_POLICY_ANYONE_WITH_LINK -> add(sharingRole)
        else -> {}
      }
    }
    return grants.maxOfOrNull { it.toSurveyRole() } ?: SurveyRole.NONE
  }

  /**
   * Whether [sharingPolicy] makes a survey readable by anyone who has its ID, without signing in:
   * [SharingPolicy.SHARING_POLICY_PUBLIC] and [SharingPolicy.SHARING_POLICY_ANYONE_WITH_LINK],
   * whose sharing role is always at least [Role.ROLE_VIEWER]. Only links that cannot carry
   * credentials (the KML documents Google Earth fetches, and the entity status its balloons show)
   * are served on this basis; every other read needs a signed-in caller with a role from
   * [surveyRole].
   */
  public fun readableWithoutSignIn(sharingPolicy: SharingPolicy?): Boolean =
    sharingPolicy == SharingPolicy.SHARING_POLICY_PUBLIC ||
      sharingPolicy == SharingPolicy.SHARING_POLICY_ANYONE_WITH_LINK

  /**
   * Whether survey [survey] belongs in the caller's survey list: owned, on the ACL, or shared with
   * the caller's organization. Link and public surveys are not listed in the personal library.
   */
  public fun listsSurvey(
    survey: SurveyDef,
    acl: SurveyAcl?,
    caller: AccessCaller,
    organization: Organization? = null,
  ): Boolean {
    if (caller.isAdmin) return true
    if (caller.matchesOwner(survey.owner_id) || caller.matchesOwner(acl?.owner_id)) {
      return true
    }
    if (acl?.entries.orEmpty().any { caller.matches(it.user_id, it.email) && it.isActiveGrant() }) {
      return true
    }
    if (survey.organization_id.isNotBlank() && managesOrganization(organization, caller)) {
      return true
    }
    return acl?.sharing_policy == SharingPolicy.SHARING_POLICY_ORGANIZATION &&
      isActiveMember(organization, caller)
  }

  private fun AclEntry.isActiveGrant(): Boolean =
    invitation_status == AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED ||
      invitation_status == AclEntry.InvitationStatus.INVITATION_STATUS_UNSPECIFIED

  /** Whether the caller sees only records they created in the survey. */
  public fun seesOwnRecordsOnly(
    peerDataVisibility: PeerDataVisibility?,
    role: SurveyRole,
  ): Boolean =
    !role.atLeast(SurveyRole.SURVEY_ORGANIZER) &&
      peerDataVisibility == PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY
}
