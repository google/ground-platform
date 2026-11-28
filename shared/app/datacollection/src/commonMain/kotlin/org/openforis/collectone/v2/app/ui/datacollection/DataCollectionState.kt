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
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.client.pdf.GeneratedPdf
import org.openforis.collectone.v2.app.client.pdf.PdfExportClient
import org.openforis.collectone.v2.app.client.pdf.PlatformPdfExportClient
import org.openforis.collectone.v2.app.client.pdf.RecordPdfReports
import org.openforis.collectone.v2.app.domain.model.relatedEntityForPropertyValue
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.v2.app.domain.repository.LocationRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.CompleteFormSubmissionUseCase
import org.openforis.collectone.v2.app.domain.usecase.LaunchFormUseCase
import org.openforis.collectone.v2.app.domain.usecase.RecordImpactEventUseCase
import org.openforis.collectone.v2.core.forms.ui.FormWizardController
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * What data collection's parts share: what it reads from the local data store, its own session (the
 * selection and the form being filled in), the screen state derived from both, the events it
 * publishes, the PDF exports, and the repositories and use cases it works through.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DataCollectionState(
  val scope: CoroutineScope,
  val surveyRepository: SurveyRepository,
  val settingsRepository: SettingsRepository,
  val authRepository: AuthRepository,
  val locationRepository: LocationRepository,
  val completeFormSubmission: CompleteFormSubmissionUseCase,
  val launchForm: LaunchFormUseCase,
  val pdfExportClient: PdfExportClient = PlatformPdfExportClient(),
  val clock: Clock = Clock.System,
  val connectivityRepository: ConnectivityRepository,
  /** Records receipt activity (PDF reports generated and shared); `null` records nothing. */
  val recordImpactEvent: RecordImpactEventUseCase? = null,
  val organizationRepository: OrganizationRepository? = null,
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

  val session =
    MutableStateFlow(
      DataCollectionSession(
        selectedEntityId = savedState[SELECTED_ENTITY_KEY],
        selectedSubmissionId = savedState[SELECTED_SUBMISSION_KEY],
      )
    )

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

  private val pdfReportPort =
    object : PdfReportPort {
      override suspend fun generateEntityReport(
        entityId: String,
        ignoreOffline: Boolean,
      ): ExportedPdf? = generateEntityPdf(entityId, ignoreOffline)?.toExportedPdf()

      override suspend fun generateSubmissionReport(submissionId: String): ExportedPdf? =
        generateSubmissionPdf(submissionId)?.toExportedPdf()

      override fun save(fileName: String, bytes: ByteArray) = pdfExportClient.save(fileName, bytes)

      override fun preview(fileName: String, bytes: ByteArray) =
        pdfExportClient.preview(fileName, bytes)

      override fun share(
        fileName: String,
        title: String,
        bytes: ByteArray,
        onOutcome: (PdfShareOutcome) -> Unit,
      ) = pdfExportClient.share(fileName, title, bytes) { onOutcome(it.toShareOutcome()) }
    }

  val pdfExports =
    DataCollectionPdfExports(
      scope = viewModelScope,
      port = pdfReportPort,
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

  /** Increasing tokens that make repeated framing / focus requests for the same target distinct. */
  private var framingToken = 0L

  var focusToken = 0L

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
      canSharePdfFiles = pdfExportClient.canShareFiles,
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
      session.update { it.copy(controller = controller, webFormFocusRequest = null) }
    }
  }

  /** Frames the map on [bounds], zooming in to at most [maxZoom]. */
  fun frameWebMap(bounds: LngLatBounds, maxZoom: Double) {
    framingToken += 1
    session.update {
      it.copy(webMapFramingRequest = MapFramingRequest(bounds, maxZoom, framingToken))
    }
  }

  /**
   * Generates a PDF report for the map feature [entityId] in the language selected when called, or
   * returns `null` for unknown IDs. Offline, unless [ignoreOffline], only the signed-in collector's
   * own submissions are included; see [effectiveEntityForPdf].
   */
  internal suspend fun generateEntityPdf(
    entityId: String,
    ignoreOffline: Boolean = false,
  ): GeneratedPdf? {
    val current = data.value
    val entities = current.content.entities
    val effectiveEntity =
      effectiveEntityForPdf(
        entities = entities,
        entityId = entityId,
        collectorEmail = current.profile.email,
        includeOthersSubmissions = ignoreOffline || connectivityRepository.isOnline(),
      ) ?: return null
    return RecordPdfReports.entityReport(
      entity = effectiveEntity,
      surveyTitle = current.activeSurvey?.title.orEmpty(),
      geometry = effectiveEntity.geometry,
      unitSystem = current.unitSystem,
      generatedAt = clock.now(),
      relatedLabelFor = { value ->
        entities.relatedEntityForPropertyValue(effectiveEntity, value)?.label
      },
    )
  }

  /** Generates the submission [submissionId]'s PDF report, or `null` for unknown IDs. */
  internal suspend fun generateSubmissionPdf(submissionId: String): GeneratedPdf? {
    val current = data.value
    val submission = ui.allSubmissions.firstOrNull { it.id == submissionId } ?: return null
    return RecordPdfReports.submissionReport(
      submission = submission,
      surveyTitle = current.activeSurvey?.title.orEmpty(),
      entity = current.content.entities.firstOrNull { it.id == submission.entityId },
      generatedAt = clock.now(),
    )
  }
}
