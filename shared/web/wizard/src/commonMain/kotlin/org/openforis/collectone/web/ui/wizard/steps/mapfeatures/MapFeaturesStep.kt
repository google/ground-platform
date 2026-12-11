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
package org.openforis.collectone.web.ui.wizard.steps.mapfeatures

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.app.ui.text.untitledMapLayerLabel
import org.openforis.collectone.ui.controls.ElevatedCard
import org.openforis.collectone.web.domain.model.editor.MapLayerImportPreview
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_freeform_example_label
import org.openforis.collectone.web.resources.wizard_map_features_subtitle
import org.openforis.collectone.web.resources.wizard_map_layer_name
import org.openforis.collectone.web.resources.wizard_other_datasets_note
import org.openforis.collectone.web.resources.wizard_primary_layer_settings
import org.openforis.collectone.web.resources.wizard_step_map_features
import org.openforis.collectone.web.ui.common.TextFilePicker
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.layermap.InteractiveLayerMapCard
import org.openforis.collectone.web.ui.wizard.CreateSurveyWizardActions
import org.openforis.collectone.web.ui.wizard.CreateSurveyWizardUiState
import org.openforis.collectone.web.ui.wizard.steps.WizardSectionTitle

// ---------------------------------------------------------------------------------------------
// Step 4: Map features
// ---------------------------------------------------------------------------------------------

@Composable
internal fun MapFeaturesStepContent(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  pickTextFile: TextFilePicker,
  sourceCollapsed: Boolean,
  onSourceCollapsedChange: (Boolean) -> Unit,
  sourcePreselected: Boolean,
  mapPreviewHeight: Dp,
) {
  val primaryLayer = uiState.mapFeatures.primaryMapLayer
  val requiresEudrGuardrail =
    SurveyWizardRules.requiresEudrPolygonGuardrail(
      editorUiState.details.purposeIds,
      editorUiState.details.purposeIds
        .firstOrNull()
        ?.takeIf { uiState.purpose.starterTemplateId.isNotBlank() }
        ?.let { mapOf(it to uiState.purpose.starterTemplateId) }
        .orEmpty(),
    )
  var importPreview by remember { mutableStateOf<MapLayerImportPreview?>(null) }
  var importError by remember { mutableStateOf<UiText?>(null) }
  var selectedPreviewRow by remember { mutableStateOf<String?>(null) }

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = stringResource(Res.string.wizard_step_map_features),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = stringResource(Res.string.wizard_map_features_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }

  MapFeatureSourceCard(
    uiState = uiState.mapFeatures,
    actions = actions,
    sourceCollapsed = sourceCollapsed,
    onSourceCollapsedChange = onSourceCollapsedChange,
    sourcePreselected = sourcePreselected,
  )

  if (
    requiresEudrGuardrail &&
      uiState.mapFeatures.mapFeatureSource != WizardMapFeatureSource.SAMPLE_PLOTS
  ) {
    EudrPolygonGuardrailNotice(uiState = uiState.mapFeatures, actions = actions)
  }

  if (primaryLayer != null) {
    PrimaryMapLayerEditorRow(
      uiState = uiState,
      actions = actions,
      editorUiState = editorUiState,
      editorActions = editorActions,
      primaryLayer = primaryLayer,
      requiresEudrGuardrail = requiresEudrGuardrail,
      pickTextFile = pickTextFile,
      mapPreviewHeight = mapPreviewHeight,
      selectedPreviewRow = selectedPreviewRow,
      onSelectPreviewRow = { selectedPreviewRow = it },
      importState =
        PrimaryLayerImportState(
          importPreview = importPreview,
          onImportPreviewChange = { importPreview = it },
          importError = importError,
          onImportErrorChange = { importError = it },
        ),
    )
  }

  val otherDatasetCount = editorUiState.datasets.count { it.key != primaryLayer?.key }
  if (otherDatasetCount > 0) {
    OtherDatasetsNote(otherDatasetCount)
  }
}

private data class PrimaryLayerImportState(
  val importPreview: MapLayerImportPreview?,
  val onImportPreviewChange: (MapLayerImportPreview?) -> Unit,
  val importError: UiText?,
  val onImportErrorChange: (UiText?) -> Unit,
)

