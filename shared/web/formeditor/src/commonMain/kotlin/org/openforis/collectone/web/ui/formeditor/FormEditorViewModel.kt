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
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorFormTemplates
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.FormIds
import org.openforis.collectone.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.app.domain.model.editor.QuestionKeyAllocator
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.structure.withTemplateUpdate
import org.openforis.collectone.app.domain.model.editor.withAvailability
import org.openforis.collectone.app.domain.model.editor.withCtaLabelIn
import org.openforis.collectone.app.domain.model.editor.withOpenInGoogleEarth
import org.openforis.collectone.app.domain.model.editor.withTitleIn
import org.openforis.collectone.app.domain.model.library.LibraryConcept
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.model.editor.FormEditingState
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.web.ui.text.EditorDefaultNames

/**
 * ViewModel for the Form editor's shell: selection, preview target, language, panels, Form-level
 * settings, undo/redo, and saving or updating library templates over [draftEditing].
 */
class FormEditorViewModel(
  private val formKey: String = DEFAULT_STANDALONE_FORM_KEY,
  private val draftEditing: SurveyDraftEditingRepository,
  private val libraryFlow: StateFlow<FormLibraryContext> = MutableStateFlow(FormLibraryContext()),
  private val saveTemplate:
    (form: EditorForm, title: String, description: String, toGlobal: Boolean) -> String? =
    { _, _, _, _ ->
      "Templates can only be saved from a survey in an organization."
    },
  private val isTemplate: Boolean = false,
  coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) :
  ViewModel(coroutineScope),
  FormUndoRedoActions,
  FormSelectionActions,
  FormSettingsActions,
  TemplateActions {

  private data class PanelsState(
    val isXmlViewerOpen: Boolean = false,
    val isAdvancedExpanded: Boolean = false,
    val sidePanelWidthDp: Float = FormEditorUiState.DEFAULT_SIDE_PANEL_WIDTH_DP,
  )

  private val panels = MutableStateFlow(PanelsState())
  private val keys = QuestionKeyAllocator(nextId = draftEditing.form(formKey).questions.size + 1)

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
    combine(
        draftEditing.activeSurvey,
        draftEditing.session,
        panels,
        libraryFlow,
      ) { active, session, panelState, library ->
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
          selectedSectionId = editing.selectedSectionId,
          selectedLanguage = editing.selectedLanguage,
          previewTarget = editing.previewTarget,
          isXmlViewerOpen = panelState.isXmlViewerOpen,
          isAdvancedExpanded = panelState.isAdvancedExpanded,
          sidePanelWidthDp = panelState.sidePanelWidthDp,
          undoStack = editing.undoRedo.undoStack,
          redoStack = editing.undoRedo.redoStack,
          library = library,
          isReadOnly = readOnly,
          isTemplate = isTemplate,
        )
      }
      .stateIn(
        coroutineScope,
        SharingStarted.Eagerly,
        FormEditorUiState(
          form = draftEditing.form(formKey),
          datasets = draftEditing.datasetsForForm(formKey),
          selectedKey = draftEditing.formEditing(formKey).selectedKey,
          selectedLanguage = draftEditing.formEditing(formKey).selectedLanguage,
          undoStack = draftEditing.formEditing(formKey).undoRedo.undoStack,
          redoStack = draftEditing.formEditing(formKey).undoRedo.redoStack,
          library = libraryFlow.value,
          isReadOnly = draftEditing.isReadOnly,
          isTemplate = isTemplate,
        ),
      )

  // --- Selection & panels ---

  override fun select(key: String?) {
    draftEditing.updateFormEditing(formKey) {
      it.copy(
        selectedKey = key?.takeIf { k -> draftEditing.form(formKey).indexOf(k) >= 0 },
        selectedSectionId = null,
      )
    }
  }

  override fun selectForm() {
    draftEditing.updateFormEditing(formKey) {
      it.copy(selectedKey = null, selectedSectionId = null)
    }
  }

  override fun selectSection(sectionId: String?) {
    draftEditing.updateFormEditing(formKey) {
      it.copy(selectedSectionId = sectionId, selectedKey = null)
    }
  }

  override fun selectFormSettings() = selectForm()

  override fun selectPreviewTarget(target: FormPreviewTarget) {
    draftEditing.updateFormEditing(formKey) { it.copy(previewTarget = target) }
  }

  override fun selectLanguage(language: String) {
    val trimmed = language.trim()
    draftEditing.updateFormEditing(formKey) { it.copy(selectedLanguage = trimmed.ifEmpty { null }) }
  }

  override fun setXmlViewerOpen(open: Boolean) {
    panels.update { it.copy(isXmlViewerOpen = open) }
  }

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

  // Like question labels, the title and button label are edited in the language picked in the
  // toolbar: the default language edits the text itself, any other language its translation.
  override fun updateTitle(title: String) {
    val library = libraryFlow.value
    val activeLang = draftEditing.activeLanguage(formKey, library)
    val defaultLang = draftEditing.defaultLanguage(library)
    draftEditing.mutateForm(formKey) { it.withTitleIn(activeLang, defaultLang, title) }
  }

  override fun updateCtaLabel(ctaLabel: String) {
    val library = libraryFlow.value
    val activeLang = draftEditing.activeLanguage(formKey, library)
    val defaultLang = draftEditing.defaultLanguage(library)
    draftEditing.mutateForm(formKey) { it.withCtaLabelIn(activeLang, defaultLang, ctaLabel) }
  }

  override fun updateAvailability(availability: FormAvailability) =
    draftEditing.mutateForm(formKey) {
      it.withAvailability(availability, draftEditing.datasetsForForm(formKey), isTemplate)
    }

  override fun updateOpenInGoogleEarth(enabled: Boolean) =
    draftEditing.mutateForm(formKey) {
      it.withOpenInGoogleEarth(enabled, draftEditing.datasetsForForm(formKey), isTemplate)
    }

  override fun enableOnPreviewTarget() {
    val form = draftEditing.form(formKey)
    updateAvailability(
      when (draftEditing.formEditing(formKey).previewTarget) {
        FormPreviewTarget.MOBILE -> form.availability.withMobile(true)
        FormPreviewTarget.WEB -> form.availability.withWeb(true)
      }
    )
  }

  // --- Undo / Redo ---

  override fun undo() = rewind(toUndo = true)

  override fun redo() = rewind(toUndo = false)

  private fun rewind(toUndo: Boolean) {
    if (draftEditing.isReadOnly) return
    val currentDraft = draftEditing.draft
    val stack = draftEditing.formEditing(formKey).undoRedo
    val transition = (if (toUndo) stack.undo(currentDraft) else stack.redo(currentDraft)) ?: return
    draftEditing.restoreDraft(transition.draft)
    val formAfter =
      transition.draft.forms.firstOrNull { it.key == formKey }?.form ?: draftEditing.form(formKey)
    val selection =
      if (toUndo) transition.mutation.selectedQuestionKeyBefore
      else transition.mutation.selectedQuestionKeyAfter
    draftEditing.updateFormEditing(formKey) {
      it.copy(
        selectedKey = selection?.takeIf { key -> formAfter.indexOf(key) >= 0 },
        undoRedo = transition.stack,
      )
    }
  }

  /**
   * Records a mutation of the enclosing [SurveyEditorDraft] that was initiated outside the Form
   * editor (for example switching save-to mode or creating/unlinking a linked dataset).
   */
  fun recordExternalSurveyMutation(before: SurveyEditorDraft, after: SurveyEditorDraft) =
    draftEditing.recordExternalFormMutation(formKey, before, after)

  /** Clears the undo and redo stacks (used when draft changes are published or discarded). */
  fun clearUndoRedo() =
    draftEditing.updateFormEditing(formKey) { it.copy(undoRedo = it.undoRedo.clear()) }

  // --- Templates ---

  override fun saveAsTemplate(title: String, description: String, toGlobal: Boolean): String? =
    saveTemplate(draftEditing.form(formKey), title, description, toGlobal)

  override fun applyTemplateUpdate(
    addedQuestions: List<EditorQuestion>,
    removedQuestionKeys: Set<String>,
  ) {
    if (addedQuestions.isEmpty() && removedQuestionKeys.isEmpty()) return
    val diff = uiState.value.templateUpdateDiff
    draftEditing.mutateForm(formKey) {
      it.withTemplateUpdate(
        addedQuestions = addedQuestions,
        removedQuestionKeys = removedQuestionKeys,
        keys = keys,
        templateId = diff?.templateId,
        templateVersion = diff?.templateVersion,
      )
    }
  }

  companion object {
    /** Characters typed into a label before standard fields are suggested. */
    const val MIN_SUGGESTION_QUERY = 3

    /** Suggestions shown under the Label field. */
    const val MAX_SUGGESTIONS = 5

    /** Key used for the synthetic Form in a standalone [FormEditorViewModel]. */
    const val DEFAULT_STANDALONE_FORM_KEY = "standalone_form"
  }
}

