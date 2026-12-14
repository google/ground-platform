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
package org.openforis.collectone.web.ui.surveyeditor

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.model.editor.SurveyDraftForms
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.ui.text.EditorDefaultNames
import org.openforis.collectone.web.ui.text.loadEditorDefaultNames

/** Screen state for Survey-level Form catalog and Form-to-dataset linking actions. */
data class SurveyFormsUiState(
  val forms: List<SurveyEditorForm> = emptyList(),
  val datasets: List<EntityDataset> = emptyList(),
  val lifecycleState: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
)

/**
 * ViewModel for Survey-level Form catalog management (adding, deleting, reordering) and
 * Form-to-dataset linking over [draftEditing].
 */
class SurveyFormsViewModel(
  private val draftEditing: SurveyDraftEditingRepository,
  settingsRepository: SettingsRepository? = null,
  loadDefaultNames: suspend (String) -> EditorDefaultNames = ::loadEditorDefaultNames,
  private val coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), FormCatalogActions, FormDatasetLinkActions {

  private val defaultNames =
    observeDefaultNames(settingsRepository, loadDefaultNames)
      .stateIn(coroutineScope, SharingStarted.Eagerly, EditorDefaultNames.ENGLISH)

  val uiState: StateFlow<SurveyFormsUiState> =
    combine(
        draftEditing.activeSurvey,
        draftEditing.session.distinctUntilChanged { old, new ->
          old.copy(forms = new.forms) == new
        },
      ) { active, editing ->
        val draft = editing.draft(active)
        SurveyFormsUiState(
          forms = draft.forms,
          datasets = draft.datasets,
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

  /** Cancels this ViewModel's coroutine scope when used outside a ViewModelStore. */
  fun close() = coroutineScope.cancel()
}
