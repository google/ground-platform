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
package org.openforis.collectone.web.domain.model.editor

import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft

/**
 * Pure, atomic session transitions for [SurveyDraftEditingSession].
 *
 * All undo/redo recording ([SurveyEditorMutation.between] + [SurveyUndoRedoStack.record]) and
 * rewind transitions for datasets and Forms go through these functions so every edit updates the
 * draft and its undo history in a single session emission.
 */
object SurveyDraftEditingTransitions {
  /**
   * Applies [transform] to the draft, section, and notice of [session], freezing the opened
   * snapshot on the first edit. Returns [session] unchanged if read-only or nothing changed.
   */
  fun commitEdit(
    session: SurveyDraftEditingSession,
    active: ActiveSurveyDraft,
    applySuggestedGridSpacing: Boolean,
    transform: (SurveyDraftEdit) -> SurveyDraftEdit,
  ): SurveyDraftEditingSession {
    if (session.isReadOnly(active)) return session
    val before = session.draft(active)
    val openedBefore = session.opened(active)
    val edit = transform(SurveyDraftEdit(before, session.section, session.notice))
    val after =
      if (applySuggestedGridSpacing && edit.draft != before) {
        SuggestedGridSpacing.applyTo(before, edit.draft)
      } else {
        edit.draft
      }
    if (after == before && edit.section == session.section && edit.notice == session.notice) {
      return session
    }
    return session.copy(
      surveyId = session.surveyId(active),
      opened = openedBefore,
      draft = after,
      isPromptingWorkingCopy = false,
      section = edit.section,
      notice = edit.notice,
    )
  }

  /**
   * Applies [transform] and atomically records the resulting draft mutation on dataset
   * [datasetKey]'s undo history.
   */
  fun commitDatasetEdit(
    session: SurveyDraftEditingSession,
    active: ActiveSurveyDraft,
    datasetKey: String,
    applySuggestedGridSpacing: Boolean,
    transform: (SurveyDraftEdit) -> SurveyDraftEdit,
  ): SurveyDraftEditingSession {
    val before = session.draft(active)
    val edited = commitEdit(session, active, applySuggestedGridSpacing, transform)
    if (edited === session) return session
    val after = edited.draft(active)
    val mutation = SurveyEditorMutation.between(before, after)
    if (mutation == null || after.datasets.none { it.key == datasetKey }) return edited
    val stack = edited.datasetUndoRedo[datasetKey] ?: SurveyUndoRedoStack()
    return edited.copy(
      datasetUndoRedo = edited.datasetUndoRedo + (datasetKey to stack.record(mutation))
    )
  }

  /**
   * Applies [transform] and atomically records the resulting draft mutation on Form [formKey]'s
   * undo history, updating its selected question via [selectAfter] when given.
   */
  fun commitFormEdit(
    session: SurveyDraftEditingSession,
    active: ActiveSurveyDraft,
    formKey: String,
    applySuggestedGridSpacing: Boolean,
    selectAfter: ((EditorForm) -> String?)? = null,
    transform: (SurveyDraftEdit) -> SurveyDraftEdit,
  ): SurveyDraftEditingSession {
    val before = session.draft(active)
    val edited = commitEdit(session, active, applySuggestedGridSpacing, transform)
    if (edited === session) return session
    val after = edited.draft(active)
    val formAfter = after.forms.firstOrNull { it.key == formKey }?.form ?: return edited
    val formBefore = before.forms.firstOrNull { it.key == formKey }?.form
    val current = edited.forms[formKey] ?: FormEditingState()
    val selectedBefore =
      if (selectAfter != null) current.selectedKey
      else current.selectedKey?.takeIf { formBefore?.indexOf(it) ?: -1 >= 0 }
    val resolvedSelectedAfter =
      (if (selectAfter != null) selectAfter(formAfter) else current.selectedKey)?.takeIf {
        formAfter.indexOf(it) >= 0
      }
    val mutation =
      SurveyEditorMutation.between(
        before = before,
        after = after,
        formKey = formKey,
        selectedQuestionKeyBefore = selectedBefore,
        selectedQuestionKeyAfter = resolvedSelectedAfter,
      )
    val updatedFormEditing =
      current.copy(
        selectedKey = resolvedSelectedAfter,
        undoRedo = if (mutation != null) current.undoRedo.record(mutation) else current.undoRedo,
      )
    return edited.copy(forms = edited.forms + (formKey to updatedFormEditing))
  }

