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
package org.openforis.collectone.v2.web.ui.wizard

import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.PlotReviewOptions
import org.openforis.collectone.v2.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.v2.app.domain.model.editor.SubPlotMode
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.withDataset
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.web.domain.model.editor.MapLayerImportPlan
import org.openforis.collectone.v2.web.domain.model.editor.SamplePlotLayers
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftDatasets
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames

/** Step 4 (Map features): primary layer source, geometry type, sample plots, and field review. */
internal class WizardMapFeaturesHandler(
  private val core: CreateSurveyWizardStore,
  private val seederHandler: WizardDraftSeeder,
) : WizardMapFeaturesActions {
  private val session
    get() = core.session

  private fun applyPlotReview(options: PlotReviewOptions) = seederHandler.applyPlotReview(options)

  private fun ensurePrimaryLayerAndForm() = seederHandler.ensurePrimaryLayerAndForm()

  private fun removePlotReview(
    draft: SurveyEditorDraft,
    layerKey: String,
    effectiveMode: SurveyCollectionMode,
  ): SurveyEditorDraft = seederHandler.removePlotReview(draft, layerKey, effectiveMode)

  private fun starterTemplateIds(
    purposeIds: List<String>,
    starterTemplateId: String,
  ): Map<String, String> = seederHandler.starterTemplateIds(purposeIds, starterTemplateId)

  private fun updateDataset(key: String, transform: (EntityDataset) -> EntityDataset) {
    core.editDraft { it.withDataset(key, transform) }
  }

  override fun setPlotFieldValidation(enabled: Boolean) {
    val draft = core.draft
    val layer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    if (enabled) {
      val options =
        org.openforis.collectone.v2.app.domain.model.editor.PlotReviewWorkflow.setup(
            draft,
            layer.key,
          )
          .options
      applyPlotReview(options.copy(fieldValidation = true))
    } else {
      val effectiveMode = session.value.effectiveCollectionMode(draft.details.purposeIds)
      core.replaceWorkingDraft({ removePlotReview(it, layer.key, effectiveMode) })
      ensurePrimaryLayerAndForm()
    }
  }

  override fun updatePlotFieldValidation(options: PlotReviewOptions) {
    if (options.fieldValidation) applyPlotReview(options) else setPlotFieldValidation(false)
  }

  private fun addSamplePlotsLayer(defaultSubPlot: SubPlotMode) {
    var addedKey = ""
    core.editDraftWithSection { before ->
      val (updated, layerKey) = SamplePlotLayers.newLayer(before.draft)
      addedKey = layerKey
      before.copy(draft = updated, section = SurveyEditorSection.Dataset(layerKey))
    }
    if (defaultSubPlot == SampleDesignConfig().subPlot || addedKey.isEmpty()) return
    updateDataset(addedKey) { layer -> WizardDraftEdits.withSubPlotMode(layer, defaultSubPlot) }
  }

  override fun selectMapFeatureSource(source: WizardMapFeatureSource) {
    val purposeIds = core.draft.details.purposeIds
    val nextMode = SurveyWizardRules.defaultCollectionMode(purposeIds, source)
    core.update {
      it.copy(
        mapFeatureSource = source,
        collectionMode = nextMode,
        isMapFeatureSourceOverridden = true,
      )
    }
    val draft = core.draft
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
              eudrPlotsUnderFourHaConfirmed = session.value.isEudrPlotsUnderFourHaConfirmed,
              starterTemplateIds =
                starterTemplateIds(draft.details.purposeIds, session.value.starterTemplateId),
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
    if (core.draft.datasets.any { it.kind == DatasetKind.MAP_LAYER }) {
      ensurePrimaryLayerAndForm()
    }
  }

  override fun updatePrimaryLayerDisplayName(name: String) {
    val primary = core.draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    updateDataset(primary.key) { it.copy(displayName = name) }
  }

  override fun updatePrimaryLayerGeometryType(kind: GeometryType) {
    core.update { it.copy(isGeometryTypeOverridden = true) }
    val draft = core.draft
    val primary = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    updateDataset(primary.key) { it.copy(geometryType = kind) }
    val primaryForm = draft.forms.firstOrNull() ?: return
    core.updateForm(primaryForm.key) { form ->
      WizardDraftEdits.withPrimaryGeometryType(form, kind)
    }
  }

  override fun updatePrimaryLayerFieldCreation(enabled: Boolean) {
    val primary = core.draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    updateDataset(primary.key) { it.copy(fieldCreationEnabled = enabled) }
  }

  override fun confirmEudrPlotsUnderFourHa(confirmed: Boolean) {
    core.update { it.copy(isEudrPlotsUnderFourHaConfirmed = confirmed) }
    if (
      !confirmed &&
        SurveyWizardRules.requiresEudrPolygonGuardrail(
          core.draft.details.purposeIds,
          starterTemplateIds(core.draft.details.purposeIds, session.value.starterTemplateId),
        )
    ) {
      updatePrimaryLayerGeometryType(GeometryType.POLYGON)
    }
  }

  override fun importPrimaryMapLayer(plan: MapLayerImportPlan) {
    val draft = core.draft
    val existingEmpty =
      draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER && it.rows.isEmpty() }
    var importedKey = ""
    core.editDraftWithSection { before ->
      val (updated, key) = SurveyDraftDatasets.importMapLayer(before.draft, plan)
      importedKey = key
      before.copy(draft = updated, section = SurveyEditorSection.Dataset(key))
    }
    if (existingEmpty != null && existingEmpty.key != importedKey) {
      core.editDraft { SurveyDraftDatasets.delete(it, existingEmpty.key) }
    }
    core.update { it.copy(mapFeatureSource = WizardMapFeatureSource.IMPORT_FILE) }
  }

  override fun createDatasetForChoiceQuestion(questionIndex: Int, kind: DatasetKind) {
    val formKey =
      (core.draftEditing.session.value.section as? SurveyEditorSection.Form)?.key
        ?: core.draft.forms.firstOrNull()?.key
        ?: return
    val names = EditorDefaultNames.ENGLISH
    val before = core.draft
    core.editDraft {
      SurveyDraftDatasets.createForChoiceQuestion(
        it,
        formKey,
        questionIndex,
        kind,
        names.dataset(kind),
      )
    }
    val after = core.draft
    val mutation =
      org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorMutation.between(
        before,
        after,
        formKey,
      ) ?: return
    core.draftEditing.update { s ->
      val current = s.forms[formKey] ?: return@update s
      s.copy(
        forms = s.forms + (formKey to current.copy(undoRedo = current.undoRedo.record(mutation)))
      )
    }
  }
}
