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
package org.openforis.collectone.v2.app.ui.dashboard

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.matchesUploadsFilters
import org.openforis.collectone.v2.app.domain.model.newestFirst
import org.openforis.collectone.v2.app.domain.model.outboxNewestFirst
import org.openforis.collectone.v2.app.domain.model.uploadedNewestFirst
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.EntityTableRepository
import org.openforis.collectone.v2.app.domain.repository.ImpactEventRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.MutationRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.domain.usecase.SurveyExportsUseCase

/**
 * The state of the dashboard, for its ViewModel's parts: what it reads from the local data store,
 * its own session (which panels are open, what is selected), the screen state derived from both,
 * and the events it publishes. The session is immutable; parts read it and replace it through
 * [update].
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DashboardStore(
  val scope: CoroutineScope,
  private val surveyRepository: SurveyRepository,
  private val organizationRepository: OrganizationRepository,
  private val authRepository: AuthRepository,
  private val mutationRepository: MutationRepository,
  /** Organization libraries, whose Purpose Packs the Create survey dialog offers. */
  private val libraryRepository: LibraryRepository? = null,
  private val resolveLibraryUseCase: ResolveLibraryUseCase,
  /** Activity records (e.g. receipts) waiting to upload, shown on the `Uploads` screen. */
  private val impactEventRepository: ImpactEventRepository? = null,
  /** The active survey's editor draft: dataset schemas and concept links for export profiles. */
  private val surveyEditorRepository: SurveyEditorRepository? = null,
  private val exportSurveyData: ExportSurveyDataUseCase,
  /** Lazy-loads remote entity table tiles, details, and full export rows on the web console. */
  entityTableRepository: EntityTableRepository? = null,
) {
  private val viewModelScope
    get() = scope

  val exports = SurveyExportsUseCase(exportSurveyData, resolveLibraryUseCase, entityTableRepository)

  val data: StateFlow<DashboardData> =
    combine(
        combine(
          surveyRepository.observeSurveys(),
          surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
            surveyRepository.observeSurveyContent(id).map { id to it }
          },
          organizationRepository.observeOrganizations(),
          authRepository.observeSession(),
          mutationRepository.observeMutations(),
        ) { surveys, (activeId, content), organizations, auth, mutations ->
          DashboardData(
            surveys = surveys,
            activeSurveyId = activeId,
            content = content,
            organizations = organizations,
            profile = auth.profile,
            mutations = mutations,
          )
        },
        libraryRepository?.observeLibraries() ?: flowOf(emptyMap()),
        impactEventRepository?.observeEvents()?.map { events -> events.count { !it.isUploaded } }
          ?: flowOf(0),
        surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
          surveyEditorRepository?.observeDraft(id)?.map<SurveyEditorDraft, SurveyEditorDraft?> {
            it
          } ?: flowOf(null)
        },
      ) { data, libraries, pendingActivityRecords, draft ->
        data.copy(
          libraries = libraries,
          pendingActivityRecordCount = pendingActivityRecords,
          draft = draft,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, DashboardData())

  private val mutableSession = MutableStateFlow(DashboardSession())

  /** The session state, which only [update] replaces. */
  val session: StateFlow<DashboardSession> = mutableSession.asStateFlow()

  /** Replaces the session state with [transform] of it. */
  fun update(transform: (DashboardSession) -> DashboardSession) = mutableSession.update(transform)

  private val mutableEvents =
    MutableSharedFlow<DashboardEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of dashboard actions that the app shell applies outside this slice. */
  val events: Flow<DashboardEvent> = mutableEvents.asSharedFlow()

  /** Publishes [event]. */
  fun emit(event: DashboardEvent) {
    mutableEvents.tryEmit(event)
  }

  val uiState: StateFlow<DashboardUiState> =
    combine(data, session, ::buildUiState)
      .stateIn(viewModelScope, SharingStarted.Eagerly, DashboardUiState())

  private fun buildUiState(data: DashboardData, session: DashboardSession): DashboardUiState {
    val mutations =
      if (data.activeSurveyId.isBlank()) {
        emptyList()
      } else {
        data.mutations.filter { it.surveyId == data.activeSurveyId }
      }
    val memberOrganizationIds =
      data.organizations.filter { it.isMember(data.profile.email) }.map { it.id }
    return DashboardUiState(
      survey =
        DashboardDataState(
          exportOptions = exports.options(data.exportSource),
          hasGoogleEarthForms = exports.hasGoogleEarthForms(data.exportSource),
          surveys = data.surveys,
          activeSurveyId = data.activeSurveyId,
          organizations = data.organizations,
          signedInUserEmail =
            data.profile
              .email, // A personal survey (key "") and one in each organization the user may create
          // surveys in.
          surveyLibraries =
            (listOf<String?>(null) + memberOrganizationIds).associate { id ->
              id.orEmpty() to resolveLibraryUseCase.forOrganization(data.libraries, id)
            },
          entities = data.content.entities,
          mapLayers = data.content.mapLayers,
          mutations = mutations,
        ),
      layout =
        DashboardLayoutState(
          isSidePanelExpanded = session.isSidePanelExpanded,
          sidePanelWidthDp = session.sidePanelWidthDp,
          isDetailsPanelExpanded = session.isDetailsPanelExpanded,
          isDashboardTableExpanded = session.isDashboardTableExpanded,
          dashboardTableDatasetId = session.dashboardTableDatasetId,
          isTimeSeriesOpen = session.isTimeSeriesOpen,
          isTimeSeriesExpanded = session.isTimeSeriesExpanded,
          selectedLayerDatasetId = session.selectedLayerDatasetId,
          entityDetailsPane = session.entityDetailsPane,
          collapsedListDatasetIds = session.collapsedListDatasetIds,
        ),
      uploads =
        DashboardUploadsState(
          selectedUploadStatusFilter = session.selectedUploadStatusFilter,
          uploadsEntityFilterId = session.uploadsEntityFilterId,
          allMutationsSorted = mutations.newestFirst(),
          filteredUploadMutations =
            mutations.newestFirst().filter {
              it.matchesUploadsFilters(
                session.selectedUploadStatusFilter,
                session.uploadsEntityFilterId,
              )
            },
          outboxMutations = mutations.outboxNewestFirst(),
          uploadedMutations = mutations.uploadedNewestFirst(),
          pendingUploadEntityIds =
            mutations.filter { it.isOutbox }.mapTo(mutableSetOf()) { it.entityId },
          pendingActivityRecordCount = data.pendingActivityRecordCount,
        ),
    )
  }

  /** Returns session state to its defaults (used by the workbench's Reset). */
  fun reset() {
    mutableSession.value = DashboardSession()
  }
}
