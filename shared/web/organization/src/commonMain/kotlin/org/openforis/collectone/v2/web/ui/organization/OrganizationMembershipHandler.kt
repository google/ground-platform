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
package org.openforis.collectone.v2.web.ui.organization

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationRole
import org.openforis.collectone.v2.web.domain.usecase.InviteOrganizationMemberUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase.MemberRemoval
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase.RoleChangeRefusal
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_notice_last_manager_leave
import org.openforis.collectone.v2.web.resources.org_notice_last_manager_role
import org.openforis.collectone.v2.web.resources.org_notice_left
import org.openforis.collectone.v2.web.resources.org_notice_role_all_users
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage
import org.openforis.collectone.v2.web.ui.text.organizationMessage
import org.openforis.collectone.v2.web.ui.text.toOrganizationMessage

/** An organization's members: invitations, requests to join, and roles. */
internal class OrganizationMembershipHandler(
  private val core: OrganizationStore,
  private val manageMembersUseCase: ManageOrganizationMembersUseCase,
  private val inviteMemberUseCase: InviteOrganizationMemberUseCase,
) : OrganizationMembershipActions {
  private fun launchSaving(block: suspend () -> Unit): Job = core.launchSaving(block)

  private fun organization(organizationId: String): Organization? =
    core.organization(organizationId)

  private fun returnToOrganizations(notice: OrganizationMessage?) =
    core.returnToOrganizations(notice)

  private val signedInEmail
    get() = core.signedInEmail

  private val signedInProfile
    get() = core.signedInProfile

  // --- Membership ---

  override fun inviteMember(
    organizationId: String,
    email: String,
    role: OrganizationRole,
  ): OrganizationMessage? {
    inviteMemberUseCase.inviteError(organization(organizationId), email, role)?.let {
      return it.toOrganizationMessage()
    }
    launchSaving { inviteMemberUseCase(organizationId, email, role) }
    return null
  }

  override fun resetInviteLink(organizationId: String, email: String) {
    launchSaving { inviteMemberUseCase.resetInviteLink(organizationId, email) }
  }

  override fun acceptInvite(
    organizationId: String,
    email: String,
    displayName: String,
    photoUrl: String?,
  ): OrganizationMessage? {
    inviteMemberUseCase.acceptError(displayName)?.let {
      return it.toOrganizationMessage()
    }
    launchSaving { inviteMemberUseCase.acceptInvite(organizationId, email, displayName, photoUrl) }
    return null
  }

  override fun requestToJoin(organizationId: String) {
    launchSaving {
      manageMembersUseCase.requestToJoin(organizationId, signedInEmail, signedInProfile)
    }
  }

  override fun approveRequest(organizationId: String, email: String) {
    launchSaving { manageMembersUseCase.approveRequest(organizationId, email) }
  }

  override fun setMemberRole(organizationId: String, email: String, role: OrganizationRole) {
    launchSaving {
      val updated = manageMembersUseCase.setMemberRole(organizationId, email, role)
      if (updated == null) {
        val refusal = manageMembersUseCase.roleChangeRefusal(organization(organizationId), role)
        val notice =
          when (refusal) {
            is RoleChangeRefusal.EveryoneIsMember ->
              organizationMessage(Res.string.org_notice_role_all_users, refusal.organizationName)
            RoleChangeRefusal.LastManager ->
              organizationMessage(Res.string.org_notice_last_manager_role)
          }
        core.update { it.copy(notice = notice) }
      }
    }
  }

  override fun removeMember(organizationId: String, email: String) {
    val remover = signedInEmail
    launchSaving {
      when (val removal = manageMembersUseCase.removeMember(organizationId, email, remover)) {
        MemberRemoval.Refused ->
          core.update {
            it.copy(notice = organizationMessage(Res.string.org_notice_last_manager_leave))
          }
        is MemberRemoval.Removed ->
          if (removal.wasSelf) {
            returnToOrganizations(
              notice = organizationMessage(Res.string.org_notice_left, removal.organization.name)
            )
          }
      }
    }
  }
}
