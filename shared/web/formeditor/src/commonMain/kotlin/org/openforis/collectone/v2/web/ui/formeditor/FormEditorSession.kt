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
package org.openforis.collectone.v2.web.ui.formeditor

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.exporter.toEditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SharingSettings
import org.openforis.collectone.v2.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorMutation
import org.openforis.collectone.v2.web.domain.model.editor.SurveyUndoRedoStack

/**
 * How a Form editor is tied to the Survey editor that owns its Form. A standalone Form editor has
 * no survey draft behind it ([currentSurveyDraft] and [applySurveyDraft] are `null`).
 */
internal class FormEditorSurveyLink(
  /** Key identifying this Form within its enclosing [SurveyEditorDraft]. */
  val formKey: String,
  /** Returns the current [SurveyEditorDraft] backing this Form editor. */
  val currentSurveyDraft: (() -> SurveyEditorDraft)?,
  /** Replaces the Survey editor's working [SurveyEditorDraft] on undo and redo. */
  val applySurveyDraft: ((SurveyEditorDraft) -> Unit)?,
  /** Whether the enclosing survey is read-only (closed or archived). */
  val isSurveyReadOnly: () -> Boolean,
  /** Reactive read-only state from the enclosing survey editor, when embedded. */
  val isReadOnlyFlow: StateFlow<Boolean>,
)

/**
 * The state of one Form editor and the one way to change its Form: the selection and panels
 * ([State]), the UI state derived from them, and the undo/redo history.
 *
 * The Form itself lives in the Survey editor's draft: it's read from [formFlow] and every edit goes
 * through [mutateForm], which applies it with [updateForm] and records it on [State.undoRedo] as a
 * [SurveyEditorMutation] of the enclosing [SurveyEditorDraft], so rewinding or replaying an edit
 * restores both the Form and any datasets or Forms mutated alongside it.
 */
