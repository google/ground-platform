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
package org.openforis.collectone.web.ui.surveyeditor.dataset

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.app.ui.text.pluralRes
import org.openforis.collectone.app.ui.text.untitledMapLayerLabel
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.labelPropertyOptions
import org.openforis.collectone.web.domain.model.editor.withLabelProperty
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_dataset_add_property
import org.openforis.collectone.web.resources.surveyeditor_dataset_advanced
import org.openforis.collectone.web.resources.surveyeditor_dataset_choose
import org.openforis.collectone.web.resources.surveyeditor_dataset_geometry_type
import org.openforis.collectone.web.resources.surveyeditor_dataset_hide
import org.openforis.collectone.web.resources.surveyeditor_dataset_id
import org.openforis.collectone.web.resources.surveyeditor_dataset_id_supporting
import org.openforis.collectone.web.resources.surveyeditor_dataset_key_property
import org.openforis.collectone.web.resources.surveyeditor_dataset_label_property
import org.openforis.collectone.web.resources.surveyeditor_dataset_map_style
import org.openforis.collectone.web.resources.surveyeditor_dataset_name
import org.openforis.collectone.web.resources.surveyeditor_dataset_sample_design
import org.openforis.collectone.web.resources.surveyeditor_dataset_settings
import org.openforis.collectone.web.resources.surveyeditor_dataset_show
import org.openforis.collectone.web.resources.surveyeditor_description
import org.openforis.collectone.web.resources.surveyeditor_plot_review
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.common.SectionLabel
import org.openforis.collectone.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.web.ui.surveyeditor.FormDatasetLinkActions
import org.openforis.collectone.web.ui.surveyeditor.PlotReviewActions
import org.openforis.collectone.web.ui.surveyeditor.SamplePlotActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDatasetsUiState
import org.openforis.collectone.web.ui.surveyeditor.SurveyNavigationActions
import org.openforis.collectone.web.ui.surveyeditor.sampling.PlotReviewPanel
import org.openforis.collectone.web.ui.surveyeditor.sampling.SamplingDesignPanel

@Composable
internal fun DatasetSettingsPanel(
  uiState: SurveyDatasetsUiState,
  datasetActions: DatasetActions,
  samplePlotActions: SamplePlotActions,
  plotReviewActions: PlotReviewActions,
  formDatasetLinkActions: FormDatasetLinkActions,
  navigationActions: SurveyNavigationActions,
  dataset: EntityDataset,
  extraRemoteProperties: List<EntityProperty> = emptyList(),
  modifier: Modifier = Modifier,
) {
  val key = dataset.key
  val isMap = dataset.kind == DatasetKind.MAP_LAYER
  val listState = remember(key) { LazyListState() }
  val allDatasetIds = uiState.datasets.map { it.id }
  var showAdvanced by remember(key) { mutableStateOf(showsDatasetIdField(dataset, allDatasetIds)) }
  var confirmDelete by remember(key) { mutableStateOf(false) }
  var expandedRemotePropertyGroups by remember(key) { mutableStateOf(emptySet<String>()) }

  if (confirmDelete) {
    ConfirmDeleteDatasetDialog(
      dataset = dataset,
      onConfirm = {
        confirmDelete = false
        datasetActions.deleteDataset(key)
      },
      onDismiss = { confirmDelete = false },
    )
  }

  ElevatedCard(
    modifier = modifier,
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      datasetIdentityItems(uiState, datasetActions, dataset, isMap)
      datasetSamplingItems(
        uiState = uiState,
        datasetActions = datasetActions,
        samplePlotActions = samplePlotActions,
        plotReviewActions = plotReviewActions,
        navigationActions = navigationActions,
        dataset = dataset,
      )
      datasetStyleItems(
        uiState = uiState,
        datasetActions = datasetActions,
        formDatasetLinkActions = formDatasetLinkActions,
        navigationActions = navigationActions,
        dataset = dataset,
        isMap = isMap,
        extraRemoteProperties = extraRemoteProperties,
      )
      datasetPropertiesTableItems(
        uiState = uiState,
        actions = datasetActions,
        dataset = dataset,
        extraRemoteProperties = extraRemoteProperties,
        expandedGroups = expandedRemotePropertyGroups,
        onToggleGroup = { groupId ->
          expandedRemotePropertyGroups =
            if (groupId in expandedRemotePropertyGroups) expandedRemotePropertyGroups - groupId
            else expandedRemotePropertyGroups + groupId
        },
      )
      datasetAddPropertyItem(uiState, datasetActions, dataset)
      item(key = "advanced") {
        DatasetAdvancedSettingsSection(
          dataset = dataset,
          showsIdField = showsDatasetIdField(dataset, allDatasetIds),
          isReadOnly = uiState.isReadOnly,
          showAdvanced = showAdvanced,
          onToggleAdvanced = { showAdvanced = !showAdvanced },
          onUpdateId = { v -> datasetActions.updateDataset(key) { it.copy(id = v.trim()) } },
          onRequestDelete = { confirmDelete = true },
        )
      }
    }
  }
}

