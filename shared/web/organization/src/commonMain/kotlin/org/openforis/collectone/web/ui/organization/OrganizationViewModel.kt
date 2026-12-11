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
package org.openforis.collectone.web.ui.organization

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
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationCreationPolicy
import org.openforis.collectone.app.domain.model.OrganizationRole
import org.openforis.collectone.app.domain.model.OrganizationType
import org.openforis.collectone.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.model.OrganizationNotice
import org.openforis.collectone.web.domain.model.toMemberProfile
import org.openforis.collectone.web.domain.model.withDetails
import org.openforis.collectone.web.domain.repository.OpenOrganizationRepository
import org.openforis.collectone.web.domain.repository.OrganizationSessionState
import org.openforis.collectone.web.domain.usecase.CreateOrganizationUseCase
import org.openforis.collectone.web.domain.usecase.UpdateOrganizationUseCase
import org.openforis.collectone.web.ui.text.OrganizationMessage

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
  fun createOrganization(
    name: String,
    description: String,
    isListed: Boolean,
    organizationType: OrganizationType? = null,
    countryCode: String? = null,
  ): String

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

  fun setExcludeFromPlatformAggregates(organizationId: String, exclude: Boolean)

  fun updateOrganizationQuotaLimits(organizationId: String, limits: QuotaLimitsConfig)

  fun updateOrganizationCostControls(
    organizationId: String,
    limits: QuotaLimitsConfig,
    creationPolicy: OrganizationCreationPolicy? = null,
  ) {
    updateOrganizationQuotaLimits(organizationId, limits)
  }

  fun deleteOrganization(organizationId: String)
}

/** Inviting, approving, and removing organization members, and changing their roles. */
interface OrganizationMembershipActions {
  fun inviteMember(
    organizationId: String,
    email: String,
    role: OrganizationRole,
  ): OrganizationMessage?

  fun resetInviteLink(organizationId: String, email: String)

  fun requestToJoin(organizationId: String)

  fun approveRequest(organizationId: String, email: String)

  fun setMemberRole(organizationId: String, email: String, role: OrganizationRole)

  fun removeMember(organizationId: String, email: String)
}

/**
 * User intents of the web organizations directory and of an organization's page and details.
 * Implemented by [OrganizationViewModel].
 */
interface OrganizationActions : OrganizationNavigationActions, OrganizationLifecycleActions

/**
 * ViewModel of the web organizations directory and of an organization's page and details.
 *
 * Session state (open organization ID, notice, saving flag) lives in [OpenOrganizationRepository],
 * shared atomically with [OrganizationMembersViewModel] and observed by
 * [OrganizationLibraryViewModel].
 */
