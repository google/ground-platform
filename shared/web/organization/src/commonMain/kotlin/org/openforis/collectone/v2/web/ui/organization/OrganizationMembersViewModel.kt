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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.AuthProfile
import org.openforis.collectone.v2.app.domain.model.CachedProfile
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationRole
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.domain.model.OrganizationNotice
import org.openforis.collectone.v2.web.domain.model.toMemberProfile
import org.openforis.collectone.v2.web.domain.repository.OpenOrganizationRepository
import org.openforis.collectone.v2.web.domain.usecase.InviteOrganizationMemberUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase.MemberRemoval
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase.RoleChangeRefusal
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage
import org.openforis.collectone.v2.web.ui.text.toOrganizationMessage

/**
 * ViewModel for organization membership intents (invites, join requests, roles, and removal).
 * Shares [OpenOrganizationRepository] with [OrganizationViewModel] so notices, saving state, and
 * returning to the directory on self-removal update atomically.
 */
class OrganizationMembersViewModel(
  organizationRepository: OrganizationRepository,
  authRepository: AuthRepository,
  private val openOrganizationRepository: OpenOrganizationRepository,
  private val manageMembersUseCase: ManageOrganizationMembersUseCase,
  private val inviteMemberUseCase: InviteOrganizationMemberUseCase,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), OrganizationMembershipActions {

  private data class Data(
    val organizations: List<Organization> = emptyList(),
    val profile: AuthProfile = AuthProfile("", "", ""),
  )

  private val data: StateFlow<Data> =
    combine(organizationRepository.observeOrganizations(), authRepository.observeSession()) {
        organizations,
        auth ->
        Data(organizations = organizations, profile = auth.profile)
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, Data())

  private val mutableEvents =
    MutableSharedFlow<OrganizationEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of membership actions that the app shell applies (e.g. leaving an organization). */
  val events: Flow<OrganizationEvent> = mutableEvents.asSharedFlow()

  private fun organization(organizationId: String): Organization? =
    data.value.organizations.firstOrNull { it.id == organizationId }

  private val signedInEmail: String
    get() = data.value.profile.email

  private val signedInProfile: CachedProfile
    get() = data.value.profile.toMemberProfile()

  private fun launchSaving(block: suspend () -> Unit): Job = viewModelScope.launch {
    openOrganizationRepository.update { it.copy(isSaving = true) }
    try {
      block()
    } finally {
      openOrganizationRepository.update { it.copy(isSaving = false) }
    }
  }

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
              OrganizationNotice.RoleAllUsers(refusal.organizationName)
            RoleChangeRefusal.LastManager -> OrganizationNotice.LastManagerRole
            RoleChangeRefusal.NotFound -> OrganizationNotice.NotFound
          }
        openOrganizationRepository.update { it.copy(notice = notice) }
      }
    }
  }

  override fun removeMember(organizationId: String, email: String) {
    val remover = signedInEmail
    launchSaving {
      when (val removal = manageMembersUseCase.removeMember(organizationId, email, remover)) {
        MemberRemoval.NotFound ->
          openOrganizationRepository.update { it.copy(notice = OrganizationNotice.NotFound) }
        MemberRemoval.Refused ->
          openOrganizationRepository.update {
            it.copy(notice = OrganizationNotice.LastManagerLeave)
          }
        is MemberRemoval.Removed ->
          if (removal.wasSelf) {
            openOrganizationRepository.update {
              it.copy(
                openOrganizationId = null,
                notice = OrganizationNotice.Left(removal.organization.name),
              )
            }
            mutableEvents.tryEmit(OrganizationEvent.OrganizationsOpened)
          }
      }
    }
  }
}
