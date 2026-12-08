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
package org.openforis.collectone.web.ui.surveyeditor

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.domain.model.ImpactEvent
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.withDefaultLanguage
import org.openforis.collectone.app.domain.model.editor.withImagerySourceToggled
import org.openforis.collectone.app.domain.model.editor.withOrganization
import org.openforis.collectone.app.domain.model.editor.withProgramToggled
import org.openforis.collectone.app.domain.model.editor.withPurposeToggled
import org.openforis.collectone.app.domain.model.editor.withSupportedLanguage
import org.openforis.collectone.app.domain.model.editor.withoutSupportedLanguage
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.LibraryRepository
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.PlaceRepository
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_survey_area_required
import org.openforis.collectone.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.web.ui.text.EditorDefaultNames
import org.openforis.collectone.web.ui.text.EditorText
import org.openforis.collectone.web.ui.text.loadEditorDefaultNames

/**
 * Screen state of the Survey editor's Details pane (metadata, area, languages, purposes, quotas).
 */
data class SurveyDetailsUiState(
  val surveyId: String = "",
  val details: SurveyDetails = SurveyDetails(surveyId = "", title = "", description = ""),
  val sharing: SharingSettings = SharingSettings(ownerEmail = ""),
  val forms: List<SurveyEditorForm> = emptyList(),
  val datasets: List<EntityDataset> = emptyList(),
  val organizations: List<Organization> = emptyList(),
  val signedInUserEmail: String = "",
  val localPlaces: List<SurveyPlaceItem> = emptyList(),
  val hasLiveGeocoder: Boolean = false,
  val library: FormLibraryContext = FormLibraryContext(),
  val lifecycleState: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
  val canManageSurvey: Boolean = false,
  val activity: List<ImpactEvent> = emptyList(),
  val isDirty: Boolean = false,
  val hasUnpublishedChanges: Boolean = false,
  val isSaving: Boolean = false,
  val organizationNotice: EditorText? = null,
) {
  val isDraft: Boolean
    get() = lifecycleState == SurveyLifecycleState.DRAFT

  val isReadOnly: Boolean
    get() =
      lifecycleState == SurveyLifecycleState.CLOSED ||
        lifecycleState == SurveyLifecycleState.ARCHIVED

  val mapLayers: List<EntityDataset>
    get() = datasets.filter { it.kind == DatasetKind.MAP_LAYER }

  val dataTables: List<EntityDataset>
    get() = datasets.filter { it.kind == DatasetKind.DATA_TABLE }

  val detailsIssues: List<org.jetbrains.compose.resources.StringResource>
    get() {
      val area = details.surveyArea
      return if (area == null || area.parts.isEmpty()) {
        listOf(Res.string.surveyeditor_survey_area_required)
      } else {
        emptyList()
      }
    }

  fun organization(organizationId: String?): Organization? = organizationId?.let { id ->
    organizations.firstOrNull { it.id == id }
  }

  val organization: Organization?
    get() = details.organizationId?.let { id -> organizations.firstOrNull { it.id == id } }

  /** Platform-wide imagery sources configured on the synthetic `"All users"` organization. */
  val allUsersImagerySources: List<ImagerySource>
    get() =
      (organizations.firstOrNull { it.id == Organization.ALL_USERS_ID }
          ?: organizations.firstOrNull { it.isSynthetic })
        ?.imagerySources
        .orEmpty()

  /** Imagery sources configured on the survey's own (non-synthetic) organization. */
  val organizationImagerySources: List<ImagerySource>
    get() = organization?.takeIf { !it.isAllUsers }?.imagerySources.orEmpty()

  val signedInUserOrganizations: List<Organization>
    get() = organizations.filter { it.isMember(signedInUserEmail) }
}

/**
 * ViewModel for the Survey editor's Details pane: title, description, languages, survey area,
 * organization, purposes, programs, and quota limits over [draftEditing].
 */
