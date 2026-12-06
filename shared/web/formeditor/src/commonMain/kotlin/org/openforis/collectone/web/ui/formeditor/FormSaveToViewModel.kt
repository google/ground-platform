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
import kotlinx.coroutines.CoroutineScope
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorStatusBadge
import org.openforis.collectone.app.domain.model.editor.EditorStatusRule
import org.openforis.collectone.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.model.editor.addingRule
import org.openforis.collectone.app.domain.model.editor.defaultStatusRule
import org.openforis.collectone.app.domain.model.editor.movingRule
import org.openforis.collectone.app.domain.model.editor.withDataset
import org.openforis.collectone.app.domain.model.editor.withDefaultBadge
import org.openforis.collectone.app.domain.model.editor.withEnabled
import org.openforis.collectone.app.domain.model.editor.withRenamedTargetDataset
import org.openforis.collectone.app.domain.model.editor.withRenamedTargetProperty
import org.openforis.collectone.app.domain.model.editor.withRuleAt
import org.openforis.collectone.app.domain.model.editor.withSaveTo
import org.openforis.collectone.app.domain.model.editor.withStatus
import org.openforis.collectone.app.domain.model.editor.withoutRuleAt
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.model.editor.SaveToModeSwitch
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository

/**
 * ViewModel for configuring how a Form adds or updates dataset features and sets status markers on
 * them in [draftEditing].
 */
class FormSaveToViewModel(
  private val formKey: String,
  private val draftEditing: SurveyDraftEditingRepository,
  coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), SaveToActions, StatusRuleActions {

  private val currentForm
    get() = draftEditing.form(formKey)

  private val currentDatasets
    get() = draftEditing.datasetsForForm(formKey)

  private val saveTarget: EditorDataset?
    get() = SaveToRules.saveTarget(currentForm, currentDatasets)

  override fun setSaveToMode(mode: SaveToMode) {
    val form = currentForm
    if (form.saveTo.mode == mode) return
    val datasets = currentDatasets
    val updated = SaveToModeSwitch.saveToFor(form, datasets, mode)
    draftEditing.mutateForm(formKey) { it.withSaveTo(updated, datasets) }
  }

  override fun setTargetDataset(datasetId: String) {
    val form = currentForm
    val datasets = currentDatasets
    val target = datasets.firstOrNull { it.id == datasetId } ?: return
    if (form.saveTo.targetDatasetId == datasetId) return
    val updated = SaveToModeSwitch.defaultsFor(form, form.saveTo, target)
    draftEditing.mutateForm(formKey) { it.withSaveTo(updated, datasets) }
  }

  override fun setIdSource(source: EntityIdSource) {
    val form = currentForm
    if (form.saveTo.idSource == source) return
    val datasets = currentDatasets
    val updated = SaveToModeSwitch.withIdSource(form, saveTarget, source)
    draftEditing.mutateForm(formKey) { it.withSaveTo(updated, datasets) }
  }

  override fun setIdQuestion(questionKey: String) =
    draftEditing.mutateForm(formKey) {
      it.copy(saveTo = it.saveTo.copy(idQuestionKey = questionKey))
    }

  override fun setIdMatchProperty(property: String) =
    draftEditing.mutateForm(formKey) {
      it.copy(saveTo = it.saveTo.copy(idMatchProperty = property))
    }

  override fun setMapping(questionKey: String, property: String?) =
    draftEditing.mutateForm(formKey) {
      it.copy(saveTo = it.saveTo.withMapping(questionKey, property))
    }

  override fun setLabelQuestion(questionKey: String) {
    val linked = currentDatasets.firstOrNull { it.isLinkedToThisForm } ?: return
    val candidates =
      FormDatasetLinks.labelQuestions(
        currentForm,
        linked.properties.map { it.name },
        linked.keyProperty,
      )
    val question = candidates.firstOrNull { it.key == questionKey } ?: return
    draftEditing.mutateDraftForForm(formKey) { draft ->
      draft.withDataset(linked.key) { it.copy(labelProperty = question.name) }
    }
  }

  /** Follows a rename of dataset [oldId] so this Form keeps updating it. */
  fun renameTargetDataset(oldId: String, newId: String) =
    draftEditing.mutateForm(formKey) { it.withRenamedTargetDataset(oldId, newId) }

  /**
   * Follows a rename of property [oldName] of dataset [datasetId] in lookup, mappings, and status
   * rules.
   */
  fun renameTargetProperty(datasetId: String, oldName: String, newName: String) {
    val target = saveTarget
    draftEditing.mutateForm(formKey) {
      it.withRenamedTargetProperty(datasetId, oldName, newName, target)
    }
  }

  override fun setStatusEnabled(enabled: Boolean) =
    draftEditing.mutateForm(formKey) { form -> form.withStatus { it.withEnabled(enabled) } }

  override fun addStatusRule() {
    val newRule = currentForm.defaultStatusRule(currentDatasets)
    draftEditing.mutateForm(formKey) { form -> form.withStatus { it.addingRule(newRule) } }
  }

  override fun updateStatusRule(index: Int, transform: (EditorStatusRule) -> EditorStatusRule) =
    draftEditing.mutateForm(formKey) { form -> form.withStatus { it.withRuleAt(index, transform) } }

  override fun removeStatusRule(index: Int) =
    draftEditing.mutateForm(formKey) { form -> form.withStatus { it.withoutRuleAt(index) } }

  override fun moveStatusRule(index: Int, delta: Int) =
    draftEditing.mutateForm(formKey) { form -> form.withStatus { it.movingRule(index, delta) } }

  override fun updateDefaultStatusBadge(transform: (EditorStatusBadge) -> EditorStatusBadge) =
    draftEditing.mutateForm(formKey) { form ->
      form.withStatus { it.withDefaultBadge(transform) }
    }
}
