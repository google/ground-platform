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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.AuthProfile
import org.openforis.collectone.v2.app.domain.model.CachedProfile
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationRole
import org.openforis.collectone.v2.app.domain.model.OrganizationType
import org.openforis.collectone.v2.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.domain.model.toMemberProfile
import org.openforis.collectone.v2.web.domain.model.withDetails
import org.openforis.collectone.v2.web.domain.repository.OpenOrganizationRepository
import org.openforis.collectone.v2.web.domain.usecase.CreateOrganizationUseCase
import org.openforis.collectone.v2.web.domain.usecase.InviteOrganizationMemberUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase.MemberRemoval
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase.RoleChangeRefusal
import org.openforis.collectone.v2.web.domain.usecase.UpdateOrganizationUseCase
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_notice_create_failed
import org.openforis.collectone.v2.web.resources.org_notice_create_failed_country
import org.openforis.collectone.v2.web.resources.org_notice_created
import org.openforis.collectone.v2.web.resources.org_notice_deleted
import org.openforis.collectone.v2.web.resources.org_notice_last_manager_leave
import org.openforis.collectone.v2.web.resources.org_notice_last_manager_role
import org.openforis.collectone.v2.web.resources.org_notice_left
import org.openforis.collectone.v2.web.resources.org_notice_role_all_users
import org.openforis.collectone.v2.web.resources.org_notice_save_failed_country
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage
import org.openforis.collectone.v2.web.ui.text.organizationMessage
import org.openforis.collectone.v2.web.ui.text.toOrganizationMessage

/** Moving between the organizations directory and an organization's page, and its notices. */
interface OrganizationNavigationActions {
  /** Shows [organizationId] on the organization page. */
  fun openOrganization(organizationId: String)

  /** Shows the platform admin panel. */
  fun openAdminPanel()

  /** Shows the organizations directory. */
  fun openOrganizations()

  fun dismissNotice()
}

/** Creating, updating, and deleting organizations. */
interface OrganizationLifecycleActions {
  /**
   * Creates an organization managed by the signed-in user, opens it once it's stored, and returns
   * its ID. [organizationType] and the ISO 3166-1 alpha-2 [countryCode] are optional (`null` or
   * blank means not specified); an unknown country code stores nothing and shows a notice instead.
   */
  fun createOrganization(
    name: String,
    description: String,
    isListed: Boolean,
    organizationType: OrganizationType? = null,
    countryCode: String? = null,
  ): String

  /**
   * Saves the organization's profile fields. Only Managers may call this. A blank [countryCode]
   * clears the country; an unknown one saves nothing and shows a notice instead. A null or blank
   * [logoUrl] clears the organization's logo so it falls back to its letter badge. Type, country,
   * and logo are ignored for the synthetic `"All users"` organization.
   */
  fun updateOrganizationDetails(
    organizationId: String,
    name: String,
    description: String,
    websiteUrl: String,
    isListed: Boolean,
    organizationType: OrganizationType?,
    countryCode: String?,
    logoUrl: String? = null,
  )

  /**
   * Keeps organization [organizationId]'s data out of platform-wide impact numbers when [exclude]
   * is true (`Organization.exclude_from_platform_aggregates`). Only Managers may call this; ignored
   * for the synthetic `"All users"` organization.
   */
  fun setExcludeFromPlatformAggregates(organizationId: String, exclude: Boolean)

  /** Updates fine-grained cost and quota limits for [organizationId]. */
  fun updateOrganizationQuotaLimits(organizationId: String, limits: QuotaLimitsConfig)

  /** Deletes the organization; its surveys become personal surveys. Returns to the directory. */
  fun deleteOrganization(organizationId: String)
}

/** An organization's members: invitations, requests to join, and roles. */
interface OrganizationMembershipActions {
  /**
   * Invites [email] to [organizationId] with [role]. Returns an error message for an invalid or
   * already-present address, or `null` when the invite was sent.
   */
  fun inviteMember(
    organizationId: String,
    email: String,
    role: OrganizationRole,
  ): OrganizationMessage?

  /** Issues a new invite link for a pending invite, invalidating the old one. */
  fun resetInviteLink(organizationId: String, email: String)

  /**
   * Simulates the invitee opening their link and accepting. Returns an error message, or `null`.
   */
  fun acceptInvite(
    organizationId: String,
    email: String,
    displayName: String,
    photoUrl: String?,
  ): OrganizationMessage?

  /** Asks to join a listed organization as the signed-in user. */
  fun requestToJoin(organizationId: String)

  fun approveRequest(organizationId: String, email: String)

  /** Changes a member's role. Refusals (demoting the last Manager) surface as a notice. */
  fun setMemberRole(organizationId: String, email: String, role: OrganizationRole)

