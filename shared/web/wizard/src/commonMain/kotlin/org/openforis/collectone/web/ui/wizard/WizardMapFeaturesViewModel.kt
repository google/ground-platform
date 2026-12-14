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
package org.openforis.collectone.web.ui.wizard

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.withDataset
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.data.repository.WizardDraftSeeder
import org.openforis.collectone.web.data.repository.WizardSessionRepository
import org.openforis.collectone.web.domain.model.editor.MapLayerImportPlan
import org.openforis.collectone.web.domain.model.editor.SurveyDraftDatasets
import org.openforis.collectone.web.domain.model.editor.SurveyEditorMutation
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.ui.text.EditorDefaultNames

/** Step 4 (Map features) ViewModel: primary layer source and geometry type. */
class WizardMapFeaturesViewModel
internal constructor(
  private val wizardSession: WizardSessionRepository,
  private val seeder: WizardDraftSeeder,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), WizardMapFeaturesActions {
  private val session
    get() = wizardSession.session

  private fun updateDataset(key: String, transform: (EntityDataset) -> EntityDataset) {
    wizardSession.editDraft { it.withDataset(key, transform) }
  }

  override fun selectMapFeatureSource(source: WizardMapFeatureSource) {
    val purposeIds = wizardSession.draft.details.purposeIds
    val nextMode = SurveyWizardRules.defaultCollectionMode(purposeIds)
    wizardSession.update {
      it.copy(
        mapFeatures =
          it.mapFeatures.copy(mapFeatureSource = source, isMapFeatureSourceOverridden = true),
        purpose = it.purpose.copy(collectionMode = nextMode),
      )
    }
    val draft = wizardSession.draft
    val primaryLayer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER }
    if (source == WizardMapFeatureSource.FIELD_FREEFORM && primaryLayer != null) {
      updateDataset(primaryLayer.key) { it.copy(fieldCreationEnabled = true) }
    }
    if (wizardSession.draft.datasets.any { it.kind == DatasetKind.MAP_LAYER }) {
      seeder.ensurePrimaryLayerAndForm()
    }
  }

  override fun updatePrimaryLayerDisplayName(name: String) {
    val primary =
      wizardSession.draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    updateDataset(primary.key) { it.copy(displayName = name) }
  }

  override fun updatePrimaryLayerGeometryType(kind: GeometryType) {
    seeder.updatePrimaryLayerGeometryType(kind)
  }

  override fun updatePrimaryLayerFieldCreation(enabled: Boolean) {
    val primary =
      wizardSession.draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    updateDataset(primary.key) { it.copy(fieldCreationEnabled = enabled) }
  }

  override fun confirmEudrPlotsUnderFourHa(confirmed: Boolean) {
    wizardSession.update {
      it.copy(mapFeatures = it.mapFeatures.copy(isEudrPlotsUnderFourHaConfirmed = confirmed))
    }
    if (
      !confirmed &&
        SurveyWizardRules.requiresEudrPolygonGuardrail(
          wizardSession.draft.details.purposeIds,
          seeder.starterTemplateIds(
            wizardSession.draft.details.purposeIds,
            session.value.purpose.starterTemplateId,
          ),
        )
    ) {
      updatePrimaryLayerGeometryType(GeometryType.POLYGON)
    }
  }

  override fun importPrimaryMapLayer(plan: MapLayerImportPlan) {
    val draft = wizardSession.draft
    val existingEmpty =
      draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER && it.rows.isEmpty() }
    var importedKey = ""
    wizardSession.editDraftWithSection { before ->
      val (updated, key) = SurveyDraftDatasets.importMapLayer(before.draft, plan)
      importedKey = key
      before.copy(draft = updated, section = SurveyEditorSection.Dataset(key))
    }
    if (existingEmpty != null && existingEmpty.key != importedKey) {
      wizardSession.editDraft { SurveyDraftDatasets.delete(it, existingEmpty.key) }
    }
    wizardSession.update {
      it.copy(
        mapFeatures = it.mapFeatures.copy(mapFeatureSource = WizardMapFeatureSource.IMPORT_FILE)
      )
    }
  }

  override fun createDatasetForChoiceQuestion(questionIndex: Int, kind: DatasetKind) {
    val formKey =
      (wizardSession.draftEditing.session.value.section as? SurveyEditorSection.Form)?.key
        ?: wizardSession.draft.forms.firstOrNull()?.key
        ?: return
    val names = EditorDefaultNames.ENGLISH
    val before = wizardSession.draft
    wizardSession.editDraft {
      SurveyDraftDatasets.createForChoiceQuestion(
        it,
        formKey,
        questionIndex,
        kind,
        names.dataset(kind),
      )
    }
    val after = wizardSession.draft
    val mutation = SurveyEditorMutation.between(before, after, formKey) ?: return
    wizardSession.draftEditing.update { s ->
      val current = s.forms[formKey] ?: return@update s
      s.copy(
        forms = s.forms + (formKey to current.copy(undoRedo = current.undoRedo.record(mutation)))
      )
    }
  }
}