class SurveyDetailsViewModel(
  private val draftEditing: SurveyDraftEditingRepository,
  organizationRepository: OrganizationRepository,
  authRepository: AuthRepository,
  private val placeRepository: PlaceRepository,
  libraryRepository: LibraryRepository? = null,
  settingsRepository: SettingsRepository? = null,
  loadDefaultNames: suspend (String) -> EditorDefaultNames = ::loadEditorDefaultNames,
  canManageLibrary: Boolean = false,
  private val coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), SurveyDetailsActions, PurposeActions {

  private val resolveLibraryUseCase = ResolveLibraryUseCase()
  private val defaultNames =
    observeDefaultNames(settingsRepository, loadDefaultNames)
      .stateIn(coroutineScope, SharingStarted.Eagerly, EditorDefaultNames.ENGLISH)

  val uiState: StateFlow<SurveyDetailsUiState> =
    combine(
        combine(
          draftEditing.activeSurvey,
          draftEditing.session.distinctUntilChanged { old, new ->
            old.copy(forms = new.forms) == new
          },
          organizationRepository.observeOrganizations(),
          authRepository.observeSession(),
          placeRepository.observeLocalPlaces(),
        ) { active, editing, orgs, auth, places ->
          BaseDetailsInputs(active, editing, orgs, auth.profile.email, places)
        },
        libraryRepository?.observeLibraries() ?: flowOf(emptyMap()),
      ) { base, libraries ->
        val active = base.active
        val editing = base.editing
        val orgs = base.organizations
        val email = base.signedInUserEmail
        val draft = editing.draft(active)
        val opened = editing.opened(active)
        val lifecycleState = active.survey?.state ?: SurveyLifecycleState.PUBLISHED
        val libraryContext =
          resolveLibraryContextFor(
            details = draft.details,
            organizations = orgs,
            email = email,
            libraries = libraries,
            resolveLibraryUseCase = resolveLibraryUseCase,
            canManageLibrary = canManageLibrary,
          )
        SurveyDetailsUiState(
          surveyId = active.surveyId,
          details = draft.details,
          sharing = draft.sharing,
          forms = draft.forms,
          datasets = draft.datasets,
          organizations = orgs,
          signedInUserEmail = email,
          localPlaces = base.localPlaces,
          hasLiveGeocoder = placeRepository.hasLiveGeocoder,
          library = libraryContext,
          lifecycleState = lifecycleState,
          canManageSurvey = canManageSurveyFor(active, editing, draft, email, orgs),
          activity = active.activity,
          isDirty = editing.draft != null && draft != opened,
          hasUnpublishedChanges = draft.copy(nextKeyId = 0) != opened.copy(nextKeyId = 0),
          isSaving = editing.isSaving,
          organizationNotice = editing.notice?.toEditorText(),
        )
      }
      .stateIn(coroutineScope, SharingStarted.Eagerly, SurveyDetailsUiState())

  private data class BaseDetailsInputs(
    val active: org.openforis.collectone.web.domain.model.editor.ActiveSurveyDraft,
    val editing: org.openforis.collectone.web.domain.model.editor.SurveyDraftEditingSession,
    val organizations: List<Organization>,
    val signedInUserEmail: String,
    val localPlaces: List<SurveyPlaceItem>,
  )

  override fun updateDetails(transform: (SurveyDetails) -> SurveyDetails) {
    draftEditing.editWith(defaultNames.value) { details = transform(details) }
  }

  override fun updateQuotaLimits(transform: (QuotaLimitsConfig) -> QuotaLimitsConfig) =
    updateDetails {
      it.copy(quotaLimits = transform(it.quotaLimits))
    }

  override fun addSupportedLanguage(code: String) = updateDetails { it.withSupportedLanguage(code) }

  override fun removeSupportedLanguage(code: String) = updateDetails {
    it.withoutSupportedLanguage(code)
  }

  override fun setDefaultLanguage(code: String) = updateDetails { it.withDefaultLanguage(code) }

  override fun setSurveyArea(area: SurveyArea?) = updateDetails { it.copy(surveyArea = area) }

  override fun toggleImagerySource(sourceId: String) = updateDetails {
    it.withImagerySourceToggled(sourceId)
  }

  override fun setOrganization(organizationId: String?) =
    draftEditing.editWith(defaultNames.value) {
      organizationNotice = null
      val moved = toDraft().withOrganization(organizationId)
      val accessRestricted = moved.sharing.policy != sharing.policy
      setDraft(moved)
      if (accessRestricted) {
        organizationNotice = SurveyDraftNotice.AccessRestrictedWithoutOrganization
      }
    }

  override fun dismissOrganizationNotice() {
    draftEditing.setNotice(null)
  }

  override fun searchPlaces(
    surveyId: String,
    query: String,
    regionSubtitle: String,
    center: LatLng,
    onResults: (List<SurveyPlaceItem>) -> Unit,
  ) {
    placeRepository.searchRemotePlaces(
      surveyId = surveyId,
      query = query,
      defaultRegionSubtitle = regionSubtitle,
      centerLongitude = center.longitude,
      centerLatitude = center.latitude,
      onResults = onResults,
    )
  }

  override fun togglePurpose(packId: String) = updateDetails { it.withPurposeToggled(packId) }

  override fun updateOtherPurpose(text: String) = updateDetails { it.copy(otherPurpose = text) }

  override fun toggleProgram(programId: String) = updateDetails { it.withProgramToggled(programId) }

  /** Cancels this ViewModel's coroutine scope when used outside a ViewModelStore. */
  fun close() = coroutineScope.cancel()
}
