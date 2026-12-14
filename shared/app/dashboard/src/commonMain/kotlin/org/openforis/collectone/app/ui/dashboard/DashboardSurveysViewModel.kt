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
package org.openforis.collectone.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn

/** Opening and creating surveys from the web console. */
interface DashboardSurveyActions {
  /**
   * Opens a survey in the web app (dashboard and Survey editor). Unlike the mobile flow, this
   * doesn't download the survey for offline use or move the mobile preview to the Main Survey UI.
   */
  fun openSurveyOnWeb(surveyId: String)

  /**
   * Creates a new, empty survey owned by the signed-in user, optionally in [organizationId], makes
   * it active, and returns its ID. The caller normally opens the Survey editor next.
   */
  fun createSurvey(title: String, organizationId: String? = null): String
}

/**
 * Snapshot of the surveys, organizations, and signed-in user used by the Surveys landing page and
 * the Create survey dialog.
 */
data class DashboardSurveysUiState(
  val surveys: List<SurveyPreviewItem> = emptyList(),
  val activeSurveyId: String = "",
  val organizations: List<Organization> = emptyList(),
  val signedInUserEmail: String = "",
) {
  /** Whether the active survey exists in the store, so survey pages can open it. */
  val hasOpenableActiveSurvey: Boolean
    get() = surveys.any { it.id == activeSurveyId }

  /** Organizations the signed-in user is an active member of. */
  val signedInUserOrganizations: List<Organization>
    get() = organizations.filter { it.isMember(signedInUserEmail) }

  fun organization(organizationId: String?): Organization? = organizationId?.let { id ->
    organizations.firstOrNull { it.id == id }
  }
}

/**
 * ViewModel of the web Surveys directory: the surveys that can be opened or created, organizations
 * the user belongs to, and their Purpose Pack libraries. Navigation and notices are published as
 * [DashboardEvent]s for the app shell.
 *
 * [createSurvey] answers from the latest snapshot synchronously and writes in the background, so
 * the caller can navigate to the new survey before the store has caught up.
 */
class DashboardSurveysViewModel(
  private val surveyRepository: SurveyRepository,
  organizationRepository: OrganizationRepository,
  authRepository: AuthRepository,
  private val createSurveyUseCase: CreateSurveyUseCase,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), DashboardSurveyActions {
  private data class Snapshot(
    val surveys: List<SurveyPreviewItem> = emptyList(),
    val activeSurveyId: String = "",
    val organizations: List<Organization> = emptyList(),
    val profile: AuthProfile = AuthProfile("", "", ""),
  )

  private val snapshot: StateFlow<Snapshot> =
    combine(
        surveyRepository.observeSurveys(),
        surveyRepository.observeActiveSurveyId(),
        organizationRepository.observeOrganizations(),
        authRepository.observeSession(),
      ) { surveys, activeId, organizations, auth ->
        Snapshot(
          surveys = surveys,
          activeSurveyId = activeId,
          organizations = organizations,
          profile = auth.profile,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, Snapshot())

  private val mutableEvents =
    MutableSharedFlow<DashboardEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of survey directory actions that the app shell applies outside this slice. */
  val events: Flow<DashboardEvent> = mutableEvents.asSharedFlow()

  val uiState: StateFlow<DashboardSurveysUiState> =
    combine(snapshot, flowOf(Unit)) { data, _ -> buildUiState(data) }
      .stateIn(viewModelScope, SharingStarted.Eagerly, DashboardSurveysUiState())

  private fun buildUiState(data: Snapshot): DashboardSurveysUiState =
    DashboardSurveysUiState(
      surveys = data.surveys,
      activeSurveyId = data.activeSurveyId,
      organizations = data.organizations,
      signedInUserEmail = data.profile.email,
    )

  /** Ignores surveys that aren't in the store (a stale link or a survey removed meanwhile). */
  override fun openSurveyOnWeb(surveyId: String) {
    if (snapshot.value.surveys.none { it.id == surveyId }) return
    viewModelScope.launch { surveyRepository.setActiveSurveyId(surveyId) }
    mutableEvents.tryEmit(DashboardEvent.SurveyActivated(surveyId))
  }

  override fun createSurvey(title: String, organizationId: String?): String {
    val current = snapshot.value
    // The survey (and its ID) is built now so the caller can open it; storing it runs after.
    val survey =
      createSurveyUseCase.newSurvey(
        title = title,
        existingSurveys = current.surveys,
        organization =
          organizationId?.let { id -> current.organizations.firstOrNull { it.id == id } },
        ownerEmail = current.profile.email,
      )
    viewModelScope.launch { createSurveyUseCase(survey, ownerName = current.profile.displayName) }
    mutableEvents.tryEmit(DashboardEvent.SurveyActivated(survey.id))
    mutableEvents.tryEmit(DashboardEvent.Notice("Created survey \"${survey.title}\"."))
    return survey.id
  }
}
