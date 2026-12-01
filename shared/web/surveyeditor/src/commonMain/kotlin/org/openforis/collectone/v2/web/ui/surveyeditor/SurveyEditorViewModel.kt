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
package org.openforis.collectone.v2.web.ui.surveyeditor

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.QuotaCheckResult
import org.openforis.collectone.v2.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.EntityTableRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.PlaceRepository
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEditingSession
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.usecase.DeleteSurveyUseCase
import org.openforis.collectone.v2.web.domain.usecase.DraftSamplePlotGenerator
import org.openforis.collectone.v2.web.domain.usecase.GenerateSamplePlotsUseCase
import org.openforis.collectone.v2.web.domain.usecase.GetRestorableWorkingCopyUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.SaveSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.SurveyDraftSessionUseCase
import org.openforis.collectone.v2.web.domain.usecase.SurveyLifecycleUseCase
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorViewModels
import org.openforis.collectone.v2.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.v2.web.ui.surveyoutcome.SurveyOutcomeActions
import org.openforis.collectone.v2.web.ui.surveyoutcome.SurveyOutcomeCardHolder
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames
import org.openforis.collectone.v2.web.ui.text.loadEditorDefaultNames

/**
 * Shell ViewModel of the Survey editor: navigation, lifecycle (save/publish/discard/close/delete),
 * working-copy prompt, validation summary, outcome card, and per-Form [FormEditorViewModels] over
 * the shared [draftEditing] working copy.
 */
