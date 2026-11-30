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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.app.domain.model.editor.SurveyFormTemplates
import org.openforis.collectone.v2.app.domain.model.editor.withPurpose
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.domain.model.editor.FormEditingState
import org.openforis.collectone.v2.web.domain.model.editor.ImportMatch
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftForms
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.usecase.ImportFormIntoDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.v2.web.domain.usecase.SuggestImportConceptMatchesUseCase
import org.openforis.collectone.v2.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames
import org.openforis.collectone.v2.web.ui.text.loadEditorDefaultNames

/** Screen state for Survey-level Form catalog and Form-to-dataset linking actions. */
data class SurveyFormsUiState(
  val forms: List<SurveyEditorForm> = emptyList(),
  val datasets: List<EntityDataset> = emptyList(),
  val library: FormLibraryContext = FormLibraryContext(),
  val lifecycleState: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
) {
  val isReadOnly: Boolean
    get() =
      lifecycleState == SurveyLifecycleState.CLOSED ||
        lifecycleState == SurveyLifecycleState.ARCHIVED

  val mapLayers: List<EntityDataset>
    get() = datasets.filter { it.kind == DatasetKind.MAP_LAYER }

  val dataTables: List<EntityDataset>
    get() = datasets.filter { it.kind == DatasetKind.DATA_TABLE }
}

/**
 * ViewModel for Survey-level Form catalog management (adding, importing, deleting, reordering) and
 * Form-to-dataset linking over [draftEditing].
 */
