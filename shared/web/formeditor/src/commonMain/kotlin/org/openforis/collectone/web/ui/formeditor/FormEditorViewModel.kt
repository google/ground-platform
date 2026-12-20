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
package org.openforis.collectone.web.ui.formeditor

import androidx.lifecycle.ViewModel
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorFormTemplates
import org.openforis.collectone.app.domain.model.editor.FormIds
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.model.editor.FormEditingState
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.ui.text.EditorDefaultNames

/**
 * ViewModel for the Form editor's shell: selection, preview target, panels, Form-level settings,
 * and undo/redo over [draftEditing].
 */
class FormEditorViewModel(
  private val formKey: String = DEFAULT_STANDALONE_FORM_KEY,
  private val draftEditing: SurveyDraftEditingRepository,
  private val coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), FormUndoRedoActions, FormSelectionActions, FormSettingsActions {

  private data class PanelsState(
    val isAdvancedExpanded: Boolean = false,
    val sidePanelWidthDp: Float = FormEditorUiState.DEFAULT_SIDE_PANEL_WIDTH_DP,
  )

  private val panels = MutableStateFlow(PanelsState())

  init {
    // A new editor starts on the Form's first question, whatever an earlier editor left behind.
    val initialSelectedKey = draftEditing.form(formKey).questions.firstOrNull()?.key
    draftEditing.updateFormEditing(formKey) { existing ->
      if (existing.selectedKey == null && initialSelectedKey != null) {
        existing.copy(selectedKey = initialSelectedKey)
      } else {
        existing
      }
    }
  }

  val uiState: StateFlow<FormEditorUiState> =
    combine(draftEditing.activeSurvey, draftEditing.session, panels) { active, session, panelState
        ->
        val draft = session.draft(active)
        val form = draft.forms.firstOrNull { it.key == formKey }?.form ?: draftEditing.form(formKey)
        val datasets =
          if (
            draftEditing is StandaloneSurveyDraftEditingRepository &&
              draftEditing.formKey == formKey
          ) {
            draftEditing.standaloneDatasets
          } else {
            draftEditing.datasetsForForm(formKey)
          }
        val editing = session.forms[formKey] ?: FormEditingState()
        val readOnly = session.isReadOnly(active)
        FormEditorUiState(
          form = form,
          datasets = datasets,
          selectedKey = editing.selectedKey,
          isAdvancedExpanded = panelState.isAdvancedExpanded,
          sidePanelWidthDp = panelState.sidePanelWidthDp,
          undoStack = editing.undoRedo.undoStack,
          redoStack = editing.undoRedo.redoStack,
          isReadOnly = readOnly,
        )
      }
      .stateIn(
        coroutineScope,
        SharingStarted.Eagerly,
        FormEditorUiState(
          form = draftEditing.form(formKey),
          datasets = draftEditing.datasetsForForm(formKey),
          selectedKey = draftEditing.formEditing(formKey).selectedKey,
          undoStack = draftEditing.formEditing(formKey).undoRedo.undoStack,
          redoStack = draftEditing.formEditing(formKey).undoRedo.redoStack,
          isReadOnly = draftEditing.isReadOnly,
        ),
      )

  // --- Selection & panels ---

  override fun select(key: String?) {
    draftEditing.updateFormEditing(formKey) {
      it.copy(selectedKey = key?.takeIf { k -> draftEditing.form(formKey).indexOf(k) >= 0 })
    }
  }

  override fun selectForm() {
    draftEditing.updateFormEditing(formKey) { it.copy(selectedKey = null) }
  }

  override fun selectFormSettings() = selectForm()

  override fun setAdvancedExpanded(expanded: Boolean) {
    panels.update { it.copy(isAdvancedExpanded = expanded) }
  }

  override fun updateSidePanelWidth(widthDp: Float) {
    if (!widthDp.isFinite()) return
    panels.update {
      it.copy(
        sidePanelWidthDp =
          widthDp.coerceIn(
            FormEditorUiState.MIN_SIDE_PANEL_WIDTH_DP,
            FormEditorUiState.MAX_SIDE_PANEL_WIDTH_DP,
          )
      )
    }
  }

  // --- Form settings ---

  override fun updateTitle(title: String) {
    draftEditing.mutateForm(formKey) { it.copy(title = title) }
  }

  override fun updateCollectDataButtonLabel(collectDataButtonLabel: String) {
    draftEditing.mutateForm(formKey) { it.copy(collectDataButtonLabel = collectDataButtonLabel) }
  }

  // --- Undo / Redo ---

  override fun undo() = draftEditing.rewindForm(formKey, toUndo = true)

  override fun redo() = draftEditing.rewindForm(formKey, toUndo = false)

  /**
   * Records a mutation of the enclosing [SurveyEditorDraft] that was initiated outside the Form
   * editor (for example switching save-to mode or creating/unlinking a linked dataset).
   */
  fun recordExternalSurveyMutation(before: SurveyEditorDraft, after: SurveyEditorDraft) =
    draftEditing.recordFormMutation(formKey, before, after)

  /** Clears the undo and redo stacks (used when draft changes are published or discarded). */
  fun clearUndoRedo() = draftEditing.clearFormUndoRedo(formKey)

  /** Cancels this ViewModel's coroutine scope when used outside a ViewModelStore. */
  fun close() = coroutineScope.cancel()

  companion object {
    /** Key used for the synthetic Form in a standalone [FormEditorViewModel]. */
    const val DEFAULT_STANDALONE_FORM_KEY = "standalone_form"
  }
}

