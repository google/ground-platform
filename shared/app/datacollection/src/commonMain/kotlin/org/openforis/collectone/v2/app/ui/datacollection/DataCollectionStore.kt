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
package org.openforis.collectone.v2.app.ui.datacollection

import androidx.lifecycle.SavedStateHandle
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
import org.openforis.collectone.v2.app.domain.exporter.RecordReportExporter
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.GenerateRecordReportUseCase
import org.openforis.collectone.v2.app.domain.usecase.RecordImpactEventUseCase
import org.openforis.collectone.v2.core.forms.ui.FormWizardController
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * The state of data collection, for its ViewModel's parts: what it reads from the local data store,
 * its own session (the selection and the form being filled in), the screen state derived from both,
 * the events it publishes, and the PDF exports. The session is immutable; parts read it and replace
 * it through [update].
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DataCollectionStore(
  val scope: CoroutineScope,
  private val surveyRepository: SurveyRepository,
  private val settingsRepository: SettingsRepository,
  private val authRepository: AuthRepository,
  /** Builds and delivers the reports of records. */
  private val reportExporter: RecordReportExporter,
  private val connectivityRepository: ConnectivityRepository,
  /** Records receipt activity (PDF reports generated and shared); `null` records nothing. */
  private val recordImpactEvent: RecordImpactEventUseCase? = null,
  private val organizationRepository: OrganizationRepository? = null,
  /** Keeps the selected map feature and submission across Android process death. */
  val savedState: SavedStateHandle = SavedStateHandle(),
) {
  private val viewModelScope
    get() = scope

  val data: StateFlow<DataCollectionData> =
    combine(
        surveyRepository.observeSurveys(),
        surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
          surveyRepository.observeSurveyContent(id).map { id to it }
        },
        settingsRepository.observeUserSettings(),
        authRepository.observeSession(),
        organizationRepository?.observeOrganizations() ?: flowOf(emptyList()),
      ) { surveys, (activeId, content), settings, auth, orgs ->
        DataCollectionData(
          surveys = surveys,
          activeSurveyId = activeId,
          content = content,
          unitSystem = settings.measurementUnits,
          profile = auth.profile,
          organizations = orgs,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, DataCollectionData())

  private val mutableSession =
    MutableStateFlow(
      DataCollectionSession(
        selectedEntityId = savedState[SELECTED_ENTITY_KEY],
        selectedSubmissionId = savedState[SELECTED_SUBMISSION_KEY],
      )
    )

  /** The session state, which only [update] replaces. */
  val session: StateFlow<DataCollectionSession> = mutableSession.asStateFlow()

  /** Replaces the session state with [transform] of it. */
  fun update(transform: (DataCollectionSession) -> DataCollectionSession) =
    mutableSession.update(transform)

  private val mutableEvents =
    MutableSharedFlow<DataCollectionEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of data collection actions that the app shell applies outside this slice. */
  val events: Flow<DataCollectionEvent> = mutableEvents.asSharedFlow()

  /**
   * The web dashboard's draw-on-map host for the open form's geometry questions. Mobile never
   * starts drawing (its widgets capture the device GPS), so [WebMapDrawingHost.isDrawing] stays
   * `false` there.
   */
  val webMapDrawing =
    WebMapDrawingHost(
      controller = { session.value.controller },
      onFrame = { bounds, maxZoom -> frameWebMap(bounds, maxZoom) },
    )

  val pdfExports =
    DataCollectionPdfExports(
      scope = viewModelScope,
      exporter = reportExporter,
      generateRecordReport = GenerateRecordReportUseCase(reportExporter, connectivityRepository),
      recordImpactEvent = recordImpactEvent,
      data = { data.value },
      ui = { uiState.value },
    )

  val uiState: StateFlow<DataCollectionUiState> =
    combine(data, session, pdfExports.state, ::buildUiState)
      .stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        buildUiState(DataCollectionData(), DataCollectionSession(), PdfExportState()),
      )

  private fun buildUiState(
    data: DataCollectionData,
    session: DataCollectionSession,
    pdf: PdfExportState,
  ): DataCollectionUiState =
    buildDataCollectionUiState(
      data = data,
      session = session,
      pdf = pdf,
      webMapDrawing = webMapDrawing,
      canSharePdfFiles = reportExporter.canShareFiles,
    )

  val ui: DataCollectionUiState
    get() = uiState.value

  fun emit(event: DataCollectionEvent) {
    mutableEvents.tryEmit(event)
  }

  /**
   * Sets the open form's controller. Opening, replacing, or closing a form ends any map drawing
   * started for the previous one, and drops a pending jump to one of its questions.
   */
  fun setController(controller: FormWizardController?) {
    if (controller !== session.value.controller) {
      webMapDrawing.stopDrawing()
      mutableSession.update { it.copy(controller = controller, webFormFocusRequest = null) }
    }
  }

  /** Frames the map on [bounds], zooming in to at most [maxZoom]. */
  fun frameWebMap(bounds: LngLatBounds, maxZoom: Double) {
    mutableSession.update {
      val token = it.webMapFramingToken + 1
      it.copy(
        webMapFramingToken = token,
        webMapFramingRequest = MapFramingRequest(bounds, maxZoom, token),
      )
    }
  }
}
