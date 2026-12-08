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
package org.openforis.collectone.web.domain.repository

import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.web.domain.model.editor.ActiveSurveyDraft
import org.openforis.collectone.web.domain.model.editor.FormEditingState
import org.openforis.collectone.web.domain.model.editor.SurveyDraftEdit
import org.openforis.collectone.web.domain.model.editor.SurveyDraftEditingSession
import org.openforis.collectone.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection

/**
 * The working copy of the active survey's draft that the web console edits, for one web session.
 *
 * It holds what is stored about the active survey ([activeSurvey]) and the editing session on top
 * of it ([session]). Until the first edit the draft is the survey's saved one; the first edit
 * freezes a copy as the opened snapshot and the draft under edit, which are compared for
 * unpublished changes. The Survey editor, its Form editors, and the Survey Creation Wizard all read
 * and change the same working copy here.
 *
 * Every change of the draft goes through [edit], [editForDataset], [rewindDataset], [restoreDraft],
 * or [replaceDraft], each of which is one update of [session] and is ignored while the survey
 * [isReadOnly]. While a session has an edited draft, it's autosaved to the survey's stored working
 * copy on every change, except while it's being saved, while the organizer is asked whether to
 * continue a restored working copy, and while the survey is read-only.
 */
interface SurveyDraftEditingRepository {
  /** What is stored about the active survey. */
  val activeSurvey: StateFlow<ActiveSurveyDraft>

  /** The editing session, which only this repository's functions replace. */
  val session: StateFlow<SurveyDraftEditingSession>

  /** The survey being edited: the session's, or the active survey before the session has one. */
  val surveyId: String

  /** The draft under edit, or the saved draft until the first edit. */
  val draft: SurveyEditorDraft

  /** The draft the edits started from, or the saved draft until the first edit. */
  val opened: SurveyEditorDraft

  /** Whether edits are ignored because the survey is closed or archived. */
  val isReadOnly: Boolean

  /**
   * Replaces the session with [transform] of it. For the session's own bookkeeping (starting over,
   * saving, prompting, the selected section); the draft is changed through the functions below.
   */
  fun update(transform: (SurveyDraftEditingSession) -> SurveyDraftEditingSession)

  /**
   * Stores [transform] of the draft, section, and notice as one change, freezing the opened
   * snapshot on the first edit. A changed draft gets its suggested grid spacing applied. A
   * transform that changes nothing leaves the session as it is.
   */
  fun edit(transform: (SurveyDraftEdit) -> SurveyDraftEdit)

  /**
   * Runs [edit] and atomically records the resulting change of the draft on dataset [datasetKey]'s
   * undo history, so schema, table, and map edits can be undone and redone.
   */
  fun editForDataset(datasetKey: String, transform: (SurveyDraftEdit) -> SurveyDraftEdit)

  /** Undoes ([toUndo]) or redoes the last recorded edit of dataset [datasetKey], if any. */
  fun rewindDataset(datasetKey: String, toUndo: Boolean)

  /**
   * Runs [edit] and atomically records the resulting change of the draft on Form [formKey]'s undo
   * history, updating its selected question via [selectAfter] when given.
   */
  fun editForForm(
    formKey: String,
    selectAfter: ((EditorForm) -> String?)? = null,
    transform: (SurveyDraftEdit) -> SurveyDraftEdit,
  )

  /** Undoes ([toUndo]) or redoes the last recorded edit of Form [formKey], if any. */
  fun rewindForm(formKey: String, toUndo: Boolean)

  /**
   * Records a mutation of the draft from [before] to [after] on Form [formKey]'s undo history (for
   * mutations initiated outside the Form editor).
   */
  fun recordFormMutation(formKey: String, before: SurveyEditorDraft, after: SurveyEditorDraft)

  /** Clears the undo and redo stacks of Form [formKey]. */
  fun clearFormUndoRedo(formKey: String) {
    updateFormEditing(formKey) { it.copy(undoRedo = it.undoRedo.clear()) }
  }

  /** Navigates the editor to [section]. */
  fun selectSection(section: SurveyEditorSection) {
    update { it.copy(section = section) }
  }

  /** Sets or clears ([notice] = `null`) the editor notice, optionally clearing [isSaving]. */
  fun setNotice(notice: SurveyDraftNotice?, clearSaving: Boolean = false) {
    update { s -> s.copy(notice = notice, isSaving = if (clearSaving) false else s.isSaving) }
  }

  /** Marks whether the session is currently saving. */
  fun setSaving(saving: Boolean) {
    update { it.copy(isSaving = saving) }
  }

  /** Prompts the organizer to continue or discard the session's current working copy. */
  fun promptWorkingCopy() {
    update { it.copy(isPromptingWorkingCopy = true) }
  }

  /** Restores [workingCopy] (started from [opened]) for [surveyId] and prompts to continue it. */
  fun restoreWorkingCopyPrompt(
    surveyId: String,
    opened: SurveyEditorDraft,
    workingCopy: SurveyEditorDraft,
  ) {
    update { s ->
      s.copy(
        surveyId = surveyId,
        opened = opened,
        draft = workingCopy,
        isPromptingWorkingCopy = true,
      )
    }
  }

  /** Dismisses the prompt to continue editing a restored working copy. */
  fun dismissWorkingCopyPrompt() {
    update { it.copy(isPromptingWorkingCopy = false) }
  }

  /** Updates Form [formKey]'s per-Form editing state with [transform]. */
  fun updateFormEditing(formKey: String, transform: (FormEditingState) -> FormEditingState) {
    update { s ->
      val current = s.forms[formKey] ?: FormEditingState()
      s.copy(forms = s.forms + (formKey to transform(current)))
    }
  }

  /**
   * Stores [draft], a whole draft recorded earlier in this session (by an undo history), as the
   * edited draft. Unlike [edit] it derives nothing (such as suggested grid spacing): the draft was
   * already derived when it was first recorded.
   */
  fun restoreDraft(draft: SurveyEditorDraft)

  /**
   * Replaces the edited draft with [transform] of it (with its suggested grid spacing applied),
   * freezing the opened snapshot on the first edit, and opens [section] when it isn't `null`.
   */
  fun replaceDraft(
    transform: (SurveyEditorDraft) -> SurveyEditorDraft,
    section: SurveyEditorSection? = null,
  )
}
