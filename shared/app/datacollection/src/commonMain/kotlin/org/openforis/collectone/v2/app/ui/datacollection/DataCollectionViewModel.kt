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
import androidx.lifecycle.ViewModel
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.client.pdf.GeneratedPdf
import org.openforis.collectone.v2.app.client.pdf.PdfExportClient
import org.openforis.collectone.v2.app.client.pdf.PdfExportResult
import org.openforis.collectone.v2.app.client.pdf.PlatformPdfExportClient
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.v2.app.domain.repository.LocationRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.CompleteFormSubmissionUseCase
import org.openforis.collectone.v2.app.domain.usecase.LaunchFormUseCase
import org.openforis.collectone.v2.app.domain.usecase.RecordImpactEventUseCase
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.saveInto
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn

/**
 * ViewModel of data collection: the selected map feature and submission, opening and completing
 * forms, and sharing records as QR codes and PDF reports.
 *
 * This class only assembles data collection and exposes it. The screen state is
 * [DataCollectionState]'s; each group of user intents in [DataCollectionActions] is implemented by
 * its own handler: [DataCollectionRecordHandler], [DataCollectionFormHandler],
 * [DataCollectionEntityRefHandler], [DataCollectionFormMapHandler] ([FormMapInteraction]), and
 * [DataCollectionShareHandler] ([RecordShareActions]). Side effects outside this slice are
 * published as [DataCollectionEvent]s for the app shell.
 */
class DataCollectionViewModel private constructor(private val parts: DataCollectionParts) :
  ViewModel(parts.core.scope),
  DataCollectionActions,
  DataCollectionRecordActions by parts.record,
  DataCollectionFormActions by parts.forms,
  DataCollectionEntityRefActions by parts.entityRef,
  FormMapInteraction by parts.formMap,
  RecordShareActions by parts.share {

  constructor(
    surveyRepository: SurveyRepository,
    settingsRepository: SettingsRepository,
    authRepository: AuthRepository,
    locationRepository: LocationRepository,
    completeFormSubmission: CompleteFormSubmissionUseCase,
    launchForm: LaunchFormUseCase,
    pdfExportClient: PdfExportClient = PlatformPdfExportClient(),
    clock: Clock = Clock.System,
    connectivityRepository: ConnectivityRepository,
    dispatcher: CoroutineDispatcher = ViewModelDispatcher,
    /** Records receipt activity (PDF reports generated and shared); `null` records nothing. */
    recordImpactEvent: RecordImpactEventUseCase? = null,
    organizationRepository: OrganizationRepository? = null,
    /** Keeps the selected map feature and submission across Android process death. */
    savedState: SavedStateHandle = SavedStateHandle(),
  ) : this(
    DataCollectionParts(
      DataCollectionState(
        scope = viewModelScopeOn(dispatcher),
        surveyRepository = surveyRepository,
        settingsRepository = settingsRepository,
        authRepository = authRepository,
        locationRepository = locationRepository,
        completeFormSubmission = completeFormSubmission,
        launchForm = launchForm,
        pdfExportClient = pdfExportClient,
        clock = clock,
        connectivityRepository = connectivityRepository,
        recordImpactEvent = recordImpactEvent,
        organizationRepository = organizationRepository,
        savedState = savedState,
      )
    )
  )

  private val core
    get() = parts.core

  private val savedState
    get() = core.savedState

  private val session
    get() = core.session

  init {
    saveInto(savedState, SELECTED_ENTITY_KEY, session) { it.selectedEntityId }
    saveInto(savedState, SELECTED_SUBMISSION_KEY, session) { it.selectedSubmissionId }
  }

  /** Outcomes of data collection actions that the app shell applies outside this slice. */
  val events: Flow<DataCollectionEvent>
    get() = parts.core.events

  /**
   * The web dashboard's draw-on-map host for the open form's geometry questions. Mobile never
   * starts drawing (its widgets capture the device GPS), so [WebMapDrawingHost.isDrawing] stays
   * `false` there.
   */
  val webMapDrawing
    get() = parts.core.webMapDrawing

  val uiState: StateFlow<DataCollectionUiState>
    get() = parts.core.uiState

  /** Returns session state to its defaults (used by the workbench's Reset). */
  fun reset() = parts.forms.reset()

  /**
   * A different survey became active: drops the selected record, the open form, and the forms
   * sheet, which were scoped to the previous survey.
   */
  fun onSurveyActivated() = parts.record.onSurveyActivated()

  /**
   * Follows a map feature selected (or cleared) on the map, in a list, or by a cluster / place /
   * layer change: it becomes the selected record and any open submission closes.
   */
  fun onEntitySelected(entityId: String?) = parts.record.onEntitySelected(entityId)

  /** Follows straight-line navigation starting toward [entityId] and / or [submissionId]. */
  fun onNavigationStarted(entityId: String?, submissionId: String?) =
    parts.record.onNavigationStarted(entityId, submissionId)

  /**
   * Generates a PDF report for the map feature [entityId] in the language selected when called, or
   * returns `null` for unknown IDs. Offline, unless [ignoreOffline], only the signed-in collector's
   * own submissions are included; see [effectiveEntityForPdf].
   */
  suspend fun generateEntityPdf(
    entityId: String,
    ignoreOffline: Boolean = false,
  ): GeneratedPdf? = parts.core.generateEntityPdf(entityId, ignoreOffline)

  /** Generates the submission [submissionId]'s PDF report, or `null` for unknown IDs. */
  suspend fun generateSubmissionPdf(submissionId: String): GeneratedPdf? =
    parts.core.generateSubmissionPdf(submissionId)

  /**
   * Like [downloadEntityPdf], but with [ignoreOffline] (the web console) the report lists every
   * submission and the receipt is recorded as if online.
   */
  fun downloadEntityPdf(entityId: String, ignoreOffline: Boolean) =
    parts.share.downloadEntityPdf(entityId, ignoreOffline)

  /** Like [downloadSubmissionPdf], recording the receipt as if online with [ignoreOffline]. */
  fun downloadSubmissionPdf(submissionId: String, ignoreOffline: Boolean) =
    parts.share.downloadSubmissionPdf(submissionId, ignoreOffline)
}

internal fun GeneratedPdf.toExportedPdf(): ExportedPdf =
  ExportedPdf(
    fileName = fileName,
    bytes = bytes,
    pageCount = pageCount,
    sizeLabel = sizeLabel,
    summaryText = summaryText,
  )

internal fun PdfExportResult.toShareOutcome(): PdfShareOutcome =
  when (this) {
    PdfExportResult.SHARED -> PdfShareOutcome.SHARED
    PdfExportResult.SAVED -> PdfShareOutcome.SAVED
    PdfExportResult.CANCELLED -> PdfShareOutcome.CANCELLED
    PdfExportResult.FAILED -> PdfShareOutcome.FAILED
  }

/** [SavedStateHandle] key of the selected map feature. */
internal const val SELECTED_ENTITY_KEY = "selectedEntityId"

/** [SavedStateHandle] key of the selected submission. */
internal const val SELECTED_SUBMISSION_KEY = "selectedSubmissionId"
