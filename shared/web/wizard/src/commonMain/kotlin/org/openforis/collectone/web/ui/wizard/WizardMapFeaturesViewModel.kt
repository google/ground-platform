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
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.SubPlotMode
import org.openforis.collectone.app.domain.model.editor.plotreview.PlotReviewOptions
import org.openforis.collectone.app.domain.model.editor.plotreview.PlotReviewWorkflow
import org.openforis.collectone.app.domain.model.editor.withDataset
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.data.repository.WizardDraftSeeder
import org.openforis.collectone.web.data.repository.WizardSessionRepository
import org.openforis.collectone.web.domain.model.editor.MapLayerImportPlan
import org.openforis.collectone.web.domain.model.editor.SamplePlotLayers
import org.openforis.collectone.web.domain.model.editor.SurveyDraftDatasets
import org.openforis.collectone.web.domain.model.editor.SurveyEditorMutation
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.ui.text.EditorDefaultNames

/**
 * Step 4 (Map features) ViewModel: primary layer source, geometry type, sample plots, and field
 * review.
 */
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

  override fun setPlotFieldValidation(enabled: Boolean) {
    val draft = wizardSession.draft
    val layer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    if (enabled) {
      val options = PlotReviewWorkflow.setup(draft, layer.key).options
      seeder.applyPlotReview(options.copy(fieldValidation = true))
    } else {
      val effectiveMode = session.value.effectiveCollectionMode(draft.details.purposeIds)
      wizardSession.replaceWorkingDraft({ seeder.removePlotReview(it, layer.key, effectiveMode) })
      seeder.ensurePrimaryLayerAndForm()
    }
  }

  override fun updatePlotFieldValidation(options: PlotReviewOptions) {
    if (options.fieldValidation) seeder.applyPlotReview(options) else setPlotFieldValidation(false)
  }

  private fun addSamplePlotsLayer(defaultSubPlot: SubPlotMode) {
    var addedKey = ""
    wizardSession.editDraftWithSection { before ->
      val (updated, layerKey) = SamplePlotLayers.newLayer(before.draft)
      addedKey = layerKey
      before.copy(draft = updated, section = SurveyEditorSection.Dataset(layerKey))
    }
    if (defaultSubPlot == SampleDesignConfig().subPlot || addedKey.isEmpty()) return
    updateDataset(addedKey) { layer -> WizardDraftEdits.withSubPlotMode(layer, defaultSubPlot) }
  }

  override fun selectMapFeatureSource(source: WizardMapFeatureSource) {
    val purposeIds = wizardSession.draft.details.purposeIds
    val nextMode = SurveyWizardRules.defaultCollectionMode(purposeIds, source)
    wizardSession.update {
      it.copy(
        mapFeatures =
          it.mapFeatures.copy(mapFeatureSource = source, isMapFeatureSourceOverridden = true),
        purpose = it.purpose.copy(collectionMode = nextMode),
      )
    }
    val draft = wizardSession.draft
    val primaryLayer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER }
    when (source) {
      WizardMapFeatureSource.SAMPLE_PLOTS -> {
        val defaultSubPlot = SurveyWizardRules.defaultSubPlotMode(purposeIds)
        if (primaryLayer == null) {
          addSamplePlotsLayer(defaultSubPlot)
        } else if (!primaryLayer.isGenerated) {
          updateDataset(primaryLayer.key) { layer ->
            WizardDraftEdits.asSamplePlotsLayer(layer, defaultSubPlot)
          }
        }
      }
      WizardMapFeatureSource.FIELD_FREEFORM -> {
        if (primaryLayer != null && primaryLayer.isGenerated) {
          val geometryType =
            SurveyWizardRules.defaultGeometryType(
              purposeIds = draft.details.purposeIds,
              mapFeatureSource = source,
              eudrPlotsUnderFourHaConfirmed =
                session.value.mapFeatures.isEudrPlotsUnderFourHaConfirmed,
              starterTemplateIds =
                seeder.starterTemplateIds(
                  draft.details.purposeIds,
                  session.value.purpose.starterTemplateId,
                ),
            )
          updateDataset(primaryLayer.key) { layer ->
            WizardDraftEdits.asFieldFreeformLayer(layer, draft.details.title, geometryType)
          }
        } else if (primaryLayer != null) {
          updateDataset(primaryLayer.key) { it.copy(fieldCreationEnabled = true) }
        }
      }
      WizardMapFeatureSource.IMPORT_FILE -> {
        if (primaryLayer != null && primaryLayer.isGenerated) {
          updateDataset(primaryLayer.key) { WizardDraftEdits.asImportTarget(it) }
        }
      }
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
