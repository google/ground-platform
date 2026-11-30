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

import androidx.lifecycle.ViewModel
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorFormTemplates
import org.openforis.collectone.v2.app.domain.model.editor.FormIds
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.core.forms.ui.FormWizardController
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorMutation
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames

/**
 * ViewModel of the Form editor page for one Form of the survey being edited.
 *
 * The Form itself lives in the Survey editor's draft: it's read from `formFlow` and every edit goes
 * through `updateForm`, so the Survey editor sees it at once (and its linked datasets follow). The
 * survey's Map layers and Data tables, which the save-to logic targets, come from `datasetsFlow`.
 *
 * This class only assembles the editor and exposes it. The selection, the UI state, and the
 * undo/redo history are [FormEditorSession]'s; each group of user intents in [FormEditorActions] is
 * implemented by its own handler ([FormSelectionHandler], [FormSettingsHandler],
 * [FormQuestionHandler], [FormChoiceHandler], [FormSaveToHandler], [FormStatusRuleHandler],
 * [FormPreviewHandler], [FormConceptLinkHandler], [FormTemplateHandler]), which changes the Form
 * through that session ([FormDraftSession]).
 */
class FormEditorViewModel
private constructor(private val parts: FormEditorParts, coroutineScope: CoroutineScope) :
  ViewModel(coroutineScope),
  FormEditorActions,
  FormUndoRedoActions by parts.session,
  FormSelectionActions by parts.selection,
  FormSettingsActions by parts.settings,
  QuestionActions by parts.questions,
  SectionActions by parts.questions,
  ChoiceActions by parts.choices,
  SaveToActions by parts.saveTo,
  StatusRuleActions by parts.statusRules,
  PreviewActions by parts.preview,
  ConceptLinkActions by parts.conceptLinks,
  TemplateActions by parts.templates {

  constructor(
    formFlow: StateFlow<EditorForm>,
    datasetsFlow: StateFlow<List<EditorDataset>>,
    updateForm: (transform: (EditorForm) -> EditorForm) -> Unit,
    /**
     * The editor's `viewModelScope`. A Form editor owned by the Survey editor runs in a child of
     * the Survey editor's scope, so it stops with it; a standalone one gets its own.
     */
    coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
    /** The survey's dictionary; empty for the standalone editor. */
    libraryFlow: StateFlow<FormLibraryContext> = MutableStateFlow(FormLibraryContext()),
    /**
     * Adds a draft concept to the survey organization's dictionary; returns an error message, or
     * `null` when it was added.
     */
    addOrganizationConcept: (LibraryConcept) -> String? = {
      "This survey has no organization dictionary."
    },
    searchConcepts: SearchConceptsUseCase = SearchConceptsUseCase(),
    /**
     * Saves a Form as a template (form, title, description, to the global library); returns an
     * error message, or `null` when it was saved.
     */
    saveTemplate:
      (form: EditorForm, title: String, description: String, toGlobal: Boolean) -> String? =
      { _, _, _, _ ->
        "Templates can only be saved from a survey in an organization."
      },
    /** Key identifying this Form within its enclosing [SurveyEditorDraft]. */
    formKey: String = DEFAULT_STANDALONE_FORM_KEY,
    /**
     * Returns the current [SurveyEditorDraft] backing this Form editor, or `null` when running
     * standalone without an enclosing `SurveyEditorViewModel`.
     */
    currentSurveyDraft: (() -> SurveyEditorDraft)? = null,
    /**
     * Replaces the enclosing `SurveyEditorViewModel`'s working [SurveyEditorDraft] when a
     * [SurveyEditorMutation] is rewound or replayed, or `null` when running standalone.
     */
    applySurveyDraft: ((SurveyEditorDraft) -> Unit)? = null,
    /** Whether the enclosing survey is read-only (closed or archived). */
    isSurveyReadOnly: () -> Boolean = { false },
    /** Reactive read-only state from the enclosing survey editor, when embedded. */
    isReadOnlyFlow: StateFlow<Boolean> = MutableStateFlow(isSurveyReadOnly()),
    createDatasetForChoiceQuestionCallback: ((questionIndex: Int, kind: DatasetKind) -> Unit)? =
      null,
    /** Starting names of new questions, in the language the editor shows. */
    defaultNames: () -> EditorDefaultNames = { EditorDefaultNames.ENGLISH },
    /** The clock the preview runs on, so `today()` and date defaults show the real date. */
    clock: Clock = Clock.System,
    /** Whether the Form is a library template's; see [FormEditorUiState.isTemplate]. */
    isTemplate: Boolean = false,
    /**
     * The survey draft's working copy, which keeps this Form's selection, preview target, undo
     * history, and import matches for everything that reads or changes them; `null` for a
     * standalone editor.
     */
    draftEditing: SurveyDraftEditingRepository? = null,
  ) : this(
    FormEditorParts(
      session =
        FormEditorSession(
          formFlow = formFlow,
          datasetsFlow = datasetsFlow,
          updateForm = updateForm,
          coroutineScope = coroutineScope,
          libraryFlow = libraryFlow,
          survey =
            FormEditorSurveyLink(
              formKey = formKey,
              currentSurveyDraft = currentSurveyDraft,
              applySurveyDraft = applySurveyDraft,
              isSurveyReadOnly = isSurveyReadOnly,
              isReadOnlyFlow = isReadOnlyFlow,
              draftEditing = draftEditing,
            ),
          isTemplate = isTemplate,
        ),
      libraryFlow = libraryFlow,
      addOrganizationConcept = addOrganizationConcept,
      searchConcepts = searchConcepts,
      saveTemplate = saveTemplate,
      createDatasetForChoiceQuestion = createDatasetForChoiceQuestionCallback,
      defaultNames = defaultNames,
      clock = clock,
    ),
    coroutineScope,
  )

  val uiState: StateFlow<FormEditorUiState> = parts.session.uiStateFlow

  // Declared by both FormSelectionActions and SectionActions.
  override fun selectSection(sectionId: String?) = parts.selection.selectSection(sectionId)

  /**
   * Runner of the open preview, or `null` while it's closed or the Form can't be compiled. Kept
   * apart from [uiState] because it's mutable: it holds the answers entered in the preview.
   */
  val previewController: StateFlow<FormWizardController?> = parts.preview.previewController

  /**
   * Records a mutation of the enclosing [SurveyEditorDraft] that was initiated outside
   * [FormEditorViewModel] (for example switching [SaveToMode], creating/unlinking a linked dataset,
   * or creating a Form for a choice dataset from the Form editor).
   */
  fun recordExternalSurveyMutation(before: SurveyEditorDraft, after: SurveyEditorDraft) =
    parts.session.recordExternalSurveyMutation(before, after)

  /** Clears the undo and redo stacks (used when draft changes are published or discarded). */
  fun clearUndoRedo() = parts.session.clearUndoRedo()

  /** Follows a rename of dataset [oldId] so this Form keeps updating it. */
  fun renameTargetDataset(oldId: String, newId: String) =
    parts.saveTo.renameTargetDataset(oldId, newId)

  /**
   * Follows a rename of property [oldName] of dataset [datasetId] in lookup, mappings, and status
   * rules.
   */
  fun renameTargetProperty(datasetId: String, oldName: String, newName: String) =
    parts.saveTo.renameTargetProperty(datasetId, oldName, newName)

  companion object {
    /** Characters typed into a label before standard fields are suggested. */
    const val MIN_SUGGESTION_QUERY = 3

    /** Suggestions shown under the Label field. */
    const val MAX_SUGGESTIONS = 5

    /** Key used for the synthetic [SurveyEditorForm] in a standalone [FormEditorViewModel]. */
    const val DEFAULT_STANDALONE_FORM_KEY = "standalone_form"

    /**
     * A Form editor over its own copy of [initialForm] with a fixed dataset catalog, for the
     * standalone Form editor and tests. Edits stay in the returned ViewModel.
     */
    fun standalone(
      initialForm: EditorForm =
        EditorFormTemplates.blank(formId = FormIds.newFormId(), title = "Untitled form"),
      datasets: List<EditorDataset> = emptyList(),
      library: FormLibraryContext = FormLibraryContext(),
    ): FormEditorViewModel {
      val form = MutableStateFlow(initialForm)
      return FormEditorViewModel(
        formFlow = form,
        datasetsFlow = MutableStateFlow(datasets),
        updateForm = { transform -> form.update(transform) },
        libraryFlow = MutableStateFlow(library),
      )
    }

    /**
     * A Form editor over a copy of library template Form [initialForm], for an organization's
     * **Templates** tab. A template has no survey datasets, so [FormEditorUiState.isTemplate] hides
     * the survey-specific settings; questions link to the concepts of [library]. Edits stay in the
     * returned ViewModel until its host saves them.
     */
    fun forTemplate(
      initialForm: EditorForm,
      library: FormLibraryContext,
      coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
    ): FormEditorViewModel {
      val form = MutableStateFlow(initialForm)
      return FormEditorViewModel(
        formFlow = form,
        datasetsFlow = MutableStateFlow(emptyList()),
        updateForm = { transform -> form.update(transform) },
        coroutineScope = coroutineScope,
        libraryFlow = MutableStateFlow(library),
        isTemplate = true,
      )
    }
  }
}
