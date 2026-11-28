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
import org.openforis.collectone.v2.app.domain.model.QuotaAndCostEnforcer
import org.openforis.collectone.v2.app.domain.model.QuotaCheckResult
import org.openforis.collectone.v2.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.web.domain.model.editor.SuggestedGridSpacing
import org.openforis.collectone.v2.web.domain.usecase.SurveyLifecycleUseCase
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorViewModel
import org.openforis.collectone.v2.web.ui.surveyoutcome.SurveyOutcomeCardHolder
import org.openforis.collectone.v2.web.ui.text.EditorText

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
  private val samplePlotHandler: SurveySamplePlotHandler,
) : SurveyNavigationActions, SurveyLifecycleActions {
  private val surveyRepository = deps.surveyRepository
  private val surveyEditorRepository = deps.surveyEditorRepository
  private val surveyLifecycle = deps.surveyLifecycle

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
    session.value = SurveyEditorSession(surveyId = data.value.surveyId)
    outcomeCard.dismiss()
    formEditors.clear()
    samplePlotHandler.resetInputHashes()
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
    val withSuggestedSpacing = SuggestedGridSpacing.applyTo(initialDraft, initialDraft)
    session.value =
      SurveyEditorSession(
        surveyId = surveyId,
        opened = if (opened === initialDraft) withSuggestedSpacing else opened,
        draft = withSuggestedSpacing,
      )
    outcomeCard.dismiss()
    formEditors.clear()
    samplePlotHandler.resetInputHashes()
  }

  /** Saves the current working draft to the repository without emitting a leave-editor event. */
  suspend fun saveWorkingDraftNow(): SurveyEditorDraft? {
    val surveyId = activeSessionSurveyId
    if (surveyId.isBlank()) return null
    session.update { it.copy(isSaving = true) }
    return saveSession(surveyId, previous = opened, snapshot = draft)
  }

  /**
   * Saves [surveyId]'s edits and ends its editing session. The save keeps going if the organizer
   * leaves the editor or opens another survey meanwhile: it then saves [snapshot] (the draft when
   * saving started) and leaves the other survey's session alone. Autosave and discarding are paused
   * while [SurveyEditorSession.isSaving], so neither can resurrect or drop the edits being saved.
   */
  private suspend fun saveSession(
    surveyId: String,
    previous: SurveyEditorDraft,
    snapshot: SurveyEditorDraft,
  ): SurveyEditorDraft {
    fun isSameSession() = session.value.surveyId == surveyId && data.value.surveyId == surveyId
    try {
      if (isSameSession()) samplePlotHandler.generatePendingSamplePlots()
      val toSave = if (isSameSession() && session.value.draft != null) draft else snapshot
      surveyEditorRepository.saveDraft(surveyId, toSave, previous = previous)
      return toSave
    } finally {
      session.update {
        if (it.surveyId != surveyId) {
          it.copy(isSaving = false)
        } else {
          it.copy(
            draft = null,
            opened = null,
            isPromptingWorkingCopy = false,
            isSaving = false,
            generationErrors = emptyMap(),
            organizationNotice = null,
            datasetUndoRedo = emptyMap(),
          )
        }
      }
      if (isSameSession()) formEditors.clearUndoRedo()
    }
  }

  // --- Navigation, layout & lifecycle ---

  override fun select(section: SurveyEditorSection) {
    session.update { it.copy(section = section) }
  }

  override fun updateSidePanelWidth(widthDp: Float) {
    if (!widthDp.isFinite()) return
    session.update {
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
    val org =
      currentDraft.details.organizationId?.let { id ->
        data.value.organizations.firstOrNull { it.id == id }
      }
    val globalLimits = data.value.organizations.firstOrNull { it.isSynthetic }?.quotaLimits
    val check =
      QuotaAndCostEnforcer.checkSurveyDesign(
        draft = currentDraft,
        organization = org,
        globalLimits = globalLimits,
      )
    if (check is QuotaCheckResult.Exceeded) {
      session.update {
        it.copy(
          organizationNotice = EditorText.Localized(check.message.toUiText()),
          isSaving = false,
        )
      }
      return
    }

    val surveyId = activeSessionSurveyId
    val previous = opened
    session.update { it.copy(isSaving = true) }
    scope.launch {
      saveSession(surveyId, previous = previous, snapshot = currentDraft)
      _events.tryEmit(SurveyEditorEvent.Published)
    }
  }

  override fun discardChanges() {
    if (session.value.isSaving) return
    val discardedSurveyId = clearSessionForDiscard()
    if (discardedSurveyId != null) {
      scope.launch { surveyEditorRepository.discardWorkingCopy(discardedSurveyId) }
    }
  }

  /**
   * Resets uncommitted session state synchronously and returns the survey ID whose working copy
   * should be discarded, or `null` if no stored working copy needs discarding.
   */
  private fun clearSessionForDiscard(): String? {
    val discardedSurveyId =
      session.value.surveyId.takeIf {
        session.value.draft != null || data.value.workingCopyDraft != null
      } ?: data.value.surveyId.takeIf { it.isNotBlank() && data.value.workingCopyDraft != null }
    val live = data.value.liveDraft
    formEditors.clearUndoRedo()
    session.update { s ->
      val current = s.section
      val stillExists =
        when (current) {
          is SurveyEditorSection.Form -> live.forms.any { it.key == current.key }
          is SurveyEditorSection.Dataset -> live.datasets.any { it.key == current.key }
          else -> true
        }
      s.copy(
        draft = null,
        opened = null,
        isPromptingWorkingCopy = false,
        generationErrors = emptyMap(),
        organizationNotice = null,
        datasetUndoRedo = emptyMap(),
        section = if (stillExists) current else SurveyEditorSection.Details,
      )
    }
    return discardedSurveyId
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
    val discardedSurveyId = clearSessionForDiscard()
    outcomeCard.dismiss()
    scope.launch {
      if (discardedSurveyId != null) surveyEditorRepository.discardWorkingCopy(discardedSurveyId)
      // Removes it locally and queues the move to Trash for the server.
      surveyRepository.deleteSurvey(surveyId)
      if (surveyRepository.getActiveSurveyId() == surveyId) surveyRepository.setActiveSurveyId("")
      _events.tryEmit(SurveyEditorEvent.Deleted)
    }
  }

  override fun onEditorOpened() {
    if (uiState.value.isReadOnly || session.value.isSaving) return
    if (session.value.draft != null) {
      if (uiState.value.hasUnpublishedChanges) {
        session.update { it.copy(isPromptingWorkingCopy = true) }
      }
      return
    }
    val surveyId = data.value.surveyId
    // Read the store directly: the observed data can lag behind a save that just happened.
    scope.launch {
      val workingCopy = surveyEditorRepository.getWorkingCopyDraft(surveyId) ?: return@launch
      val saved = surveyEditorRepository.getDraft(surveyId)
      val current = session.value
      if (
        current.isSaving ||
          current.draft != null ||
          data.value.surveyId != surveyId ||
          workingCopy.copy(nextKeyId = 0) == saved.copy(nextKeyId = 0)
      ) {
        return@launch
      }
      session.update {
        it.copy(
          surveyId = surveyId,
          opened = saved,
          draft = workingCopy,
          isPromptingWorkingCopy = true,
        )
      }
    }
  }

  override fun continueWorkingCopy() {
    session.update { it.copy(isPromptingWorkingCopy = false) }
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
        clearSessionForDiscard()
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
      (current.canPublish || draft.datasets.any(samplePlotHandler::needsSampleGeneration))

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
    val stoppedCollecting = lifecycle.setState(surveyId, state)
    if (stoppedCollecting) {
      surveyRepository.getSurveys().firstOrNull { it.id == surveyId }?.let(outcomeCard::open)
    }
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
      val formEditor = formEditors[formKey]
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

  override fun formEditor(formKey: String): FormEditorViewModel = formEditors[formKey]
}