class SurveyFormsViewModel(
  private val draftEditing: SurveyDraftEditingRepository,
  organizationRepository: OrganizationRepository,
  authRepository: AuthRepository,
  libraryRepository: LibraryRepository? = null,
  settingsRepository: SettingsRepository? = null,
  loadDefaultNames: suspend (String) -> EditorDefaultNames = ::loadEditorDefaultNames,
  canManageLibrary: Boolean = false,
  private val importFormIntoDraft: ImportFormIntoDraftUseCase = ImportFormIntoDraftUseCase(),
  private val suggestImportConceptMatches: SuggestImportConceptMatchesUseCase =
    SuggestImportConceptMatchesUseCase(SearchConceptsUseCase()),
  coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), FormCatalogActions, FormDatasetLinkActions {

  private val resolveLibraryUseCase = ResolveLibraryUseCase()
  private val defaultNames =
    observeDefaultNames(settingsRepository, loadDefaultNames)
      .stateIn(coroutineScope, SharingStarted.Eagerly, EditorDefaultNames.ENGLISH)

  val uiState: StateFlow<SurveyFormsUiState> =
    combine(
        draftEditing.activeSurvey,
        draftEditing.session.distinctUntilChanged { old, new ->
          old.copy(forms = new.forms) == new
        },
        organizationRepository.observeOrganizations(),
        authRepository.observeSession(),
        libraryRepository?.observeLibraries() ?: flowOf(emptyMap()),
      ) { active, editing, orgs, auth, libraries ->
        val draft = editing.draft(active)
        val libraryContext =
          resolveLibraryContextFor(
            details = draft.details,
            organizations = orgs,
            email = auth.profile.email,
            libraries = libraries,
            resolveLibraryUseCase = resolveLibraryUseCase,
            canManageLibrary = canManageLibrary,
          )
        SurveyFormsUiState(
          forms = draft.forms,
          datasets = draft.datasets,
          library = libraryContext,
          lifecycleState = active.survey?.state ?: SurveyLifecycleState.PUBLISHED,
        )
      }
      .stateIn(coroutineScope, SharingStarted.Eagerly, SurveyFormsUiState())

  override fun addForm() {
    val names = defaultNames.value
    draftEditing.editWith(names) {
      val (updated, formKey) = SurveyDraftForms.addBlank(toDraft(), names.form)
      setDraft(updated)
      section = SurveyEditorSection.Form(formKey)
    }
  }

  override fun addFormFromTemplate(templateId: String, openDataset: Boolean): String? {
    val template = uiState.value.library.library.formTemplate(templateId) ?: return null
    var formKey: String? = null
    draftEditing.editWith(defaultNames.value) {
      val (updated, key) = SurveyFormTemplates.addTemplate(toDraft(), template)
      forms = updated.forms
      datasets = updated.datasets
      nextId = updated.nextKeyId
      val linkedDataset = datasets.firstOrNull { it.linkedFormKey == key }
      section =
        if (openDataset && linkedDataset != null) SurveyEditorSection.Dataset(linkedDataset.key)
        else SurveyEditorSection.Form(key)
      formKey = key
    }
    return formKey
  }

  override fun addFormsForPurpose(
    packId: String,
    starterTemplateId: String,
    programIds: List<String>,
  ): String? {
    val library = uiState.value.library.library
    val pack = library.purposePack(packId) ?: return null
    val starter = pack.starterTemplate(starterTemplateId)
    val templates = starter.formTemplateIds.mapNotNull(library::formTemplate)
    if (templates.isEmpty()) return null
    var firstKey: String? = null
    draftEditing.editWith(defaultNames.value) {
      val (updated, key) = SurveyDraftForms.addFromTemplates(toDraft(), templates)
      setDraft(updated)
      firstKey = key
      key?.let { section = SurveyEditorSection.Form(it) }
      details = details.withPurpose(packId, programIds)
    }
    return firstKey
  }

  override fun importForm(imported: ImportedForm): String {
    var formKey = ""
    val context = uiState.value.library
    val library = context.library
    draftEditing.editWith(defaultNames.value) {
      val (updated, key) = importFormIntoDraft(toDraft(), imported) { library.concept(it) != null }
      setDraft(updated)
      formKey = key
      section = SurveyEditorSection.Form(key)
    }
    if (formKey.isNotEmpty()) {
      val form = draftEditing.draft.forms.firstOrNull { it.key == formKey }?.form
      val matches =
        form
          ?.let {
            suggestImportConceptMatches(
                questions = it.questions,
                concepts = library.concepts,
                organizationId = library.organizationId,
                boostedConceptIds = context.purposeConceptIds,
              )
              .map { match ->
                ImportMatch(
                  questionKey = match.question.key,
                  questionLabel = match.question.label,
                  concept = match.concept,
                  sourceLabel = context.sourceLabel(match.concept),
                  isStrong = match.isStrong,
                )
              }
          }
          .orEmpty()
      if (matches.isNotEmpty()) {
        draftEditing.update { session ->
          val current = session.forms[formKey] ?: FormEditingState()
          session.copy(forms = session.forms + (formKey to current.copy(importMatches = matches)))
        }
      }
    }
    return formKey
  }

  override fun deleteForm(key: String) =
    draftEditing.editWith(defaultNames.value) {
      val index = forms.indexOfFirst { it.key == key }
      if (index < 0) return@editWith
      setDraft(SurveyDraftForms.delete(toDraft(), key))
      section =
        forms.getOrNull(index.coerceAtMost(forms.lastIndex))?.let {
          SurveyEditorSection.Form(it.key)
        } ?: SurveyEditorSection.Details
    }

  override fun moveForm(key: String, toIndex: Int) =
    draftEditing.editWith(defaultNames.value) {
      setDraft(SurveyDraftForms.move(toDraft(), key, toIndex))
    }

  override fun createDatasetForForm(formKey: String, kind: DatasetKind?, open: Boolean) =
    draftEditing.editForFormWith(formKey, defaultNames.value) {
      createDatasetForForm(formKey, kind, open)
    }

  override fun createDatasetForChoiceQuestion(
    formKey: String,
    questionIndex: Int,
    kind: DatasetKind,
  ) =
    draftEditing.editForFormWith(formKey, defaultNames.value) {
      createDatasetForChoiceQuestion(formKey, questionIndex, kind)
    }

  override fun createDatasetForChoiceQuestion(questionIndex: Int, kind: DatasetKind) {
    val currentFormKey =
      (draftEditing.session.value.section as? SurveyEditorSection.Form)?.key
        ?: draftEditing.draft.forms.firstOrNull()?.key
        ?: return
    createDatasetForChoiceQuestion(currentFormKey, questionIndex, kind)
  }

  override fun createFormForDataset(datasetKey: String, open: Boolean) {
    val activeFormKey =
      if (!open) (draftEditing.session.value.section as? SurveyEditorSection.Form)?.key else null
    val block: SurveyDraftEdits.() -> Unit = {
      SurveyDraftForms.addForDataset(toDraft(), datasetKey)?.let { (updated, formKey) ->
        setDraft(updated)
        if (open) section = SurveyEditorSection.Form(formKey)
      }
    }
    if (activeFormKey != null) {
      draftEditing.editForFormWith(activeFormKey, defaultNames.value, block)
    } else {
      draftEditing.editWith(defaultNames.value, block)
    }
  }

  override fun setFormSaveToMode(formKey: String, mode: SaveToMode) {
    if (draftEditing.draft.forms.none { it.key == formKey }) return
    val names = defaultNames.value
    draftEditing.editForFormWith(formKey, names) {
      setDraft(SurveyDraftForms.withSaveToMode(toDraft(), formKey, mode, names::dataset))
    }
  }

  override fun unlinkDataset(datasetKey: String) {
    val targetFormKey =
      draftEditing.draft.datasets.firstOrNull { it.key == datasetKey }?.linkedFormKey
        ?: (draftEditing.session.value.section as? SurveyEditorSection.Form)?.key
    if (targetFormKey != null) {
      draftEditing.editForFormWith(targetFormKey, defaultNames.value) {
        updateDataset(datasetKey) { it.copy(linkedFormKey = null) }
      }
    } else {
      draftEditing.editWith(defaultNames.value) {
        updateDataset(datasetKey) { it.copy(linkedFormKey = null) }
      }
    }
  }
}