class OrganizationViewModel(
  private val organizationRepository: OrganizationRepository,
  surveyRepository: SurveyRepository,
  authRepository: AuthRepository,
  private val openOrganizationRepository: OpenOrganizationRepository,
  private val createOrganizationUseCase: CreateOrganizationUseCase,
  private val updateOrganizationUseCase: UpdateOrganizationUseCase,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), OrganizationActions {

  private data class Data(
    val organizations: List<Organization> = emptyList(),
    val surveys: List<SurveyPreviewItem> = emptyList(),
    val activeSurveyId: String = "",
    val isSignedIn: Boolean = false,
    val profile: AuthProfile = AuthProfile("", "", ""),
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

  private val mutableEvents =
    MutableSharedFlow<OrganizationEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of organization actions that the app shell applies outside this slice. */
  val events: Flow<OrganizationEvent> = mutableEvents.asSharedFlow()

  val uiState: StateFlow<OrganizationUiState> =
    combine(data, openOrganizationRepository.session, ::buildUiState)
      .stateIn(viewModelScope, SharingStarted.Eagerly, OrganizationUiState())

  private fun buildUiState(data: Data, session: OrganizationSessionState) =
    OrganizationUiState(
      organizations = data.organizations,
      surveys = data.surveys,
      activeSurveyId = data.activeSurveyId,
      isSignedIn = data.isSignedIn,
      signedInUserEmail = data.profile.email,
      signedInUserName = data.profile.displayName,
      openOrganizationId = session.openOrganizationId,
      notice = session.notice?.toOrganizationMessage(),
      isSaving = session.isSaving,
    )

  private fun launchSaving(block: suspend () -> Unit): Job = viewModelScope.launch {
    openOrganizationRepository.update { it.copy(isSaving = true) }
    try {
      block()
    } finally {
      openOrganizationRepository.update { it.copy(isSaving = false) }
    }
  }

  /** Returns session state to its defaults (used by session resets). */
  fun reset() {
    openOrganizationRepository.clear()
  }

  private fun organization(organizationId: String): Organization? =
    data.value.organizations.firstOrNull { it.id == organizationId }

  private val signedInEmail: String
    get() = data.value.profile.email

  private val signedInProfile: CachedProfile
    get() = data.value.profile.toMemberProfile()

  private fun returnToOrganizations(notice: OrganizationNotice?) {
    openOrganizationRepository.update { it.copy(openOrganizationId = null, notice = notice) }
    mutableEvents.tryEmit(OrganizationEvent.OrganizationsOpened)
  }

  // --- Navigation & notices ---

  override fun openAdminPanel() {
    openOrganizationRepository.update {
      it.copy(openOrganizationId = Organization.ALL_USERS_ID, notice = null)
    }
    mutableEvents.tryEmit(OrganizationEvent.AdminPanelOpened)
  }

  override fun openOrganization(organizationId: String) {
    if (organizationId == Organization.ALL_USERS_ID) {
      openAdminPanel()
      return
    }
    openOrganizationRepository.update {
      it.copy(openOrganizationId = organizationId, notice = null)
    }
    mutableEvents.tryEmit(OrganizationEvent.OrganizationOpened(organizationId))
  }

  override fun openOrganizations() {
    openOrganizationRepository.update { it.copy(notice = null) }
    mutableEvents.tryEmit(OrganizationEvent.OrganizationsOpened)
  }

  override fun dismissNotice() {
    openOrganizationRepository.update { it.copy(notice = null) }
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
    if (!uiState.value.canCreateOrganization) {
      openOrganizationRepository.update {
        it.copy(notice = OrganizationNotice.CreateFailed(organization.name))
      }
      return organization.id
    }
    launchSaving {
      val failure =
        when (createOrganizationUseCase.create(organization, signedInEmail, signedInProfile)) {
          is CreateOrganizationUseCase.Creation.Created -> null
          CreateOrganizationUseCase.Creation.InvalidCountry ->
            OrganizationNotice.CreateFailedCountry(organization.name)
          CreateOrganizationUseCase.Creation.NotStored ->
            OrganizationNotice.CreateFailed(organization.name)
        }
      if (failure != null) {
        openOrganizationRepository.update { it.copy(notice = failure) }
        return@launchSaving
      }
      openOrganization(organization.id)
      openOrganizationRepository.update {
        it.copy(notice = OrganizationNotice.Created(organization.name))
      }
    }
    return organization.id
  }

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
      openOrganizationRepository.update {
        it.copy(notice = OrganizationNotice.SaveFailedCountry)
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

  override fun updateOrganizationCostControls(
    organizationId: String,
    limits: QuotaLimitsConfig,
    creationPolicy: OrganizationCreationPolicy?,
  ) {
    launchSaving {
      updateOrganizationUseCase.setCostControls(organizationId, limits, creationPolicy)
    }
  }

  override fun deleteOrganization(organizationId: String) {
    val name = organization(organizationId)?.name
    launchSaving { organizationRepository.deleteOrganization(organizationId) }
    returnToOrganizations(notice = name?.let { OrganizationNotice.Deleted(it) })
  }
}