  /**
   * Removes a member, declines a join request, or revokes an invite. Refusals (removing the last
   * Manager) surface as a notice. Removing yourself returns to the directory.
   */
  fun removeMember(organizationId: String, email: String)
}

/**
 * User intents of the web organizations directory and of an organization's page, details, and
 * members. Implemented by [OrganizationViewModel].
 */
interface OrganizationActions :
  OrganizationNavigationActions, OrganizationLifecycleActions, OrganizationMembershipActions

/**
 * ViewModel of the web organizations directory and of an organization's page, details, and members.
 *
 * It keeps which organization the page shows and the notice of the last action, which change
 * together: opening an organization clears the notice, and deleting or leaving one returns to the
 * directory with a notice. Organizations are created, updated, and deleted through
 * [CreateOrganizationUseCase] and [UpdateOrganizationUseCase]; members are invited and managed
 * through [InviteOrganizationMemberUseCase] and [ManageOrganizationMembersUseCase].
 *
 * The organization the page shows is also recorded in [OpenOrganizationRepository], for whatever
 * lists that organization's content. Page changes are published as [OrganizationEvent]s for the app
 * shell.
 */
class OrganizationViewModel(
  private val organizationRepository: OrganizationRepository,
  surveyRepository: SurveyRepository,
  authRepository: AuthRepository,
  openOrganizationRepository: OpenOrganizationRepository,
  private val createOrganizationUseCase: CreateOrganizationUseCase,
  private val updateOrganizationUseCase: UpdateOrganizationUseCase,
  private val manageMembersUseCase: ManageOrganizationMembersUseCase,
  private val inviteMemberUseCase: InviteOrganizationMemberUseCase,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), OrganizationActions {

  /** Everything the organization pages read from the local data store. */
  private data class Data(
    val organizations: List<Organization> = emptyList(),
    val surveys: List<SurveyPreviewItem> = emptyList(),
    val activeSurveyId: String = "",
    val isSignedIn: Boolean = false,
    val profile: AuthProfile = AuthProfile("", "", ""),
  )

  /** Session (non-persisted) state of the organization pages. */
  private data class Session(
    val openOrganizationId: String? = null,
    val notice: OrganizationMessage? = null,
    val isSaving: Boolean = false,
  )

  private val data: StateFlow<Data> =
    combine(
        organizationRepository.observeOrganizations(),
        surveyRepository.observeSurveys(),
        surveyRepository.observeActiveSurveyId(),
        authRepository.observeSession(),
      ) { organizations, surveys, activeSurveyId, auth ->
        Data(
          organizations = organizations,
          surveys = surveys,
          activeSurveyId = activeSurveyId,
          isSignedIn = auth.isSignedIn,
          profile = auth.profile,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, Data())

  private val mutableSession = MutableStateFlow(Session())

  init {
    // Whatever lists the open organization's content (its library) follows it from the repository.
    viewModelScope.launch {
      mutableSession.collect {
        openOrganizationRepository.setOpenOrganization(it.openOrganizationId)
      }
    }
  }

  private val mutableEvents =
    MutableSharedFlow<OrganizationEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of organization actions that the app shell applies outside this slice. */
  val events: Flow<OrganizationEvent> = mutableEvents.asSharedFlow()

  val uiState: StateFlow<OrganizationUiState> =
    combine(data, mutableSession, ::buildUiState)
      .stateIn(viewModelScope, SharingStarted.Eagerly, OrganizationUiState())

  private fun buildUiState(data: Data, session: Session) =
    OrganizationUiState(
      organizations = data.organizations,
      surveys = data.surveys,
      activeSurveyId = data.activeSurveyId,
      isSignedIn = data.isSignedIn,
      signedInUserEmail = data.profile.email,
      signedInUserName = data.profile.displayName,
      openOrganizationId = session.openOrganizationId,
      notice = session.notice,
      isSaving = session.isSaving,
    )

  /**
   * Runs [block] on [viewModelScope] while [OrganizationUiState.isSaving] is set, so the UI can
   * disable duplicate submit actions while a repository write is in flight.
   */
  private fun launchSaving(block: suspend () -> Unit): Job = viewModelScope.launch {
    mutableSession.update { it.copy(isSaving = true) }
    try {
      block()
    } finally {
      mutableSession.update { it.copy(isSaving = false) }
    }
  }

  /** Returns session state to its defaults (used by session resets). */
  fun reset() {
    mutableSession.value = Session()
  }

  private fun organization(organizationId: String): Organization? =
    data.value.organizations.firstOrNull { it.id == organizationId }

  private val signedInEmail: String
    get() = data.value.profile.email

  /** The signed-in user's cached profile, as recorded on memberships they create or request. */
  private val signedInProfile: CachedProfile
    get() = data.value.profile.toMemberProfile()

  /**
   * Clears the open organization, posts an optional feedback [notice] banner on the Organizations
   * list, and emits [OrganizationEvent.OrganizationsOpened] so the router updates the browser URL.
   */
  private fun returnToOrganizations(notice: OrganizationMessage?) {
    mutableSession.update { it.copy(openOrganizationId = null, notice = notice) }
    mutableEvents.tryEmit(OrganizationEvent.OrganizationsOpened)
  }

  // --- Navigation & notices ---

  override fun openAdminPanel() {
    mutableSession.update { it.copy(openOrganizationId = Organization.ALL_USERS_ID, notice = null) }
    mutableEvents.tryEmit(OrganizationEvent.AdminPanelOpened)
  }

  override fun openOrganization(organizationId: String) {
    if (organizationId == Organization.ALL_USERS_ID) {
      openAdminPanel()
      return
    }
    mutableSession.update { it.copy(openOrganizationId = organizationId, notice = null) }
    mutableEvents.tryEmit(OrganizationEvent.OrganizationOpened(organizationId))
  }

  override fun openOrganizations() {
    mutableSession.update { it.copy(notice = null) }
    mutableEvents.tryEmit(OrganizationEvent.OrganizationsOpened)
  }

  override fun dismissNotice() {
    mutableSession.update { it.copy(notice = null) }
  }

  // --- Organization lifecycle ---

  override fun createOrganization(
    name: String,
    description: String,
    isListed: Boolean,
    organizationType: OrganizationType?,
    countryCode: String?,
  ): String {
    val organization =
      createOrganizationUseCase.newOrganization(
        name = name,
        description = description,
        isListed = isListed,
        existingOrganizations = data.value.organizations,
        organizationType = organizationType,
        countryCode = countryCode,
      )
    launchSaving {
      val failure =
        when (createOrganizationUseCase.create(organization, signedInEmail, signedInProfile)) {
          is CreateOrganizationUseCase.Creation.Created -> null
          CreateOrganizationUseCase.Creation.InvalidCountry ->
            organizationMessage(Res.string.org_notice_create_failed_country, organization.name)
          CreateOrganizationUseCase.Creation.NotStored ->
            organizationMessage(Res.string.org_notice_create_failed, organization.name)
        }
      if (failure != null) {
        mutableSession.update { it.copy(notice = failure) }
        return@launchSaving
      }
      // Open it only once it's in the store, so the organization page never sees it missing.
      openOrganization(organization.id)
      mutableSession.update {
        it.copy(notice = organizationMessage(Res.string.org_notice_created, organization.name))
      }
    }
    return organization.id
  }

  /** Applies [transform] to the stored organization with [organizationId]. */
  private fun updateOrganization(
    organizationId: String,
    transform: (Organization) -> Organization,
  ) {
    launchSaving { updateOrganizationUseCase(organizationId, transform) }
  }

  override fun updateOrganizationDetails(
    organizationId: String,
    name: String,
    description: String,
    websiteUrl: String,
    isListed: Boolean,
    organizationType: OrganizationType?,
    countryCode: String?,
    logoUrl: String?,
  ) {
    if (updateOrganizationUseCase.detailsError(countryCode) != null) {
      mutableSession.update {
        it.copy(notice = organizationMessage(Res.string.org_notice_save_failed_country))
      }
      return
    }
    updateOrganization(organizationId) {
      it.withDetails(
        name = name,
        description = description,
        websiteUrl = websiteUrl,
        isListed = isListed,
        organizationType = organizationType,
        countryCode = countryCode,
        logoUrl = logoUrl,
      )
    }
  }

  override fun setExcludeFromPlatformAggregates(organizationId: String, exclude: Boolean) {
    val organization = organization(organizationId) ?: return
    if (!updateOrganizationUseCase.canExcludeFromPlatformAggregates(organization, signedInEmail)) {
      return
    }
    launchSaving {
      updateOrganizationUseCase.setExcludeFromPlatformAggregates(organizationId, exclude)
    }
  }

  override fun updateOrganizationQuotaLimits(organizationId: String, limits: QuotaLimitsConfig) {
    launchSaving { updateOrganizationUseCase.setQuotaLimits(organizationId, limits) }
  }

  override fun deleteOrganization(organizationId: String) {
    val name = organization(organizationId)?.name
    launchSaving { organizationRepository.deleteOrganization(organizationId) }
    returnToOrganizations(
      notice = name?.let { organizationMessage(Res.string.org_notice_deleted, it) }
    )
  }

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
        mutableSession.update { it.copy(notice = notice) }
      }
    }
  }

  override fun removeMember(organizationId: String, email: String) {
    val remover = signedInEmail
    launchSaving {
      when (val removal = manageMembersUseCase.removeMember(organizationId, email, remover)) {
        MemberRemoval.Refused ->
          mutableSession.update {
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
