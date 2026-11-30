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

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.QuotaCheckResult
import org.openforis.collectone.v2.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.usecase.SurveyLifecycleUseCase
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorViewModels
import org.openforis.collectone.v2.web.ui.surveyoutcome.SurveyOutcomeCardHolder

/**
 * Moving around the Survey editor and the life of an editing session: opening and resetting it,
 * saving and publishing the draft, discarding it, deleting the survey, and closing, archiving, or
 * reopening it. Leaving the editor is published as [SurveyEditorEvent]s for the app shell.
 */
internal class SurveyEditorLifecycleHandler(
  deps: SurveyEditorDependencies,
  private val scope: CoroutineScope,
  private val store: SurveyEditorDraftStore,
  private val outcomeCard: SurveyOutcomeCardHolder,
  private val formEditors: SurveyFormEditors,
) : SurveyNavigationActions, SurveyLifecycleActions {
  private val surveyEditorRepository = deps.surveyEditorRepository
  private val surveyLifecycle = deps.surveyLifecycle
  private val saveSurveyDraft = deps.saveSurveyDraft
  private val draftSession = deps.sessionUseCase
  private val sampleGenerator = deps.sampleGenerator
  private val deleteSurveyUseCase = deps.deleteSurvey
  private val getRestorableWorkingCopy = deps.getRestorableWorkingCopy

  private val session
    get() = store.session

  private val data
    get() = store.data

  private val uiState
    get() = store.uiState

  private val draft
    get() = store.draft

  private val opened
    get() = store.opened

  private val activeSessionSurveyId
    get() = store.activeSessionSurveyId

  private val _events =
    MutableSharedFlow<SurveyEditorEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of editor actions that the app shell applies outside this slice. */
  val events: Flow<SurveyEditorEvent> = _events.asSharedFlow()

  /**
   * Drops the editing session of the active survey without discarding its stored working copy:
   * unsaved edits, the section and panel width, the outcome card, the Form editors, and the cached
   * sample design fingerprints. Called when the app's session is reset.
   */
  fun reset() {
    draftSession.reset()
    store.resetScreen()
    outcomeCard.dismiss()
    formEditors.clear()
  }

  /**
   * Opens [surveyId] with [initialDraft] immediately in the editor session so callers (such as the
   * Survey Creation Wizard) do not race with asynchronous [data] emissions. [opened] is the draft
   * the edits started from: the saved draft when [initialDraft] is a restored working copy.
   */
  fun openSurveyDraft(
    surveyId: String,
    initialDraft: SurveyEditorDraft,
    opened: SurveyEditorDraft = initialDraft,
  ) {
    draftSession.open(surveyId, initialDraft, opened)
    store.resetScreen()
    outcomeCard.dismiss()
    formEditors.clear()
  }

  /** Saves the current working draft to the repository without emitting a leave-editor event. */
  suspend fun saveWorkingDraftNow(): SurveyEditorDraft? = draftSession.saveNow()

  // --- Navigation, layout & lifecycle ---

  override fun select(section: SurveyEditorSection) {
    store.update { it.copy(section = section) }
  }

  override fun updateSidePanelWidth(widthDp: Float) {
    if (!widthDp.isFinite()) return
    store.updateScreen {
      it.copy(
        sidePanelWidthDp =
          widthDp.coerceIn(
            SurveyEditorUiState.MIN_SIDE_PANEL_WIDTH_DP,
            SurveyEditorUiState.MAX_SIDE_PANEL_WIDTH_DP,
          )
      )
    }
  }

  override fun publish() {
    val current = uiState.value
    if (session.value.isSaving || current.isReadOnly) return
    if (current.issueCount > 0) {
      navigateToFirstIssue(current)
      return
    }
    if (current.canPublish) {
      publishValidatedDraft(draft)
    }
  }

  private fun publishValidatedDraft(currentDraft: SurveyEditorDraft) {
    val check = saveSurveyDraft.checkQuota(currentDraft, data.value.organizations)
    if (check is QuotaCheckResult.Exceeded) {
      store.update {
        it.copy(
          notice = SurveyDraftNotice.QuotaExceeded(check.message),
          isSaving = false,
        )
      }
      return
    }

    val surveyId = activeSessionSurveyId
    val previous = opened
    store.update { it.copy(isSaving = true) }
    scope.launch {
      draftSession.save(surveyId, previous = previous, snapshot = currentDraft)
      _events.tryEmit(SurveyEditorEvent.Published)
    }
  }

  override fun discardChanges() {
    if (session.value.isSaving) return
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
    if (session.value.isSaving || !current.canManageSurvey || surveyId.isBlank()) return
    // Uncommitted edits of a survey being deleted can't be kept.
    val discardedSurveyId = draftSession.dropEdits()
    outcomeCard.dismiss()
    scope.launch {
      deleteSurveyUseCase(surveyId, discardWorkingCopyOf = discardedSurveyId)
      _events.tryEmit(SurveyEditorEvent.Deleted)
    }
  }

  override fun onEditorOpened() {
    if (uiState.value.isReadOnly || session.value.isSaving) return
    if (session.value.draft != null) {
      if (uiState.value.hasUnpublishedChanges) {
        store.update { it.copy(isPromptingWorkingCopy = true) }
      }
      return
    }
    val surveyId = data.value.surveyId
    // Read the store directly: the observed data can lag behind a save that just happened.
    scope.launch {
      val restorable = getRestorableWorkingCopy(surveyId) ?: return@launch
      val current = session.value
      if (current.isSaving || current.draft != null || data.value.surveyId != surveyId) {
        return@launch
      }
      store.update {
        it.copy(
          surveyId = surveyId,
          opened = restorable.saved,
          draft = restorable.workingCopy,
          isPromptingWorkingCopy = true,
        )
      }
    }
  }

  override fun continueWorkingCopy() {
    store.update { it.copy(isPromptingWorkingCopy = false) }
  }

  override fun setLifecycleState(state: SurveyLifecycleState) {
    val current = uiState.value
    val lifecycle = surveyLifecycle ?: return
    if (!canChangeLifecycleState(current, state)) return
    if (state == SurveyLifecycleState.PUBLISHED && current.issueCount > 0) {
      navigateToFirstIssue(current)
      return
    }
    val surveyId = current.surveyId
    // A closed or archived survey is read-only, so uncommitted edits can't be kept.
    val discardedSurveyId =
      if (state == SurveyLifecycleState.CLOSED || state == SurveyLifecycleState.ARCHIVED) {
        draftSession.dropEdits()
      } else {
        outcomeCard.dismiss()
        null
      }
    val shouldSave = shouldSaveBeforePublishing(state, current)
    scope.launch {
      applyLifecycleTransition(lifecycle, surveyId, state, discardedSurveyId, shouldSave)
    }
  }

  private fun canChangeLifecycleState(
    current: SurveyEditorUiState,
    state: SurveyLifecycleState,
  ): Boolean = !session.value.isSaving && current.canManageSurvey && current.lifecycleState != state

  private fun shouldSaveBeforePublishing(
    state: SurveyLifecycleState,
    current: SurveyEditorUiState,
  ): Boolean =
    state == SurveyLifecycleState.PUBLISHED &&
      (current.canPublish || draft.datasets.any(sampleGenerator::needsGeneration))

  private suspend fun applyLifecycleTransition(
    lifecycle: SurveyLifecycleUseCase,
    surveyId: String,
    state: SurveyLifecycleState,
    discardedSurveyId: String?,
    shouldSave: Boolean,
  ) {
    if (discardedSurveyId != null) {
      surveyEditorRepository.discardWorkingCopy(discardedSurveyId)
    }
    if (shouldSave) {
      saveWorkingDraftNow()
    }
    lifecycle.setStateAndFindStopped(surveyId, state)?.let(outcomeCard::open)
  }

  /**
   * Navigates the editor to the first Form or Dataset with a blocking validation issue and selects
   * the offending question when applicable, so the user immediately sees why saving/publishing was
   * blocked.
   */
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

  override fun formEditor(formKey: String): FormEditorViewModels = formEditors[formKey]
}