@Composable
private fun PrimaryMapLayerEditorRow(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  primaryLayer: org.openforis.collectone.app.domain.model.editor.EntityDataset,
  requiresEudrGuardrail: Boolean,
  pickTextFile: TextFilePicker,
  mapPreviewHeight: Dp,
  selectedPreviewRow: String?,
  onSelectPreviewRow: (String?) -> Unit,
  importState: PrimaryLayerImportState,
) {
  val surveyArea = editorUiState.details.surveyArea
  val showingExampleFeatures =
    uiState.mapFeatures.mapFeatureSource == WizardMapFeatureSource.FIELD_FREEFORM &&
      primaryLayer.rows.isEmpty()
  val exampleLabels =
    if (showingExampleFeatures) {
      List(3) { index -> stringResource(Res.string.wizard_freeform_example_label, index + 1) }
    } else {
      emptyList()
    }
  val mapDataset =
    remember(primaryLayer, showingExampleFeatures, surveyArea, exampleLabels) {
      if (showingExampleFeatures) {
        seedPreviewFeaturesForFreeformLayer(primaryLayer, surveyArea) { number ->
          exampleLabels.getOrElse(number - 1) { "Example $number" }
        }
      } else {
        primaryLayer
      }
    }
  // The map and its settings share a fixed height, and the settings scroll on their own (as in the
  // survey editor), so the map stays in view while scrolling through long settings such as a
  // sample design.
  Row(
    modifier = Modifier.fillMaxWidth().height(mapPreviewHeight),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
      key(uiState.mapFeatures.mapFeatureSource, primaryLayer.geometryType) {
        InteractiveLayerMapCard(
          editor = editorActions,
          dataset = mapDataset,
          selectedRow = selectedPreviewRow,
          onSelectRow = onSelectPreviewRow,
          modifier = Modifier.fillMaxSize(),
          geometryEditable =
            !primaryLayer.isGenerated &&
              uiState.mapFeatures.mapFeatureSource != WizardMapFeatureSource.FIELD_FREEFORM,
          showAddButtonInHeader = false,
          backdropPolygons = surveyArea?.parts.orEmpty(),
          isExamplePreview = showingExampleFeatures,
        )
      }
    }

    PrimaryLayerSettingsCard(
      uiState = uiState,
      actions = actions,
      editorUiState = editorUiState,
      editorActions = editorActions,
      primaryLayer = primaryLayer,
      requiresEudrGuardrail = requiresEudrGuardrail,
      showingExampleFeatures = showingExampleFeatures,
      pickTextFile = pickTextFile,
      importPreview = importState.importPreview,
      onImportPreviewChange = importState.onImportPreviewChange,
      importError = importState.importError,
      onImportErrorChange = importState.onImportErrorChange,
    )
  }
}

@Composable
private fun PrimaryLayerSettingsCard(
  uiState: CreateSurveyWizardUiState,
  actions: CreateSurveyWizardActions,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  primaryLayer: org.openforis.collectone.app.domain.model.editor.EntityDataset,
  requiresEudrGuardrail: Boolean,
  showingExampleFeatures: Boolean,
  pickTextFile: TextFilePicker,
  importPreview: MapLayerImportPreview?,
  onImportPreviewChange: (MapLayerImportPreview?) -> Unit,
  importError: UiText?,
  onImportErrorChange: (UiText?) -> Unit,
) {
  ElevatedCard(
    modifier = Modifier.width(400.dp).fillMaxHeight(),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      WizardSectionTitle(stringResource(Res.string.wizard_primary_layer_settings))
      OutlinedTextField(
        value = primaryLayer.displayName,
        onValueChange = actions::updatePrimaryLayerDisplayName,
        label = { Text(stringResource(Res.string.wizard_map_layer_name)) },
        placeholder = { Text(untitledMapLayerLabel()) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      when (uiState.mapFeatures.mapFeatureSource) {
        WizardMapFeatureSource.FIELD_FREEFORM ->
          FreeformLayerSettings(
            uiState = uiState.mapFeatures,
            actions = actions,
            primaryLayer = primaryLayer,
            requiresEudrGuardrail = requiresEudrGuardrail,
            showingExampleFeatures = showingExampleFeatures,
          )

        WizardMapFeatureSource.SAMPLE_PLOTS ->
          SamplePlotsLayerSettings(
            uiState = uiState,
            actions = actions,
            editorUiState = editorUiState,
            editorActions = editorActions,
            primaryLayer = primaryLayer,
            pickTextFile = pickTextFile,
          )

        WizardMapFeatureSource.IMPORT_FILE ->
          ImportedLayerSettings(
            actions = actions,
            editorActions = editorActions,
            primaryLayer = primaryLayer,
            pickTextFile = pickTextFile,
            importPreview = importPreview,
            onImportPreviewChange = onImportPreviewChange,
            importError = importError,
            onImportErrorChange = onImportErrorChange,
          )
      }
    }
  }
}

@Composable
private fun OtherDatasetsNote(otherDatasetCount: Int) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      Icons.Outlined.Info,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text =
        pluralStringResource(
          Res.plurals.wizard_other_datasets_note,
          otherDatasetCount,
          otherDatasetCount,
        ),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
