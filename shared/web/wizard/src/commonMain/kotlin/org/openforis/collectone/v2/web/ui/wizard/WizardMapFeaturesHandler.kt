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
import org.openforis.collectone.v2.app.domain.model.editor.PlotReviewOptions
import org.openforis.collectone.v2.app.domain.model.editor.PlotReviewWorkflow
import org.openforis.collectone.v2.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.v2.app.domain.model.editor.SubPlotMode
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.web.domain.model.editor.MapLayerImportPlan
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.v2.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModel

/** Step 4 (Map features): where map features come from and the primary Map layer. */
internal class WizardMapFeaturesHandler(
  private val core: CreateSurveyWizardStore,
  private val seederHandler: WizardDraftSeeder,
  private val surveyEditor: SurveyEditorViewModel,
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

  override fun setPlotFieldValidation(enabled: Boolean) {
    val draft = surveyEditor.uiState.value.draft
    val layer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    if (enabled) {
      val options = PlotReviewWorkflow.setup(draft, layer.key).options
      applyPlotReview(options.copy(fieldValidation = true))
    } else {
      val effectiveMode = session.value.effectiveCollectionMode(draft.details.purposeIds)
      surveyEditor.replaceWorkingDraft({ removePlotReview(it, layer.key, effectiveMode) })
      // The primary Form goes back to the collection mode's availability and save-to.
      ensurePrimaryLayerAndForm()
    }
  }

  override fun updatePlotFieldValidation(options: PlotReviewOptions) {
    if (options.fieldValidation) applyPlotReview(options) else setPlotFieldValidation(false)
  }

  /** Adds the sample plots layer, with [defaultSubPlot] as its sub-plot mode. */
  private fun addSamplePlotsLayer(defaultSubPlot: SubPlotMode) {
    surveyEditor.addSamplePlotsLayer()
    if (defaultSubPlot == SampleDesignConfig().subPlot) return
    val added =
      surveyEditor.uiState.value.draft.datasets.firstOrNull {
        it.kind == DatasetKind.MAP_LAYER && it.isGenerated
      } ?: return
    surveyEditor.updateDataset(added.key) { layer ->
      layer.copy(generator = layer.generator?.copy(subPlot = defaultSubPlot))
    }
  }

  override fun selectMapFeatureSource(source: WizardMapFeatureSource) {
    val purposeIds = surveyEditor.uiState.value.draft.details.purposeIds
    val nextMode = SurveyWizardRules.defaultCollectionMode(purposeIds, source)
    core.update {
      it.copy(
        mapFeatureSource = source,
        collectionMode = nextMode,
        isMapFeatureSourceOverridden = true,
      )
    }
    val draft = surveyEditor.uiState.value.draft
    val primaryLayer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER }
    when (source) {
      WizardMapFeatureSource.SAMPLE_PLOTS -> {
        val defaultSubPlot = SurveyWizardRules.defaultSubPlotMode(purposeIds)
        if (primaryLayer == null) {
          addSamplePlotsLayer(defaultSubPlot)
        } else if (!primaryLayer.isGenerated) {
          surveyEditor.updateDataset(primaryLayer.key) { layer ->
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
          surveyEditor.updateDataset(primaryLayer.key) { layer ->
            WizardDraftEdits.asFieldFreeformLayer(layer, draft.details.title, geometryType)
          }
        } else if (primaryLayer != null) {
          surveyEditor.updateDataset(primaryLayer.key) { it.copy(fieldCreationEnabled = true) }
        }
      }
      WizardMapFeatureSource.IMPORT_FILE -> {
        if (primaryLayer != null && primaryLayer.isGenerated) {
          surveyEditor.updateDataset(primaryLayer.key) { d ->
            d.copy(generator = null, rows = emptyList())
          }
        }
      }
    }
    if (surveyEditor.uiState.value.draft.datasets.any { it.kind == DatasetKind.MAP_LAYER }) {
      ensurePrimaryLayerAndForm()
    }
  }

  override fun updatePrimaryLayerDisplayName(name: String) {
    val primary =
      surveyEditor.uiState.value.draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER }
        ?: return
    surveyEditor.updateDataset(primary.key) { it.copy(displayName = name) }
  }

  override fun updatePrimaryLayerGeometryType(kind: GeometryType) {
    core.update { it.copy(isGeometryTypeOverridden = true) }
    val draft = surveyEditor.uiState.value.draft
    val primary = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    surveyEditor.updateDataset(primary.key) { it.copy(geometryType = kind) }
    val primaryForm = draft.forms.firstOrNull() ?: return
    surveyEditor.updateForm(primaryForm.key) { form ->
      WizardDraftEdits.withPrimaryGeometryType(form, kind)
    }
  }

  override fun updatePrimaryLayerFieldCreation(enabled: Boolean) {
    val primary =
      surveyEditor.uiState.value.draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER }
        ?: return
    surveyEditor.updateDataset(primary.key) { it.copy(fieldCreationEnabled = enabled) }
  }

  override fun confirmEudrPlotsUnderFourHa(confirmed: Boolean) {
    core.update { it.copy(isEudrPlotsUnderFourHaConfirmed = confirmed) }
    if (
      !confirmed &&
        SurveyWizardRules.requiresEudrPolygonGuardrail(
          surveyEditor.uiState.value.draft.details.purposeIds,
          starterTemplateIds(
            surveyEditor.uiState.value.draft.details.purposeIds,
            session.value.starterTemplateId,
          ),
        )
    ) {
      updatePrimaryLayerGeometryType(GeometryType.POLYGON)
    }
  }

  override fun importPrimaryMapLayer(plan: MapLayerImportPlan) {
    val draft = surveyEditor.uiState.value.draft
    val existingEmpty =
      draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER && it.rows.isEmpty() }
    val importedKey = surveyEditor.importMapLayer(plan)
    if (existingEmpty != null && existingEmpty.key != importedKey) {
      surveyEditor.deleteDataset(existingEmpty.key)
    }
    core.update { it.copy(mapFeatureSource = WizardMapFeatureSource.IMPORT_FILE) }
  }

  override fun createDatasetForChoiceQuestion(questionIndex: Int, kind: DatasetKind) {
    surveyEditor.createDatasetForChoiceQuestion(questionIndex, kind)
  }
}