  /**
   * Records a mutation from [before] to [after] initiated outside the Form editor on Form
   * [formKey]'s undo history.
   */
  fun recordFormMutation(
    session: SurveyDraftEditingSession,
    active: ActiveSurveyDraft,
    formKey: String,
    before: SurveyEditorDraft,
    after: SurveyEditorDraft,
  ): SurveyDraftEditingSession {
    if (session.isReadOnly(active)) return session
    val currentDraft = session.draft(active)
    val formBefore =
      before.forms.firstOrNull { it.key == formKey }?.form
        ?: currentDraft.forms.firstOrNull { it.key == formKey }?.form
    val formAfter =
      after.forms.firstOrNull { it.key == formKey }?.form
        ?: currentDraft.forms.firstOrNull { it.key == formKey }?.form
    val current = session.forms[formKey] ?: FormEditingState()
    val selectedBefore = current.selectedKey?.takeIf { formBefore?.indexOf(it) ?: -1 >= 0 }
    val selectedAfter = current.selectedKey?.takeIf { formAfter?.indexOf(it) ?: -1 >= 0 }
    val mutation =
      SurveyEditorMutation.between(
        before = before,
        after = after,
        formKey = formKey,
        selectedQuestionKeyBefore = selectedBefore,
        selectedQuestionKeyAfter = selectedAfter,
      ) ?: return session
    val updated =
      current.copy(selectedKey = selectedAfter, undoRedo = current.undoRedo.record(mutation))
    return session.copy(forms = session.forms + (formKey to updated))
  }

  /** Atomically undoes ([toUndo]) or redoes the top recorded edit of dataset [datasetKey]. */
  fun rewindDataset(
    session: SurveyDraftEditingSession,
    active: ActiveSurveyDraft,
    datasetKey: String,
    toUndo: Boolean,
  ): SurveyDraftEditingSession {
    if (session.isReadOnly(active)) return session
    val stack = session.datasetUndoRedo[datasetKey] ?: return session
    val currentDraft = session.draft(active)
    val transition =
      (if (toUndo) stack.undo(currentDraft) else stack.redo(currentDraft)) ?: return session
    return session.copy(
      surveyId = session.surveyId(active),
      opened = session.opened(active),
      draft = transition.draft,
      isPromptingWorkingCopy = false,
      datasetUndoRedo = session.datasetUndoRedo + (datasetKey to transition.stack),
    )
  }

  /** Atomically undoes ([toUndo]) or redoes the top recorded edit of Form [formKey]. */
  fun rewindForm(
    session: SurveyDraftEditingSession,
    active: ActiveSurveyDraft,
    formKey: String,
    toUndo: Boolean,
  ): SurveyDraftEditingSession {
    if (session.isReadOnly(active)) return session
    val current = session.forms[formKey] ?: return session
    val currentDraft = session.draft(active)
    val transition =
      (if (toUndo) current.undoRedo.undo(currentDraft) else current.undoRedo.redo(currentDraft))
        ?: return session
    val formAfter =
      transition.draft.forms.firstOrNull { it.key == formKey }?.form
        ?: currentDraft.forms.firstOrNull { it.key == formKey }?.form
    val selection =
      if (toUndo) transition.mutation.selectedQuestionKeyBefore
      else transition.mutation.selectedQuestionKeyAfter
    val updatedForm =
      current.copy(
        selectedKey = selection?.takeIf { formAfter?.indexOf(it) ?: -1 >= 0 },
        undoRedo = transition.stack,
      )
    return session.copy(
      surveyId = session.surveyId(active),
      opened = session.opened(active),
      draft = transition.draft,
      isPromptingWorkingCopy = false,
      forms = session.forms + (formKey to updatedForm),
    )
  }
}
