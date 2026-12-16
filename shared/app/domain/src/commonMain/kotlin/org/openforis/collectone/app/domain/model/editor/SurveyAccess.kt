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
package org.openforis.collectone.app.domain.model.editor

import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.InvitationStatus
import org.openforis.collectone.app.domain.model.InviteLinks
import org.openforis.collectone.app.domain.model.MembershipStatus
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationRole
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.hasPlatformAdmin
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.core.access.AccessCaller
import org.openforis.collectone.core.access.AccessControl
import org.openforis.collectone.core.access.SurveyRole
import org.openforis.collectone.proto.survey.AclEntry as ProtoAclEntry
import org.openforis.collectone.proto.survey.MembershipStatus as ProtoMembershipStatus
import org.openforis.collectone.proto.survey.Organization as ProtoOrganization
import org.openforis.collectone.proto.survey.OrganizationMember as ProtoOrganizationMember
import org.openforis.collectone.proto.survey.OrganizationRole as ProtoOrganizationRole
import org.openforis.collectone.proto.survey.Role as ProtoRole
import org.openforis.collectone.proto.survey.SharingPolicy as ProtoSharingPolicy
import org.openforis.collectone.proto.survey.SurveyAcl as ProtoSurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef as ProtoSurveyDef

/**
 * Resolves what a person may do in a survey from its sharing settings and the organization it
 * belongs to. Pure functions, shared by the web editor, the survey list, and tests.
 *
 * Access sources, from strongest to weakest:
 * 1. The survey owner is always a [CollaboratorRole.SURVEY_ORGANIZER].
 * 2. People on the survey's access control list get their accepted role.
 * 3. Managers of the survey's organization inherit [CollaboratorRole.SURVEY_ORGANIZER].
 * 4. With [SharingPolicy.ORGANIZATION], every active member of the organization can access the
 *    survey with [SharingSettings.defaultRole].
 * 5. With [SharingPolicy.ANYONE_WITH_LINK] or [SharingPolicy.PUBLIC], anyone can access the survey
 *    with [SharingSettings.defaultRole].
 */
object SurveyAccess {
  /**
   * The URL scheme the Collect One mobile apps register, so a page can open a survey in the
   * installed app: `collectone://surveys/<surveyId>`. Keep it in sync with the Android manifest,
   * the iOS `Info.plist`, and the web console's `open-survey.js`.
   */
  const val APP_LINK_SCHEME = "collectone"

  /**
   * Direct URL for opening or sharing a survey by [surveyId]: its page in the web console at
   * [baseUrl], which on a phone offers to open the survey in the mobile app instead.
   */
  fun surveyUrl(surveyId: String, baseUrl: String = InviteLinks.DEFAULT_WEB_BASE_URL): String =
    "${baseUrl.trimEnd('/')}/surveys/${surveyId.ifBlank { "draft" }}"

  /** The link that opens the survey with [surveyId] in the installed mobile app. */
  fun appSurveyUrl(surveyId: String): String = "$APP_LINK_SCHEME://surveys/$surveyId"

  /**
   * The survey ID in [text] when it is a survey link ([surveyUrl] from any host, or [appSurveyUrl],
   * optionally with a query or fragment) or a bare survey ID (a UUID), or `null` otherwise.
   */
  fun surveyIdFromLink(text: String): String? {
    val trimmed = text.trim()
    val path = trimmed.substringBefore('?').substringBefore('#').trimEnd('/')
    val candidate =
      if ("/surveys/" in path) path.substringAfterLast("/surveys/") else path.takeIf { '/' !in it }
    return candidate?.takeIf { SURVEY_ID.matches(it) }
  }

  private val SURVEY_ID =
    Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

  /**
   * The strongest role [email] or [userId] has in a survey with [sharing] that belongs to
   * [organization] (or `null` for a personal survey), or `null` if they can't open it at all.
   */
  fun roleOf(
    email: String,
    sharing: SharingSettings,
    organization: Organization?,
    isPlatformAdmin: Boolean = false,
    userId: String = "",
  ): CollaboratorRole? {
    val caller =
      AccessCaller(
        userId = userId,
        email = email,
        emailVerified = true,
        isAdmin = isPlatformAdmin,
      )
    val orgId = organization?.let { it.id.ifBlank { "org" } }.orEmpty()
    val surveyDef = ProtoSurveyDef(owner_id = sharing.ownerEmail, organization_id = orgId)
    val surveyAcl =
      ProtoSurveyAcl(
        owner_id = sharing.ownerEmail,
        sharing_policy = sharing.policy.toProto(),
        default_role = sharing.defaultRole.toProto(),
        entries =
          sharing.collaborators.map { collaborator ->
            ProtoAclEntry(
              user_id = collaborator.userId.orEmpty(),
              email = collaborator.email,
              role = collaborator.role.toProto(),
              invitation_status =
                when (collaborator.status) {
                  InvitationStatus.PENDING ->
                    ProtoAclEntry.InvitationStatus.INVITATION_STATUS_PENDING
                  InvitationStatus.ACCEPTED ->
                    ProtoAclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED
                },
            )
          },
      )
    val protoOrg = organization?.let { org ->
      ProtoOrganization(
        organization_id = orgId,
        listed = org.isListed,
        members =
          org.members.map { member ->
            ProtoOrganizationMember(
              user_id = member.userId.orEmpty(),
              email = member.email,
              role =
                when (member.role) {
                  OrganizationRole.MANAGER -> ProtoOrganizationRole.ORGANIZATION_ROLE_MANAGER
                  OrganizationRole.MEMBER -> ProtoOrganizationRole.ORGANIZATION_ROLE_MEMBER
                },
              status =
                when (member.status) {
                  MembershipStatus.ACTIVE -> ProtoMembershipStatus.MEMBERSHIP_STATUS_ACTIVE
                  MembershipStatus.INVITED -> ProtoMembershipStatus.MEMBERSHIP_STATUS_INVITED
                  MembershipStatus.REQUESTED -> ProtoMembershipStatus.MEMBERSHIP_STATUS_REQUESTED
                },
            )
          },
      )
    }
    return when (AccessControl.surveyRole(surveyDef, surveyAcl, caller, protoOrg)) {
      SurveyRole.OWNER,
      SurveyRole.SURVEY_ORGANIZER -> CollaboratorRole.SURVEY_ORGANIZER
      SurveyRole.DATA_COLLECTOR -> CollaboratorRole.DATA_COLLECTOR
      SurveyRole.VIEWER -> CollaboratorRole.VIEWER
      SurveyRole.NONE -> null
    }
  }