class SurveyEditorViewModel(
  surveyRepository: SurveyRepository,
  private val surveyEditorRepository: SurveyEditorRepository,
  organizationRepository: OrganizationRepository,
  authRepository: AuthRepository,
  placeRepository: PlaceRepository,
  generateSamplePlots: GenerateSamplePlotsUseCase = GenerateSamplePlotsUseCase(),
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  libraryRepository: LibraryRepository? = null,
  manageLibraryUseCase: ManageLibraryUseCase? = libraryRepository?.let(::ManageLibraryUseCase),
  resolveLibraryUseCase: ResolveLibraryUseCase = ResolveLibraryUseCase(),
  private val surveyLifecycle: SurveyLifecycleUseCase? = null,
  entityTableRepository: EntityTableRepository? = null,
  settingsRepository: SettingsRepository? = null,
  loadDefaultNames: suspend (languageCode: String) -> EditorDefaultNames = ::loadEditorDefaultNames,
  private val draftEditing: SurveyDraftEditingRepository,
  private val sampleGenerator: DraftSamplePlotGenerator =
    DraftSamplePlotGenerator(
      draftEditing,
      generateSamplePlots,
      organizationRepository,
      CoroutineScope(SupervisorJob() + dispatcher),
    ),
  private val scope: CoroutineScope = viewModelScopeOn(dispatcher),
  private val outcomeCard: SurveyOutcomeCardHolder =
    SurveyOutcomeCardHolder(surveyLifecycle = surveyLifecycle, scope = scope),
) :
  ViewModel(scope),
  SurveyNavigationActions,
  SurveyLifecycleActions,
  SurveyOutcomeActions by outcomeCard {

  private val saveSurveyDraft = SaveSurveyDraftUseCase(surveyEditorRepository)
  private val draftSession =
    SurveyDraftSessionUseCase(draftEditing, sampleGenerator, saveSurveyDraft)
  private val deleteSurveyUseCase = DeleteSurveyUseCase(surveyRepository, surveyEditorRepository)
  private val getRestorableWorkingCopy = GetRestorableWorkingCopyUseCase(surveyEditorRepository)

  private val defaultNames =
    observeDefaultNames(settingsRepository, loadDefaultNames)
      .stateIn(scope, SharingStarted.Eagerly, EditorDefaultNames.ENGLISH)

  private val sidePanelWidthDp = MutableStateFlow(SurveyEditorUiState.DEFAULT_SIDE_PANEL_WIDTH_DP)

  private val _events =
    MutableSharedFlow<SurveyEditorEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of editor actions that the app shell applies outside this slice. */
  val events: Flow<SurveyEditorEvent> = _events.asSharedFlow()

  private val baseInputs =
    combine(
      draftEditing.activeSurvey,
      draftEditing.session.distinctUntilChanged { old, new -> old.copy(forms = new.forms) == new },
      organizationRepository.observeOrganizations(),
      authRepository.observeSession(),
      placeRepository.observeLocalPlaces(),
    ) { active, editing, orgs, auth, places ->
      BaseShellInputs(active, editing, orgs, auth.profile.email, places)
    }

  private val librariesState =
    (libraryRepository?.observeLibraries() ?: flowOf(emptyMap())).stateIn(
      scope,
      SharingStarted.Eagerly,
      emptyMap(),
    )

  /** The editor's screen state (navigation, validation summary, lifecycle, outcome card). */
  val uiState: StateFlow<SurveyEditorUiState> =
    combine(
        baseInputs,
        librariesState,
        outcomeCard.card,
        sidePanelWidthDp,
      ) { base, libraries, outcome, panelWidth ->
        val capabilities =
          SurveyEditorCapabilities(
            canManageLibrary = manageLibraryUseCase != null,
            hasLiveGeocoder = placeRepository.hasLiveGeocoder,
            hasLazyLoadedProperties = entityTableRepository != null,
          )
        buildShellUiState(base, libraries, outcome, panelWidth, capabilities, resolveLibraryUseCase)
      }
      .stateIn(scope, SharingStarted.Eagerly, SurveyEditorUiState())

  private val libraryContext =
    uiState
      .map { it.library }
      .distinctUntilChanged()
      .stateIn(scope, SharingStarted.Eagerly, FormLibraryContext())

  private val libraryContributions = FormLibraryContributions(librariesState, libraryContext, scope)

  private val formEditors =
    SurveyFormEditors(scope) { formKey, formScope ->
      FormEditorViewModels.create(
        formKey = formKey,
        draftEditing = draftEditing,
        libraryFlow = libraryContext,
        addOrganizationConcept = { concept ->
          libraryContributions.addOrganizationConcept(manageLibraryUseCase, concept)
        },
        saveTemplate = { form, title, description, toGlobal ->
          libraryContributions.saveFormAsTemplate(
            manageLibraryUseCase,
            form,
            title,
            description,
            toGlobal,
          )
        },
        createDatasetForChoiceQuestion = { qIdx, kind ->
          draftEditing.editForFormWith(formKey, defaultNames.value) {
            createDatasetForChoiceQuestion(formKey, qIdx, kind)
          }
        },
        defaultNames = { defaultNames.value },
        coroutineScope = formScope,
      )
    }

  init {
    scope.launch {
      draftEditing.activeSurvey
        .map { Triple(it.surveyId, it.saved, it.workingCopy) }
        .distinctUntilChanged()
        .collect { (surveyId, saved, workingCopy) ->
          val current = draftEditing.session.value
          if (current.surveyId != surveyId) {
            if (getRestorableWorkingCopy.isRestorable(workingCopy, saved)) {
              draftEditing.update {
                SurveyDraftEditingSession(
                  surveyId = surveyId,
                  opened = saved,
                  draft = workingCopy,
                  isPromptingWorkingCopy = true,
                )
              }
            } else {
              draftEditing.update { SurveyDraftEditingSession(surveyId = surveyId) }
            }
            outcomeCard.dismiss()
            formEditors.clear()
          }
        }
    }
    scope.launch {
      uiState
        .map { state -> state.forms.map { it.key }.toSet() }
        .distinctUntilChanged()
        .collect { keys ->
          if (draftEditing.session.value.draft != null) {
            formEditors.closeRemoved(keys)
          }
        }
    }
    scope.launch {
      var prevSaving = false
      var prevHasDraft = false
      draftEditing.session.collect { editing ->
        val hasDraft = editing.draft != null
        val finishedSaving = prevSaving && !editing.isSaving
        val droppedDraft = prevHasDraft && !hasDraft
        if (finishedSaving || droppedDraft) {
          formEditors.clearUndoRedo()
        }
        prevSaving = editing.isSaving
        prevHasDraft = hasDraft
      }
    }
  }

  /** Drops the editing session of the active survey without discarding its stored working copy. */
  fun reset() {
    draftSession.reset()
    sidePanelWidthDp.value = SurveyEditorUiState.DEFAULT_SIDE_PANEL_WIDTH_DP
    outcomeCard.dismiss()
    formEditors.clear()
  }

  /** Opens [surveyId] with [initialDraft] immediately in the editor session. */
  fun openSurveyDraft(
    surveyId: String,
    initialDraft: SurveyEditorDraft,
    opened: SurveyEditorDraft = initialDraft,
  ) {
    draftSession.open(surveyId, initialDraft, opened)
    sidePanelWidthDp.value = SurveyEditorUiState.DEFAULT_SIDE_PANEL_WIDTH_DP
    outcomeCard.dismiss()
    formEditors.clear()
  }

  /** Replaces the working draft in the current session, freezing the opened one on first edit. */
  fun replaceWorkingDraft(
    transform: (SurveyEditorDraft) -> SurveyEditorDraft,
    section: SurveyEditorSection? = null,
  ) =
    draftEditing.editWith(defaultNames.value) {
      setDraft(transform(toDraft()))
      if (section != null) this.section = section
    }

  /** Saves the current working draft to the repository without emitting a leave-editor event. */
  suspend fun saveWorkingDraftNow(): SurveyEditorDraft? = draftSession.saveNow()

  /** Replaces Form [formKey] with [transform] of it. Datasets linked to the Form follow. */
  fun updateForm(formKey: String, transform: (EditorForm) -> EditorForm) =
    draftEditing.editForFormWith(formKey, defaultNames.value) { updateForm(formKey, transform) }

  /** Synchronizes the schema of all datasets linked to Form [formKey] with its questions. */
  fun syncDatasetsLinkedToForm(formKey: String) =
    draftEditing.editForFormWith(formKey, defaultNames.value) { syncDatasetsLinkedToForm(formKey) }

  override fun select(section: SurveyEditorSection) {
    draftEditing.update { s -> s.copy(section = section) }
  }

  override fun updateSidePanelWidth(widthDp: Float) {
    if (!widthDp.isFinite()) return
    sidePanelWidthDp.value =
      widthDp.coerceIn(
        SurveyEditorUiState.MIN_SIDE_PANEL_WIDTH_DP,
        SurveyEditorUiState.MAX_SIDE_PANEL_WIDTH_DP,
      )
  }

  override fun formEditor(formKey: String): FormEditorViewModels = formEditors[formKey]

  override fun publish() {
    val current = uiState.value
    if (draftEditing.session.value.isSaving || current.isReadOnly) return
    if (current.issueCount > 0) {
      navigateToFirstIssue(current)
      return
    }
    if (current.canPublish) {
      publishValidatedDraft(current.draft, current.opened, current.organizations)
    }
  }

  private fun publishValidatedDraft(
    currentDraft: SurveyEditorDraft,
    previous: SurveyEditorDraft,
    organizations: List<Organization>,
  ) {
    val check = saveSurveyDraft.checkQuota(currentDraft, organizations)
    if (check is QuotaCheckResult.Exceeded) {
      draftEditing.update { s ->
        s.copy(notice = SurveyDraftNotice.QuotaExceeded(check.message), isSaving = false)
      }
      return
    }
    val surveyId = draftEditing.surveyId
    draftEditing.update { s -> s.copy(isSaving = true) }
    scope.launch {
      draftSession.save(surveyId, previous = previous, snapshot = currentDraft)
      _events.tryEmit(SurveyEditorEvent.Published)
    }
  }

  override fun discardChanges() {
    if (draftEditing.session.value.isSaving) return
    val discardedSurveyId = draftSession.dropEdits()
    if (discardedSurveyId != null) {
      scope.launch { surveyEditorRepository.discardWorkingCopy(discardedSurveyId) }
    }
  }

  override fun close() {
    discardChanges()
    _events.tryEmit(SurveyEditorEvent.Closed)
  }

  override fun deleteSurvey() {
    val current = uiState.value
    val surveyId = current.surveyId
    if (draftEditing.session.value.isSaving || !current.canManageSurvey || surveyId.isBlank())
      return
    val discardedSurveyId = draftSession.dropEdits()
    outcomeCard.dismiss()
    scope.launch {
      deleteSurveyUseCase(surveyId, discardWorkingCopyOf = discardedSurveyId)
      _events.tryEmit(SurveyEditorEvent.Deleted)
    }
  }

  override fun onEditorOpened() {
    val current = uiState.value
    val session = draftEditing.session.value
    if (current.isReadOnly || session.isSaving) return
    if (session.draft != null) {
      if (current.hasUnpublishedChanges) {
        draftEditing.update { s -> s.copy(isPromptingWorkingCopy = true) }
      }
      return
    }
    val surveyId = draftEditing.activeSurvey.value.surveyId
    scope.launch {
      val restorable = getRestorableWorkingCopy(surveyId) ?: return@launch
      val latest = draftEditing.session.value
      val latestActiveId = draftEditing.activeSurvey.value.surveyId
      if (latest.isSaving || latest.draft != null || latestActiveId != surveyId) return@launch
      draftEditing.update { s ->
        s.copy(
          surveyId = surveyId,
          opened = restorable.saved,
          draft = restorable.workingCopy,
          isPromptingWorkingCopy = true,
        )
      }
    }
  }

  override fun continueWorkingCopy() {
    draftEditing.update { s -> s.copy(isPromptingWorkingCopy = false) }
  }

  override fun setLifecycleState(state: SurveyLifecycleState) {
    val current = uiState.value
    val lifecycle = surveyLifecycle ?: return
    if (
      draftEditing.session.value.isSaving ||
        !current.canManageSurvey ||
        current.lifecycleState == state
    ) {
      return
    }
    if (state == SurveyLifecycleState.PUBLISHED && current.issueCount > 0) {
      navigateToFirstIssue(current)
      return
    }
    val surveyId = current.surveyId
    val discardedSurveyId =
      if (state == SurveyLifecycleState.CLOSED || state == SurveyLifecycleState.ARCHIVED) {
        draftSession.dropEdits()
      } else {
        outcomeCard.dismiss()
        null
      }
    val shouldSave =
      state == SurveyLifecycleState.PUBLISHED &&
        (current.canPublish || current.draft.datasets.any(sampleGenerator::needsGeneration))
    scope.launch {
      if (discardedSurveyId != null) {
        surveyEditorRepository.discardWorkingCopy(discardedSurveyId)
      }
      if (shouldSave) {
        saveWorkingDraftNow()
      }
      lifecycle.setStateAndFindStopped(surveyId, state)?.let(outcomeCard::open)
    }
  }

  private fun navigateToFirstIssue(current: SurveyEditorUiState) {
    val firstFormWithIssues = current.forms.firstOrNull { current.formIssues(it).isNotEmpty() }
    if (firstFormWithIssues != null) {
      val formKey = firstFormWithIssues.key
      select(SurveyEditorSection.Form(formKey))
      val firstIssue = current.formIssues(firstFormWithIssues).first()
      val formEditor = formEditors[formKey].editor
      val messageKey = (firstIssue.message as? DomainMessage.Text)?.key
      if (messageKey == EditorIssueMessage.GOOGLE_EARTH_INCOMPATIBLE_QUESTION) {
        formEditor.selectPreviewTarget(FormPreviewTarget.WEB)
      }
      when {
        firstIssue.questionKey != null -> formEditor.select(firstIssue.questionKey)
        firstIssue.sectionId != null -> formEditor.selectSection(firstIssue.sectionId)
        else -> formEditor.selectFormSettings()
      }
      return
    }
    val firstDatasetWithIssues = current.datasets.firstOrNull { current.datasetIssueCount(it) > 0 }
    if (firstDatasetWithIssues != null) {
      select(SurveyEditorSection.Dataset(firstDatasetWithIssues.key))
    } else if (current.sharingIssues.isNotEmpty()) {
      select(SurveyEditorSection.Sharing)
    } else if (current.detailsIssues.isNotEmpty()) {
      select(SurveyEditorSection.Details)
    }
  }
}