internal class FormEditorSession(
  private val formFlow: StateFlow<EditorForm>,
  private val datasetsFlow: StateFlow<List<EditorDataset>>,
  private val updateForm: (transform: (EditorForm) -> EditorForm) -> Unit,
  coroutineScope: CoroutineScope,
  libraryFlow: StateFlow<FormLibraryContext>,
  private val survey: FormEditorSurveyLink,
  /** Whether the Form is a library template's; see [FormEditorUiState.isTemplate]. */
  val isTemplate: Boolean,
) : FormDraftSession, FormUndoRedoActions {
  /** Session (non-persisted) state of the Form editor. */
  data class State(
    val selectedKey: String?,
    val selectedSectionId: String? = null,
    val selectedLanguage: String? = null,
    val previewTarget: FormPreviewTarget = FormPreviewTarget.MOBILE,
    val isPreviewOpen: Boolean = false,
    val previewError: FormEditorMessage? = null,
    val previewSubmitted: Boolean = false,
    val isXmlViewerOpen: Boolean = false,
    val isAdvancedExpanded: Boolean = false,
    val sidePanelWidthDp: Float = FormEditorUiState.DEFAULT_SIDE_PANEL_WIDTH_DP,
    val undoRedo: SurveyUndoRedoStack = SurveyUndoRedoStack(),
    val conceptSuggestions: ConceptSuggestionsState? = null,
    val importMatches: List<ImportMatch> = emptyList(),
  )

  private val mutableState =
    MutableStateFlow(State(selectedKey = formFlow.value.questions.firstOrNull()?.key))

  /** The editor's own state, which only [update] replaces. */
  val state: StateFlow<State> = mutableState.asStateFlow()

  /** Replaces the editor's own state with [transform] of it. */
  fun update(transform: (State) -> State) = mutableState.update(transform)

  /** Guards against double-recording when [mutateForm], [undo], or [redo] invokes [updateForm]. */
  private var isRecordingSuppressed = false

  override val isReadOnly: Boolean
    get() = survey.isReadOnlyFlow.value || survey.isSurveyReadOnly()

  val uiStateFlow: StateFlow<FormEditorUiState> =
    combine(formFlow, datasetsFlow, state, libraryFlow, survey.isReadOnlyFlow) {
        form,
        datasets,
        session,
        library,
        readOnly ->
        val effectiveReadOnly = readOnly || survey.isSurveyReadOnly()
        FormEditorUiState(
          form = form,
          datasets = datasets,
          selectedKey = session.selectedKey,
          selectedSectionId = session.selectedSectionId,
          selectedLanguage = session.selectedLanguage,
          previewTarget = session.previewTarget,
          isPreviewOpen = session.isPreviewOpen,
          previewError = session.previewError,
          previewSubmitted = session.previewSubmitted,
          isXmlViewerOpen = session.isXmlViewerOpen,
          isAdvancedExpanded = session.isAdvancedExpanded,
          sidePanelWidthDp = session.sidePanelWidthDp,
          undoStack = session.undoRedo.undoStack,
          redoStack = session.undoRedo.redoStack,
          library = library,
          conceptSuggestions = if (effectiveReadOnly) null else session.conceptSuggestions,
          importMatches = if (effectiveReadOnly) emptyList() else session.importMatches,
          isReadOnly = effectiveReadOnly,
          isTemplate = isTemplate,
        )
      }
      .stateIn(
        coroutineScope,
        SharingStarted.Eagerly,
        FormEditorUiState(
          form = formFlow.value,
          datasets = datasetsFlow.value,
          selectedKey = state.value.selectedKey,
          selectedLanguage = state.value.selectedLanguage,
          undoStack = state.value.undoRedo.undoStack,
          redoStack = state.value.undoRedo.redoStack,
          library = libraryFlow.value,
          isReadOnly = isReadOnly,
          isTemplate = isTemplate,
        ),
      )

  override val uiState: FormEditorUiState
    get() = uiStateFlow.value

  override val form: EditorForm
    get() =
      survey.currentSurveyDraft?.invoke()?.forms?.firstOrNull { it.key == survey.formKey }?.form
        ?: formFlow.value

  override val observedForm: EditorForm
    get() = formFlow.value

  override val datasets: List<EditorDataset>
    get() =
      survey.currentSurveyDraft?.invoke()?.let { draft ->
        draft.datasets.map { it.toEditorDataset(survey.formKey, draft.forms) }
      } ?: datasetsFlow.value

  override val selectedKey: String?
    get() = state.value.selectedKey

  /**
   * The concept suggestions and import matches, as [FormConceptLinkHandler] reads and sets them.
   */
  val conceptLinkState: ConceptLinkState =
    object : ConceptLinkState {
      override var conceptSuggestions: ConceptSuggestionsState?
        get() = state.value.conceptSuggestions
        set(value) = mutableState.update { it.copy(conceptSuggestions = value) }

      override var importMatches: List<ImportMatch>
        get() = state.value.importMatches
        set(value) = mutableState.update { it.copy(importMatches = value) }
    }

  override fun selectSection(sectionId: String?) {
    mutableState.update { it.copy(selectedSectionId = sectionId, selectedKey = null) }
  }

  private fun standaloneSurveyDraft(currentForm: EditorForm = formFlow.value): SurveyEditorDraft =
    SurveyEditorDraft(
      details = SurveyDetails(surveyId = "standalone", title = currentForm.title, description = ""),
      sharing = SharingSettings(ownerEmail = ""),
      forms = listOf(SurveyEditorForm(key = survey.formKey, form = currentForm)),
    )

  private fun currentDraftSnapshot(): SurveyEditorDraft =
    survey.currentSurveyDraft?.invoke() ?: standaloneSurveyDraft()

  /**
   * Applies [transform] to this Form and records the resulting [SurveyEditorMutation] on
   * [State.undoRedo], clearing any redo history. A transform that changes nothing is ignored.
   */
  override fun mutateForm(
    selectAfter: (EditorForm) -> String?,
    transform: (EditorForm) -> EditorForm,
  ) {
    if (isReadOnly) return
    val formKey = survey.formKey
    val selectedBefore = state.value.selectedKey
    val beforeDraft = currentDraftSnapshot()
    val beforeForm = beforeDraft.forms.firstOrNull { it.key == formKey }?.form ?: formFlow.value
    val updatedForm = transform(beforeForm)
    if (updatedForm == beforeForm) return
    isRecordingSuppressed = true
    try {
      updateForm { updatedForm }
    } finally {
      isRecordingSuppressed = false
    }
    val afterDraft = survey.currentSurveyDraft?.invoke() ?: standaloneSurveyDraft(updatedForm)
    val afterForm = afterDraft.forms.firstOrNull { it.key == formKey }?.form ?: updatedForm
    val resolvedSelectedAfter = selectAfter(afterForm)?.takeIf { afterForm.indexOf(it) >= 0 }
    val mutation =
      SurveyEditorMutation.between(
        before = beforeDraft,
        after = afterDraft,
        formKey = formKey,
        selectedQuestionKeyBefore = selectedBefore,
        selectedQuestionKeyAfter = resolvedSelectedAfter,
      )
    mutableState.update { s ->
      s.copy(
        selectedKey = resolvedSelectedAfter,
        undoRedo = if (mutation != null) s.undoRedo.record(mutation) else s.undoRedo,
      )
    }
  }

  /**
   * Records a mutation of the enclosing [SurveyEditorDraft] that was initiated outside the Form
   * editor (for example switching [SaveToMode], creating/unlinking a linked dataset, or creating a
   * Form for a choice dataset from the Form editor).
   */
  fun recordExternalSurveyMutation(before: SurveyEditorDraft, after: SurveyEditorDraft) {
    if (isRecordingSuppressed || isReadOnly) return
    val formKey = survey.formKey
    val formBefore = before.forms.firstOrNull { it.key == formKey }?.form ?: form
    val formAfter = after.forms.firstOrNull { it.key == formKey }?.form ?: form
    val selectedBefore = state.value.selectedKey?.takeIf { formBefore.indexOf(it) >= 0 }
    val selectedAfter = state.value.selectedKey?.takeIf { formAfter.indexOf(it) >= 0 }
    val mutation =
      SurveyEditorMutation.between(
        before = before,
        after = after,
        formKey = formKey,
        selectedQuestionKeyBefore = selectedBefore,
        selectedQuestionKeyAfter = selectedAfter,
      ) ?: return
    mutableState.update {
      it.copy(selectedKey = selectedAfter, undoRedo = it.undoRedo.record(mutation))
    }
  }

  /** Clears the undo and redo stacks (used when draft changes are published or discarded). */
  fun clearUndoRedo() {
    mutableState.update { it.copy(undoRedo = it.undoRedo.clear()) }
  }

  override fun undo() = rewind(toUndo = true)

  override fun redo() = rewind(toUndo = false)

  /**
   * Undoes ([toUndo]) or redoes the last edit: puts back the whole survey draft it was recorded
   * against (so datasets and other Forms changed with it follow) and restores the selection from
   * before (undo) or after (redo) that edit. Open concept suggestions are dropped, since they may
   * refer to a question that no longer exists.
   */
  private fun rewind(toUndo: Boolean) {
    if (isReadOnly) return
    val currentDraft = currentDraftSnapshot()
    val stack = state.value.undoRedo
    val transition = (if (toUndo) stack.undo(currentDraft) else stack.redo(currentDraft)) ?: return
    val targetForm = transition.draft.forms.firstOrNull { it.key == survey.formKey }?.form
    isRecordingSuppressed = true
    try {
      if (survey.applySurveyDraft != null) {
        survey.applySurveyDraft.invoke(transition.draft)
      } else if (targetForm != null) {
        updateForm { targetForm }
      }
    } finally {
      isRecordingSuppressed = false
    }
    val formAfter = targetForm ?: form
    val selection =
      if (toUndo) transition.mutation.selectedQuestionKeyBefore
      else transition.mutation.selectedQuestionKeyAfter
    mutableState.update {
      it.copy(
        selectedKey = selection?.takeIf { key -> formAfter.indexOf(key) >= 0 },
        undoRedo = transition.stack,
        conceptSuggestions = null,
      )
    }
  }
}
