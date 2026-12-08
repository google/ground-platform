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
package org.openforis.collectone.app.ui.datacollection

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okio.IOException
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.RecordInstance
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.QuotaCheckResult
import org.openforis.collectone.app.domain.model.SubmissionNotice
import org.openforis.collectone.app.domain.model.deviceFormEnvironment
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.LocationRepository
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.SelectionRepository
import org.openforis.collectone.app.domain.repository.SelectionState
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.LaunchFormUseCase
import org.openforis.collectone.app.domain.usecase.submission.CompleteFormSubmissionUseCase
import org.openforis.collectone.app.domain.usecase.submission.FormSubmission
import org.openforis.collectone.app.ui.navigation.MainSurveyViewMode
import org.openforis.collectone.app.ui.text.toUiText
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.saveInto
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.core.forms.model.EntityState
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.map.LatLng as MapLatLng
import org.openforis.collectone.map.LngLatBounds

/**
 * ViewModel of data collection: the selected map feature and submission, and the form being filled
 * in, from the available-forms sheet and the collector's consent through its `entityref` step and
 * its work with the web map to the recorded submission ([DataCollectionUiState]).
 *
 * It observes the surveys, the active survey's content, the measurement units, the signed-in
 * collector, and the organizations, and holds everything else in one [DataCollectionSession], so an
 * intent that changes the selection and the open form together changes them in one state update.
 * Only the selection outlives the process, through the [SavedStateHandle]. Side effects outside
 * data collection are published as [DataCollectionEvent]s for the app shell.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataCollectionViewModel(
  surveyRepository: SurveyRepository,
  settingsRepository: SettingsRepository,
  authRepository: AuthRepository,
  private val locationRepository: LocationRepository,
  private val completeFormSubmission: CompleteFormSubmissionUseCase,
  private val launchForm: LaunchFormUseCase,
  private val clock: Clock = Clock.System,
  private val selectionRepository: SelectionRepository,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  organizationRepository: OrganizationRepository? = null,
  /** Keeps the selected map feature and submission across Android process death. */
  savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel(viewModelScopeOn(dispatcher)), DataCollectionActions {
  /** What data collection reads from the local data store, as one snapshot. */
  private val data: StateFlow<DataCollectionData> =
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

  private val session = MutableStateFlow(DataCollectionSession())

  private val mutableActiveFormRunner = MutableStateFlow<FormRunnerViewModel?>(null)

  /**
   * Active [FormRunnerViewModel] driving the embedded form runner (mobile) or the compact form
   * panel (web), or `null` when no form is open. Exposed directly on the ViewModel so
   * [DataCollectionUiState] holds only plain immutable data.
   */
  val activeFormRunner: StateFlow<FormRunnerViewModel?> = mutableActiveFormRunner.asStateFlow()

  private var runnerObserverJob: Job? = null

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
      controller = { mutableActiveFormRunner.value },
      onFrame = { bounds, maxZoom -> requestWebMapFraming(bounds, maxZoom) },
    )

  val uiState: StateFlow<DataCollectionUiState> =
    combine(data, session, selectionRepository.selection) { data, session, selection ->
        buildDataCollectionUiState(data, session, selection, webMapDrawing)
      }
      .stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        buildDataCollectionUiState(
          DataCollectionData(),
          DataCollectionSession(),
          SelectionState(),
          webMapDrawing,
        ),
      )

  private val ui: DataCollectionUiState
    get() = uiState.value

  init {
    val restoredEntityId: String? = savedState[SELECTED_ENTITY_KEY]
    val restoredSubmissionId: String? = savedState[SELECTED_SUBMISSION_KEY]
    if (restoredEntityId != null || restoredSubmissionId != null) {
      selectionRepository.update {
        it.copy(
          entityId = restoredEntityId ?: it.entityId,
          submissionId = restoredSubmissionId ?: it.submissionId,
        )
      }
    }
    saveInto(savedState, SELECTED_ENTITY_KEY, selectionRepository.selection) { it.entityId }
    saveInto(savedState, SELECTED_SUBMISSION_KEY, selectionRepository.selection) { it.submissionId }
  }

  private fun emit(event: DataCollectionEvent) {
    mutableEvents.tryEmit(event)
  }

  /**
   * Sets the open form's controller. Opening, replacing, or closing a form ends any map drawing
   * started for the previous one, drops a pending jump to one of its questions, and deletes the
   * media it captured but didn't submit.
   */
  private fun setController(controller: FormRunnerViewModel?) {
    val previous = mutableActiveFormRunner.value
    if (controller !== previous) {
      runnerObserverJob?.cancel()
      runnerObserverJob = null
      previous?.discardAttachments()
      webMapDrawing.stopDrawing()
      mutableActiveFormRunner.value = controller
      val initialSnapshot = controller?.let(::snapshotOf)
      session.update { it.copy(runnerSnapshot = initialSnapshot, webFormFocusRequest = null) }
      if (controller != null) {
        runnerObserverJob = viewModelScope.launch {
          controller.uiState.drop(1).collect {
            session.update { current -> current.copy(runnerSnapshot = snapshotOf(controller)) }
          }
        }
      }
    }
  }

  private fun snapshotOf(runner: FormRunnerViewModel): OpenFormRunnerSnapshot {
    val runnerState = runner.uiState.value
    return OpenFormRunnerSnapshot(
      formTitle = runnerState.formState.formDef.title.orEmpty(),
      isCurrentStepEntityRef = isEntityRefStep(runnerState.currentStep),
      isCurrentStepGeometry = isGeometryStep(runnerState.currentStep),
      formGeometryOverlays = formGeometryOverlays(runner),
    )
  }

  /**
   * Returns session state and shared selection to their defaults (used by the workbench's Reset).
   */
  fun reset() {
    setController(null)
    selectionRepository.clear()
    session.update {
      DataCollectionSession(
        customFormDef = it.customFormDef,
        webMapFramingToken = it.webMapFramingToken,
        webFormFocusToken = it.webFormFocusToken,
      )
    }
  }

  /**
   * A different survey became active: drops the selected record, the open form, and the forms
   * sheet, which were scoped to the previous survey.
   */
  fun onSurveyActivated() {
    setController(null)
    selectionRepository.update { it.copy(entityId = null, submissionId = null) }
    session.update {
      it.copy(
        activeEntityId = null,
        activeFormId = null,
        isAvailableFormsSheetOpen = false,
        pendingConsentLaunch = null,
      )
    }
    emit(DataCollectionEvent.EntityBottomSheetExpanded(false))
  }

  /**
   * Follows a map feature selected (or cleared) on the map, in a list, or by a cluster / place /
   * layer change: it becomes the selected record and any open submission closes.
   */
  fun onEntitySelected(entityId: String?) {
    selectionRepository.update { it.copy(entityId = entityId, submissionId = null) }
  }

  /** Follows straight-line navigation starting toward [submissionId]. */
  fun onNavigationStarted(submissionId: String?) {
    selectionRepository.update { it.copy(submissionId = submissionId) }
  }

  // --- Selected record ---

  override fun selectSubmissionDetail(submissionId: String?) {
    if (submissionId == null) {
      selectionRepository.update { it.copy(submissionId = null) }
      return
    }
    val parentEntity =
      ui.survey.entities.firstOrNull { e -> e.submissions.any { it.id == submissionId } }
    // Opening a submission of another map feature (e.g. from `Uploads`) frames that feature.
    val framesOtherEntity = parentEntity != null && parentEntity.id != ui.selection.selectedEntityId
    selectionRepository.update { current ->
      current.copy(
        submissionId = submissionId,
        entityId = parentEntity?.id,
        entitySelectionEpoch =
          if (framesOtherEntity) current.entitySelectionEpoch + 1 else current.entitySelectionEpoch,
        selectedPlace = null,
      )
    }
    emit(DataCollectionEvent.EntityBottomSheetExpanded(true))
    emit(
      DataCollectionEvent.SubmissionOpened(
        tableDatasetId = if (framesOtherEntity) parentEntity.datasetId else null
      )
    )
  }

  override fun selectSubmissionGeometry(geometryId: String) {
    val geom = ui.survey.submissionGeometries.firstOrNull { it.id == geometryId } ?: return
    val entityId = geom.entityId.takeIf { it.isNotBlank() }
    selectionRepository.update { current ->
      current.copy(
        entityId = entityId,
        submissionId = geom.submissionId,
        entitySelectionEpoch =
          if (entityId != null) current.entitySelectionEpoch + 1 else current.entitySelectionEpoch,
        selectedPlace = null,
      )
    }
    emit(DataCollectionEvent.PlaceSelectionCleared)
    emit(DataCollectionEvent.EntityBottomSheetExpanded(true))
    emit(DataCollectionEvent.LayersSheetClosed)
  }

  override fun returnToBottomSheetList() {
    selectionRepository.update { it.copy(entityId = null, submissionId = null) }
    emit(DataCollectionEvent.DetailsReturnedToProperties)
    emit(DataCollectionEvent.ListShown)
    emit(DataCollectionEvent.LayersSheetClosed)
  }

  override fun showEntityProperties() {
    selectionRepository.update { it.copy(submissionId = null) }
    emit(DataCollectionEvent.DetailsReturnedToProperties)
  }

  override fun clearSelection() {
    selectionRepository.update { it.copy(entityId = null, submissionId = null) }
  }

  // --- Opening forms ---

  override fun openAvailableFormsSheet() {
    if (!ui.survey.canCollectData) return
    val singleForm = ui.mobileForms.singleOrNull()
    if (
      singleForm != null &&
        (!singleForm.requiresEntity || ui.eligibleEntitiesForForm(singleForm).isNotEmpty())
    ) {
      launchFormFromFab(singleForm.id)
      return
    }
    session.update { it.copy(isAvailableFormsSheetOpen = true) }
    emit(DataCollectionEvent.LayersSheetClosed)
    emit(DataCollectionEvent.FormsSheetOpened)
  }

  override fun closeAvailableFormsSheet() {
    session.update { it.copy(isAvailableFormsSheetOpen = false) }
  }

  override fun toggleAvailableFormsSheet() {
    if (ui.openForm.isAvailableFormsSheetOpen) closeAvailableFormsSheet()
    else openAvailableFormsSheet()
  }

  private fun requiresConsentBeforeLaunch(): Boolean {
    val survey = data.value.activeSurvey ?: return false
    return survey.requiresCollectorConsent && survey.id !in session.value.consentedSurveyIds
  }

  override fun acceptCollectorConsent() {
    val pending = session.value.pendingConsentLaunch ?: return
    val surveyId = data.value.activeSurvey?.id ?: data.value.activeSurveyId
    session.update {
      it.copy(
        consentedSurveyIds =
          if (surveyId.isNotBlank()) it.consentedSurveyIds + surveyId else it.consentedSurveyIds,
        pendingConsentLaunch = null,
      )
    }
    when (pending) {
      is PendingFormLaunch.FromFab -> launchFormFromFab(pending.formId, pending.pickerMode)
      is PendingFormLaunch.ForEntity -> launchFormForEntity(pending.entityId, pending.formId)
    }
  }

  override fun dismissCollectorConsent() {
    session.update { it.copy(pendingConsentLaunch = null) }
  }

  override fun launchFormFromFab(formId: String, pickerMode: MainSurveyViewMode) {
    val current = ui
    if (!current.survey.canCollectData) return
    val form = current.survey.forms.firstOrNull { it.id == formId } ?: return
    if (requiresConsentBeforeLaunch()) {
      session.update {
        it.copy(
          isAvailableFormsSheetOpen = false,
          pendingConsentLaunch = PendingFormLaunch.FromFab(formId, pickerMode),
        )
      }
      return
    }
    val controller =
      formWizardFor(
        launchForm.withoutEntity(
          customFormDef = current.openForm.customFormDef,
          form = form,
          entities = current.survey.entities,
          canCollectData = current.survey.canCollectData,
          surveyConfig = data.value.content.config,
        ),
        deviceFormEnvironment(clock),
      )
    setController(controller)
    session.update {
      it.copy(
        isAvailableFormsSheetOpen = false,
        wasFormLaunchedWithoutEntity = true,
        entityRefSelectorViewMode = pickerMode,
        entityRefSearchQuery = "",
        activeEntityId = null,
        activeFormId = form.id,
      )
    }
    emit(DataCollectionEvent.LayersSheetClosed)
    emit(DataCollectionEvent.FormOpened)
  }

  override fun launchFormForEntity(entityId: String, formId: String) {
    val current = ui
    val (entity, form) = resolveLaunchableEntityForm(current, entityId, formId) ?: return
    if (requiresConsentBeforeLaunch()) {
      session.update {
        it.copy(
          isAvailableFormsSheetOpen = false,
          pendingConsentLaunch = PendingFormLaunch.ForEntity(entityId, formId),
        )
      }
      return
    }
    val controller =
      formWizardFor(
        launchForm(
          customFormDef = current.openForm.customFormDef,
          form = form,
          entity = entity,
          surveyConfig = data.value.content.config,
        ),
        deviceFormEnvironment(clock),
      )
    setController(controller)
    selectionRepository.selectEntity(entity.id, bumpEpoch = true, clearPlace = false)
    session.update {
      it.copy(
        isAvailableFormsSheetOpen = false,
        wasFormLaunchedWithoutEntity = false,
        activeEntityId = entity.id,
        activeFormId = form.id,
      )
    }
    emit(DataCollectionEvent.LayersSheetClosed)
    emit(DataCollectionEvent.FormOpened)
  }

  private fun resolveLaunchableEntityForm(
    current: DataCollectionUiState,
    entityId: String,
    formId: String,
  ): Pair<GeospatialEntityItem, FormPreviewItem>? {
    if (!current.survey.canCollectData) return null
    val entity = current.survey.entities.firstOrNull { it.id == entityId }
    val form = current.survey.forms.firstOrNull { it.id == formId }
    return if (entity != null && form != null && current.isFormButtonEnabled(entity, form)) {
      entity to form
    } else {
      null
    }
  }

  override fun launchActiveOrDefaultFormForTesting(defaultEntityId: String?) {
    when (val launch = chooseTestingFormLaunch(ui, defaultEntityId)) {
      is TestingFormLaunch.ForEntity -> launchFormForEntity(launch.entityId, launch.formId)
      is TestingFormLaunch.FromFab -> launchFormFromFab(launch.formId)
      null -> Unit
    }
  }

  override fun setConfirmingDiscard(confirming: Boolean) {
    session.update { it.copy(isConfirmingDiscard = confirming) }
  }

  override fun closeActiveFormRunner() {
    val wasOpen = ui.isDataCollectionFormOpen
    setController(null)
    session.update {
      it.copy(
        activeEntityId = null,
        activeFormId = null,
        wasFormLaunchedWithoutEntity = false,
        isSubmissionConfirmationShown = false,
        isConfirmingDiscard = false,
        entityRefSearchQuery = "",
      )
    }
    if (wasOpen) emit(DataCollectionEvent.FormClosed)
  }

  override fun completeActiveFormSubmission(
    recordInstance: RecordInstance?,
    entityStates: List<EntityState>?,
    showConfirmation: Boolean,
  ) {
    val current = ui
    // The submission is recorded once: its confirmation is already showing.
    if (!current.survey.canCollectData || current.openForm.isSubmissionConfirmationShown) return
    // A shape still being drawn on the web map isn't an answer yet: the form runner holds back
    // Submit until it is finished or cancelled, and nothing else may record the submission either.
    if (webMapDrawing.isDrawingUnfinished) return
    val controller = mutableActiveFormRunner.value
    val location = locationRepository.getLocationSnapshot()
    val profile = data.value.profile
    val unitSystem = data.value.unitSystem
    val check =
      checkSubmissionQuota(
        data = data.value,
        activeEntityId = current.openForm.activeDataCollectionEntityId,
        wasFormLaunchedWithoutEntity = current.openForm.wasFormLaunchedWithoutEntity,
      )
    if (check is QuotaCheckResult.Exceeded) {
      viewModelScope.launch { emit(DataCollectionEvent.Notice(check.message.toUiText())) }
      return
    }

    viewModelScope.launch {
      val result =
        try {
          completeFormSubmission.submit(
            FormSubmission(
              recordInstance = recordInstance,
              entityStates = entityStates,
              formRunner = controller?.let(::WizardFormRunner),
              customFormDef = current.openForm.customFormDef,
              activeFormId = current.openForm.activeDataCollectionFormId,
              activeEntityId = current.openForm.activeDataCollectionEntityId,
              selectedEntityId = current.selection.selectedEntityId,
              wasFormLaunchedWithoutEntity = current.openForm.wasFormLaunchedWithoutEntity,
              attachments = controller?.referencedAttachments.orEmpty(),
            ),
            collector = profile,
            location = location,
            unitSystem = unitSystem,
          )
        } catch (_: IOException) {
          // The media couldn't be saved, so the submission wasn't recorded; the form stays open.
          emit(DataCollectionEvent.Notice(SubmissionNotice.MEDIA_NOT_SAVED.message().toUiText()))
          null
        } ?: return@launch
      selectionRepository.update { currentSelection ->
        currentSelection.copy(
          entityId = result.selectedEntityId,
          entitySelectionEpoch =
            if (result.selectedEntityId != null) {
              currentSelection.entitySelectionEpoch + 1
            } else {
              currentSelection.entitySelectionEpoch
            },
          submissionId =
            when {
              // The confirmation leads to the saved map feature, not to the submission's answers.
              showConfirmation && result.selectedEntityId != null -> null
              result.updateSelectedSubmissionId -> result.selectedSubmissionId
              else -> currentSelection.submissionId
            },
        )
      }
      session.update { it.copy(isSubmissionConfirmationShown = showConfirmation) }
      if (showConfirmation) return@launch
      emit(DataCollectionEvent.Notice(result.notice.toUiText()))
      closeActiveFormRunner()
    }
  }

  override fun dismissSubmissionConfirmation() {
    val current = ui
    if (!current.openForm.isSubmissionConfirmationShown) return
    closeActiveFormRunner()
    val entityId = current.selection.selectedEntityId ?: return
    selectionRepository.selectEntity(entityId, bumpEpoch = true, clearPlace = false)
    emit(DataCollectionEvent.DetailsReturnedToProperties)
  }

  override fun updateCustomFormDef(
    formDef: FormDef?,
    isPreset: Boolean,
    relaunchOpenForm: Boolean,
  ) {
    session.update { it.copy(customFormDef = formDef) }
    val current = ui
    if (!relaunchOpenForm || !current.isDataCollectionFormOpen) return
    val form = current.activeDataCollectionForm ?: current.survey.forms.firstOrNull() ?: return
    setController(
      formWizardFor(
        launchForm.relaunch(
          customFormDef = formDef,
          isPreset = isPreset,
          form = form,
          entities = current.survey.entities,
          canCollectData = current.survey.canCollectData,
          wasLaunchedWithoutEntity = current.openForm.wasFormLaunchedWithoutEntity,
          pickedEntityId = current.openForm.activeDataCollectionEntityId,
          surveyConfig = data.value.content.config,
        ),
        deviceFormEnvironment(clock),
      )
    )
  }

  // --- `entityref` step ---

  override fun updateEntityRefSelectorViewMode(mode: MainSurveyViewMode) {
    session.update { it.copy(entityRefSelectorViewMode = mode) }
  }

  override fun updateEntityRefSearchQuery(query: String) {
    session.update { it.copy(entityRefSearchQuery = query) }
  }

  override fun selectEntityRefForActiveForm(entityId: String) {
    val current = ui
    val entity = current.survey.entities.firstOrNull { it.id == entityId } ?: return
    val form = current.activeDataCollectionForm
    if (form != null && form.requiresEntity && !current.isFormButtonEnabled(entity, form)) return
    selectionRepository.selectEntity(entity.id, bumpEpoch = true, clearPlace = false)
    session.update {
      it.copy(
        activeEntityId = entity.id,
        entityRefFramingEpoch =
          if (entity.hasGeometry) it.entityRefFramingEpoch + 1 else it.entityRefFramingEpoch,
      )
    }
    if (entity.hasGeometry) emit(DataCollectionEvent.MapRecenteredOnEntity(entity))
    mutableActiveFormRunner.value?.let { ctrl ->
      ctrl.updateString(LaunchFormUseCase.ENTITY_REF_FIELD_PATH, entity.id)
      prepopulateEntityReference(ctrl, entity.id)
    }
  }

  // --- Web dashboard: draw on map, framing, focus ---

  override fun addWebMapDrawingVertex(latLng: MapLatLng) = webMapDrawing.addVertex(latLng)

  override fun focusWebFormQuestion(path: String) {
    session.update {
      val token = it.webFormFocusToken + 1
      it.copy(webFormFocusToken = token, webFormFocusRequest = FormFocusRequest(path, token))
    }
  }

  override fun consumeWebFormFocusRequest() {
    session.update { it.copy(webFormFocusRequest = null) }
  }

  override fun requestWebMapFraming(bounds: LngLatBounds, maxZoom: Double) {
    session.update {
      val token = it.webMapFramingToken + 1
      it.copy(
        webMapFramingToken = token,
        webMapFramingRequest = MapFramingRequest(bounds, maxZoom, token),
      )
    }
  }
}

/** [SavedStateHandle] key of the selected map feature. */
internal const val SELECTED_ENTITY_KEY = "selectedEntityId"

/** [SavedStateHandle] key of the selected submission. */
internal const val SELECTED_SUBMISSION_KEY = "selectedSubmissionId"
