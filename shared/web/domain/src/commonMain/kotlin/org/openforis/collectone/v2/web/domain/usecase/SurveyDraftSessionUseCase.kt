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
package org.openforis.collectone.v2.web.domain.usecase

import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.web.domain.model.editor.SuggestedGridSpacing
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEditingSession
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository

/**
 * Starts and ends the editing sessions of the survey draft's working copy: opening a draft, saving
 * the edits, and dropping them.
 */
class SurveyDraftSessionUseCase(
  private val draftEditing: SurveyDraftEditingRepository,
  private val sampleGenerator: DraftSamplePlotGenerator,
  private val saveSurveyDraft: SaveSurveyDraftUseCase,
) {
  /**
   * Starts a new editing session for [surveyId], on [draft] (edited from [opened]) when given.
   * Nothing of the previous session is kept.
   */
  fun start(
    surveyId: String?,
    opened: SurveyEditorDraft? = null,
    draft: SurveyEditorDraft? = null,
    isPromptingWorkingCopy: Boolean = false,
  ) {
    draftEditing.update {
      SurveyDraftEditingSession(
        surveyId = surveyId,
        opened = opened,
        draft = draft,
        isPromptingWorkingCopy = isPromptingWorkingCopy,
      )
    }
  }

  /**
   * Starts a new editing session of the active survey without discarding its stored working copy,
   * and forgets the cached sample design fingerprints.
   */
  fun reset() {
    start(surveyId = draftEditing.activeSurvey.value.surveyId)
    sampleGenerator.resetInputHashes()
  }

  /**
   * Opens [surveyId] with [initialDraft] right away, so a caller that just created or picked the
   * survey doesn't wait for the store to report it as active. [opened] is the draft the edits
   * started from: the saved draft when [initialDraft] is a restored working copy.
   */
  fun open(
    surveyId: String,
    initialDraft: SurveyEditorDraft,
    opened: SurveyEditorDraft = initialDraft,
  ) {
    val withSuggestedSpacing = SuggestedGridSpacing.applyTo(initialDraft, initialDraft)
    start(
      surveyId = surveyId,
      opened = if (opened === initialDraft) withSuggestedSpacing else opened,
      draft = withSuggestedSpacing,
    )
    sampleGenerator.resetInputHashes()
  }

  /** Saves the working draft now; `null` if there is no survey to save it to. */
  suspend fun saveNow(): SurveyEditorDraft? {
    val surveyId = draftEditing.surveyId
    if (surveyId.isBlank()) return null
    draftEditing.update { it.copy(isSaving = true) }
    return save(surveyId, previous = draftEditing.opened, snapshot = draftEditing.draft)
  }

  /**
   * Saves [surveyId]'s edits and ends its editing session; the caller has marked the session as
   * saving. Sample plots that are missing or out of date are generated first. The save keeps going
   * if the organizer leaves the editor or opens another survey meanwhile: it then saves [snapshot]
   * (the draft when saving started) and leaves the other survey's session alone. Autosave and
   * discarding are paused while the session is saving, so neither can resurrect or drop the edits
   * being saved.
   */
  suspend fun save(
    surveyId: String,
    previous: SurveyEditorDraft,
    snapshot: SurveyEditorDraft,
  ): SurveyEditorDraft {
    fun isSameSession() =
      draftEditing.session.value.surveyId == surveyId &&
        draftEditing.activeSurvey.value.surveyId == surveyId
    try {
      if (isSameSession()) sampleGenerator.generatePending()
      val toSave =
        if (isSameSession() && draftEditing.session.value.draft != null) draftEditing.draft
        else snapshot
      saveSurveyDraft.save(surveyId, toSave, previous = previous)
      return toSave
    } finally {
      val sameSession = isSameSession()
      draftEditing.update {
        if (it.surveyId != surveyId) {
          it.copy(isSaving = false)
        } else {
          val ended =
            it.copy(
              draft = null,
              opened = null,
              isPromptingWorkingCopy = false,
              isSaving = false,
              generationErrors = emptyMap(),
              notice = null,
              datasetUndoRedo = emptyMap(),
            )
          if (sameSession) ended.withoutFormUndoRedo() else ended
        }
      }
    }
  }

  /**
   * Drops the session's edits at once, showing the saved draft again (and the survey's details if
   * the open Form or dataset isn't in it), and returns the ID of the survey whose stored working
   * copy the caller should discard, or `null` if there is none to discard.
   */
  fun dropEdits(): String? {
    val session = draftEditing.session.value
    val active = draftEditing.activeSurvey.value
    val discardedSurveyId =
      session.surveyId.takeIf { session.draft != null || active.workingCopy != null }
        ?: active.surveyId.takeIf { it.isNotBlank() && active.workingCopy != null }
    val live = active.saved
    draftEditing.update { s ->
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
          notice = null,
          datasetUndoRedo = emptyMap(),
          section = if (stillExists) current else SurveyEditorSection.Details,
        )
        .withoutFormUndoRedo()
    }
    return discardedSurveyId
  }
}