/**
 * The five ViewModels that back one Form editor page, sharing state only through [draftEditing].
 */
class FormEditorViewModels(
  val editor: FormEditorViewModel,
  val questions: FormQuestionsViewModel,
  val choices: FormChoicesViewModel,
  val saveTo: FormSaveToViewModel,
  val preview: FormPreviewViewModel,
  val coroutineScope: CoroutineScope,
) {
  /** Stops all ViewModels in this Form editor group. */
  fun close() = coroutineScope.cancel()

  companion object {
    fun create(
      formKey: String,
      draftEditing: SurveyDraftEditingRepository,
      createDatasetForChoiceQuestion: ((questionIndex: Int, kind: DatasetKind) -> Unit)? = null,
      defaultNames: () -> EditorDefaultNames = { EditorDefaultNames.ENGLISH },
      clock: Clock = Clock.System,
      coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
    ): FormEditorViewModels {
      val editor =
        FormEditorViewModel(
          formKey = formKey,
          draftEditing = draftEditing,
          coroutineScope = coroutineScope,
        )
      return FormEditorViewModels(
        editor = editor,
        questions = FormQuestionsViewModel(formKey, draftEditing, defaultNames, coroutineScope),
        choices =
          FormChoicesViewModel(
            formKey,
            draftEditing,
            createDatasetForChoiceQuestion,
            coroutineScope,
          ),
        saveTo = FormSaveToViewModel(formKey, draftEditing, coroutineScope),
        preview = FormPreviewViewModel(formKey, draftEditing, clock, coroutineScope),
        coroutineScope = coroutineScope,
      )
    }

    /**
     * A standalone Form editor over its own copy of [initialForm] with a fixed dataset catalog, for
     * tests and standalone previews.
     */
    fun standalone(
      initialForm: EditorForm =
        EditorFormTemplates.blank(formId = FormIds.newFormId(), title = "Untitled form"),
      datasets: List<EditorDataset> = emptyList(),
      clock: Clock = Clock.System,
      coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
    ): FormEditorViewModels =
      create(
        formKey = FormEditorViewModel.DEFAULT_STANDALONE_FORM_KEY,
        draftEditing = StandaloneSurveyDraftEditingRepository(initialForm, datasets),
        clock = clock,
        coroutineScope = coroutineScope,
      )
  }
}