private fun LazyListScope.datasetAddPropertyItem(
  uiState: SurveyDatasetsUiState,
  datasetActions: DatasetActions,
  dataset: EntityDataset,
) {
  if (!dataset.isLinkedToForm && !uiState.isReadOnly) {
    item(key = "add-property") {
      TextButton(onClick = { datasetActions.addProperty(dataset.key) }) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(Res.string.surveyeditor_dataset_add_property))
      }
    }
  }
}

private fun LazyListScope.datasetIdentityItems(
  uiState: SurveyDatasetsUiState,
  actions: DatasetActions,
  dataset: EntityDataset,
  isMap: Boolean,
) {
  val key = dataset.key
  item(key = "settings-header") {
    SectionLabel(stringResource(Res.string.surveyeditor_dataset_settings))
  }
  item(key = "name") {
    OutlinedTextField(
      value = dataset.displayName,
      onValueChange = { v -> actions.updateDataset(key) { it.copy(displayName = v) } },
      enabled = !uiState.isReadOnly,
      label = { Text(stringResource(Res.string.surveyeditor_dataset_name)) },
      placeholder = if (isMap) ({ Text(untitledMapLayerLabel()) }) else null,
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
  }
  item(key = "description") {
    OutlinedTextField(
      value = dataset.description,
      onValueChange = { v -> actions.updateDataset(key) { it.copy(description = v) } },
      enabled = !uiState.isReadOnly,
      label = { Text(stringResource(Res.string.surveyeditor_description)) },
      minLines = 2,
      modifier = Modifier.fillMaxWidth(),
    )
  }
  if (isMap && !dataset.isGenerated) {
    item(key = "geometry-type") {
      DropdownSelector(
        label = stringResource(Res.string.surveyeditor_dataset_geometry_type),
        selectedText = stringResource(dataset.geometryType.pluralRes),
        options = GeometryType.entries,
        optionText = { stringResource(it.pluralRes) },
        enabled = !uiState.isReadOnly,
        onSelect = { g -> actions.updateDataset(key) { it.copy(geometryType = g) } },
      )
    }
  }
}

private fun LazyListScope.datasetSamplingItems(
  uiState: SurveyDatasetsUiState,
  datasetActions: DatasetActions,
  samplePlotActions: SamplePlotActions,
  plotReviewActions: PlotReviewActions,
  navigationActions: SurveyNavigationActions,
  dataset: EntityDataset,
) {
  if (dataset.generator != null) {
    item(key = "sample-design") {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionLabel(stringResource(Res.string.surveyeditor_dataset_sample_design))
        SamplingDesignPanel(uiState, samplePlotActions, datasetActions, dataset)
      }
    }
    item(key = "plot-review") {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionLabel(stringResource(Res.string.surveyeditor_plot_review))
        PlotReviewPanel(uiState, plotReviewActions, navigationActions, dataset)
      }
    }
  }
}