/** The six ViewModels that back one Form editor page, sharing state only through [draftEditing]. */
class FormEditorViewModels(
  val editor: FormEditorViewModel,
  val questions: FormQuestionsViewModel,
  val choices: FormChoicesViewModel,
  val saveTo: FormSaveToViewModel,
  val preview: FormPreviewViewModel,
  val conceptLinks: FormConceptLinkViewModel,
  val coroutineScope: CoroutineScope,
) {
  /** Stops all ViewModels in this Form editor group. */
  fun close() = coroutineScope.cancel()

  companion object {
    fun create(
      formKey: String,
      draftEditing: SurveyDraftEditingRepository,
      libraryFlow: StateFlow<FormLibraryContext> = MutableStateFlow(FormLibraryContext()),
      addOrganizationConcept: (LibraryConcept) -> String? = {
        "This survey has no organization dictionary."
      },
      searchConcepts: SearchConceptsUseCase = SearchConceptsUseCase(),
      saveTemplate:
        (form: EditorForm, title: String, description: String, toGlobal: Boolean) -> String? =
        { _, _, _, _ ->
          "Templates can only be saved from a survey in an organization."
        },
      createDatasetForChoiceQuestion: ((questionIndex: Int, kind: DatasetKind) -> Unit)? = null,
      defaultNames: () -> EditorDefaultNames = { EditorDefaultNames.ENGLISH },
      clock: Clock = Clock.System,
      isTemplate: Boolean = false,
      coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
    ): FormEditorViewModels {
      val editor =
        FormEditorViewModel(
          formKey = formKey,
          draftEditing = draftEditing,
          libraryFlow = libraryFlow,
          saveTemplate = saveTemplate,
          isTemplate = isTemplate,
          coroutineScope = coroutineScope,
        )
      return FormEditorViewModels(
        editor = editor,
        questions =
          FormQuestionsViewModel(formKey, draftEditing, libraryFlow, defaultNames, coroutineScope),
        choices =
          FormChoicesViewModel(
            formKey,
            draftEditing,
            libraryFlow,
            createDatasetForChoiceQuestion,
            coroutineScope,
          ),
        saveTo = FormSaveToViewModel(formKey, draftEditing, coroutineScope),
        preview = FormPreviewViewModel(formKey, draftEditing, libraryFlow, clock, coroutineScope),
        conceptLinks =
          FormConceptLinkViewModel(
            formKey,
            draftEditing,
            libraryFlow,
            searchConcepts,
            addOrganizationConcept,
            coroutineScope,
          ),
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
      library: FormLibraryContext = FormLibraryContext(),
      clock: Clock = Clock.System,
      coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
    ): FormEditorViewModels =
      create(
        formKey = FormEditorViewModel.DEFAULT_STANDALONE_FORM_KEY,
        draftEditing = StandaloneSurveyDraftEditingRepository(initialForm, datasets),
        libraryFlow = MutableStateFlow(library),
        clock = clock,
        coroutineScope = coroutineScope,
      )

    /**
     * A Form editor over a copy of library template Form [initialForm], for an organization's
     * **Templates** tab.
     */
    fun forTemplate(
      initialForm: EditorForm,
      library: FormLibraryContext,
      coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
    ): FormEditorViewModels =
      create(
        formKey = FormEditorViewModel.DEFAULT_STANDALONE_FORM_KEY,
        draftEditing = StandaloneSurveyDraftEditingRepository(initialForm),
        libraryFlow = MutableStateFlow(library),
        isTemplate = true,
        coroutineScope = coroutineScope,
      )
  }
}