  private fun CollaboratorRole.toProto(): ProtoRole =
    when (this) {
      CollaboratorRole.VIEWER -> ProtoRole.ROLE_VIEWER
      CollaboratorRole.DATA_COLLECTOR -> ProtoRole.ROLE_DATA_COLLECTOR
      CollaboratorRole.SURVEY_ORGANIZER -> ProtoRole.ROLE_SURVEY_ORGANIZER
    }

  private fun SharingPolicy.toProto(): ProtoSharingPolicy =
    when (this) {
      SharingPolicy.RESTRICTED -> ProtoSharingPolicy.SHARING_POLICY_RESTRICTED
      SharingPolicy.ORGANIZATION -> ProtoSharingPolicy.SHARING_POLICY_ORGANIZATION
      SharingPolicy.ANYONE_WITH_LINK -> ProtoSharingPolicy.SHARING_POLICY_ANYONE_WITH_LINK
      SharingPolicy.PUBLIC -> ProtoSharingPolicy.SHARING_POLICY_PUBLIC
    }

  /**
   * Whether [email] or [userId] can open the Survey editor for a survey with [sharing] in
   * [organization].
   */
  fun canManage(
    email: String,
    sharing: SharingSettings,
    organization: Organization?,
    isPlatformAdmin: Boolean = false,
    userId: String = "",
  ): Boolean =
    roleOf(email, sharing, organization, isPlatformAdmin, userId) ==
      CollaboratorRole.SURVEY_ORGANIZER

  /**
   * Whether the user signed in as [email] may collect data in [survey]: never in a closed survey or
   * without one, always while nobody is signed in (the workbench and sample sessions have a blank
   * email), and otherwise as the survey's sharing settings and its organization among
   * [organizations] decide.
   *
   * A manager of the all-users or a synthetic (platform) organization is a platform admin, who may
   * collect in every survey.
   */
  fun canCollectData(
    survey: SurveyPreviewItem?,
    email: String,
    organizations: List<Organization>,
  ): Boolean {
    if (survey == null || survey.isClosed) return false
    if (email.isBlank()) return true
    val org = survey.organizationId?.let { orgId -> organizations.firstOrNull { it.id == orgId } }
    val isPlatformAdmin = organizations.hasPlatformAdmin(email)
    val sharing =
      SharingSettings(
        ownerEmail = survey.ownerEmail,
        policy = survey.sharingPolicy,
        peerDataVisibility = survey.peerDataVisibility,
        collectorConsentRequired = survey.collectorConsentRequired,
        collectorConsentText = survey.collectorConsentText,
        defaultRole = survey.defaultRole,
      )
    return canCollectData(
      email = email,
      sharing = sharing,
      organization = org,
      isPlatformAdmin = isPlatformAdmin,
    )
  }

  /** Whether [email] or [userId] can collect data in a survey with [sharing] in [organization]. */
  fun canCollectData(
    email: String,
    sharing: SharingSettings,
    organization: Organization?,
    isPlatformAdmin: Boolean = false,
    userId: String = "",
  ): Boolean {
    val role = roleOf(email, sharing, organization, isPlatformAdmin, userId) ?: return false
    return role == CollaboratorRole.DATA_COLLECTOR || role == CollaboratorRole.SURVEY_ORGANIZER
  }

  /** Whether [email] or [userId] can view a survey with [sharing] in [organization]. */
  fun canView(
    email: String,
    sharing: SharingSettings,
    organization: Organization?,
    isPlatformAdmin: Boolean = false,
    userId: String = "",
  ): Boolean = roleOf(email, sharing, organization, isPlatformAdmin, userId) != null

  /**
   * Problems in [sharing] given the survey's [organizationId], shown in the Sharing pane and
   * counted as publish-blocking issues.
   */
  fun issues(sharing: SharingSettings, organizationId: String?): List<DomainMessage> = buildList {
    if (sharing.policy == SharingPolicy.ORGANIZATION && organizationId == null) {
      add(
        EditorIssueMessage.SHARING_ORGANIZATION_MISSING.message(
          DomainMessage.Label(SharingPolicy.ORGANIZATION)
        )
      )
    }
  }
}

/** Direct URL for opening or sharing a survey by [surveyId]. */
fun InviteLinks.surveyUrl(
  surveyId: String,
  baseUrl: String = InviteLinks.DEFAULT_WEB_BASE_URL,
): String = SurveyAccess.surveyUrl(surveyId, baseUrl)