private fun LazyListScope.datasetStyleItems(
  uiState: SurveyDatasetsUiState,
  datasetActions: DatasetActions,
  formDatasetLinkActions: FormDatasetLinkActions,
  navigationActions: SurveyNavigationActions,
  dataset: EntityDataset,
  isMap: Boolean,
  extraRemoteProperties: List<EntityProperty> = emptyList(),
) {
  val key = dataset.key
  item(key = "key-label-properties") {
    val choose = stringResource(Res.string.surveyeditor_dataset_choose)
    // A UUID key can't label; while it's still the placeholder label, none is shown as picked.
    val linkedForm = dataset.linkedFormKey?.let { uiState.form(it)?.form }
    val labelOptions = dataset.labelPropertyOptions(extraRemoteProperties, linkedForm)
    val currentLabel = labelOptions.firstOrNull { it.name == dataset.labelProperty }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
      DropdownSelector(
        label = stringResource(Res.string.surveyeditor_dataset_key_property),
        selectedText = dataset.property(dataset.keyProperty)?.label ?: choose,
        options = dataset.properties,
        optionText = { it.label },
        enabled = !uiState.isReadOnly,
        onSelect = { p -> datasetActions.updateDataset(key) { it.copy(keyProperty = p.name) } },
      )
      if (isMap && linkedForm == null) {
        DropdownSelector(
          label = stringResource(Res.string.surveyeditor_dataset_label_property),
          selectedText = currentLabel?.let { it.label.ifBlank { it.name } } ?: choose,
          options = labelOptions,
          optionText = { it.label.ifBlank { it.name } },
          enabled = !uiState.isReadOnly,
          onSelect = { p ->
            datasetActions.updateDataset(key) { it.withLabelProperty(p, linkedForm) }
          },
        )
      }
    }
  }
  item(key = "field-collection") {
    FieldCollectionSettingsSection(
      uiState = uiState,
      formDatasetLinkActions = formDatasetLinkActions,
      navigationActions = navigationActions,
      dataset = dataset,
    )
  }
  if (isMap) {
    item(key = "map-style") {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionLabel(stringResource(Res.string.surveyeditor_dataset_map_style))
        LayerStyleEditor(dataset, enabled = !uiState.isReadOnly) { transform ->
          datasetActions.updateDataset(key) { it.copy(style = transform(it.style)) }
        }
      }
    }
  }
}

/**
 * Whether the Advanced section offers [dataset]'s ID for editing. The ID is an internal identifier:
 * a survey organizer knows the map layer or data table by its name, so the ID stays out of the
 * settings. It is shown only when it has a problem the organizer has to fix before saving, which is
 * when [EntityDatasetValidator] reports it as invalid or as used by another dataset in
 * [allDatasetIds].
 */
internal fun showsDatasetIdField(dataset: EntityDataset, allDatasetIds: List<String>): Boolean =
  !FormEditorValidator.isValidName(dataset.id) || allDatasetIds.count { it == dataset.id } > 1

@Composable
private fun DatasetAdvancedSettingsSection(
  dataset: EntityDataset,
  showsIdField: Boolean,
  isReadOnly: Boolean,
  showAdvanced: Boolean,
  onToggleAdvanced: () -> Unit,
  onUpdateId: (String) -> Unit,
  onRequestDelete: () -> Unit,
) {
  // Nothing to show: the ID is internal and a read-only survey has no Delete button.
  if (!showsIdField && isReadOnly) return
  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    HorizontalDivider(
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = SurfaceAlphas.SOFT)
    )
    Row(
      modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleAdvanced),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SectionLabel(stringResource(Res.string.surveyeditor_dataset_advanced))
      TextButton(onClick = onToggleAdvanced) {
        Text(
          stringResource(
            if (showAdvanced) Res.string.surveyeditor_dataset_hide
            else Res.string.surveyeditor_dataset_show
          )
        )
      }
    }
    if (showAdvanced) {
      if (showsIdField) {
        OutlinedTextField(
          value = dataset.id,
          onValueChange = onUpdateId,
          enabled = !isReadOnly,
          label = { Text(stringResource(Res.string.surveyeditor_dataset_id)) },
          singleLine = true,
          supportingText = { Text(stringResource(Res.string.surveyeditor_dataset_id_supporting)) },
          textStyle =
            MaterialTheme.typography.bodyLarge.copy(fontFamily = appMonospaceFontFamily()),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (!isReadOnly) {
        OutlinedButton(
          onClick = onRequestDelete,
          colors =
            ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          border =
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = SurfaceAlphas.SOFT)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(deleteDatasetMenuLabel(dataset.kind))
        }
      }
    }
  }
}
