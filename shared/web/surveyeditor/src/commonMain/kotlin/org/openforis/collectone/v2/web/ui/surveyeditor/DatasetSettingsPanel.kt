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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.app.domain.model.editor.LayerStyle
import org.openforis.collectone.v2.app.domain.model.editor.parseHexColor
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator
import org.openforis.collectone.v2.app.ui.text.pluralRes
import org.openforis.collectone.v2.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.v2.core.forms.ui.controls.AssistChip
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Slider
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.Switch
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_add_property
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_advanced
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_choose
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_color
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_create_form_data_table
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_create_form_map_layer
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_edit_form
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_field_collection
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_fill_opacity
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_geometry_type
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_hide
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_id
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_id_supporting
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_key_property
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_label_property
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_linked_form_data_table
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_linked_form_map_layer
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_linked_to
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_map_style
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_name
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_no_form_data_table
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_no_form_map_layer
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_sample_design
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_settings
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_show
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_stroke_width
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_unlink_form
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_updated_by
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_visible_by_default
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_visible_by_default_description
import org.openforis.collectone.v2.web.resources.surveyeditor_description
import org.openforis.collectone.v2.web.resources.surveyeditor_plot_review
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.common.SectionLabel

private val PresetColors =
  listOf("#F37C22", "#D13135", "#7A279F", "#2278CF", "#3C8D40", "#F9BF40", "#2E7D32", "#6D4C41")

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
      if (!dataset.isLinkedToForm && !uiState.isReadOnly) {
        item(key = "add-property") {
          TextButton(onClick = { datasetActions.addProperty(key) }) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(Res.string.surveyeditor_dataset_add_property))
          }
        }
      }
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
    val labelOptions = dataset.properties + extraRemoteProperties
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
      DropdownSelector(
        label = stringResource(Res.string.surveyeditor_dataset_key_property),
        selectedText = dataset.property(dataset.keyProperty)?.label ?: choose,
        options = dataset.properties,
        optionText = { it.label },
        enabled = !uiState.isReadOnly,
        onSelect = { p -> datasetActions.updateDataset(key) { it.copy(keyProperty = p.name) } },
      )
      DropdownSelector(
        label = stringResource(Res.string.surveyeditor_dataset_label_property),
        selectedText =
          labelOptions.firstOrNull { it.name == dataset.labelProperty }?.label ?: choose,
        options = labelOptions,
        optionText = { it.label.ifBlank { it.name } },
        enabled = !uiState.isReadOnly,
        onSelect = { p ->
          datasetActions.updateDataset(key) { d ->
            val updatedProps =
              if (d.properties.any { it.name == p.name }) d.properties else d.properties + p
            d.copy(properties = updatedProps, labelProperty = p.name)
          }
        },
      )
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

@Composable
private fun FieldCollectionSettingsSection(
  uiState: SurveyDatasetsUiState,
  formDatasetLinkActions: FormDatasetLinkActions,
  navigationActions: SurveyNavigationActions,
  dataset: EntityDataset,
) {
  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    SectionLabel(stringResource(Res.string.surveyeditor_dataset_field_collection))
    val linkedForm = uiState.forms.firstOrNull { it.key == dataset.linkedFormKey }
    if (linkedForm != null) {
      LinkedFormCard(
        dataset = dataset,
        formTitle = linkedForm.form.title,
        isReadOnly = uiState.isReadOnly,
        onEditForm = { navigationActions.select(SurveyEditorSection.Form(linkedForm.key)) },
        onUnlink = { formDatasetLinkActions.unlinkDataset(dataset.key) },
      )
    } else {
      UnlinkedFormCard(
        datasetKind = dataset.kind,
        isReadOnly = uiState.isReadOnly,
        onCreateForm = { formDatasetLinkActions.createFormForDataset(dataset.key) },
      )
    }
    val updatingForms = uiState.formsUpdating(dataset)
    if (updatingForms.isNotEmpty()) {
      Text(
        stringResource(Res.string.surveyeditor_dataset_updated_by),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      updatingForms.forEach { form ->
        AssistChip(
          onClick = { navigationActions.select(SurveyEditorSection.Form(form.key)) },
          label = { Text(form.form.title) },
          leadingIcon = {
            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
          },
        )
      }
    }
  }
}

@Composable
private fun LinkedFormCard(
  dataset: EntityDataset,
  formTitle: String,
  isReadOnly: Boolean,
  onEditForm: () -> Unit,
  onUnlink: () -> Unit,
) {
  val isMap = dataset.kind == DatasetKind.MAP_LAYER
  // The same neutral surface as the card shown when no form is linked: a linked form is ordinary
  // layer configuration, not a status to call out.
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          Icons.Outlined.Link,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
          stringResource(Res.string.surveyeditor_dataset_linked_to, formTitle),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        stringResource(
          if (isMap) Res.string.surveyeditor_dataset_linked_form_map_layer
          else Res.string.surveyeditor_dataset_linked_form_data_table
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onEditForm) {
          Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(stringResource(Res.string.surveyeditor_dataset_edit_form))
        }
        if (!isReadOnly) {
          OutlinedButton(onClick = onUnlink) {
            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(Res.string.surveyeditor_dataset_unlink_form))
          }
        }
      }
    }
  }
}

@Composable
private fun UnlinkedFormCard(
  datasetKind: DatasetKind,
  isReadOnly: Boolean,
  onCreateForm: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        stringResource(
          when (datasetKind) {
            DatasetKind.MAP_LAYER -> Res.string.surveyeditor_dataset_no_form_map_layer
            DatasetKind.DATA_TABLE -> Res.string.surveyeditor_dataset_no_form_data_table
          }
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!isReadOnly) {
        Button(onClick = onCreateForm) {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(
            stringResource(
              when (datasetKind) {
                DatasetKind.MAP_LAYER -> Res.string.surveyeditor_dataset_create_form_map_layer
                DatasetKind.DATA_TABLE -> Res.string.surveyeditor_dataset_create_form_data_table
              }
            )
          )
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
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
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

@Composable
private fun LayerStyleEditor(
  dataset: EntityDataset,
  enabled: Boolean = true,
  update: ((LayerStyle) -> LayerStyle) -> Unit,
) {
  val style = dataset.style
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      PresetColors.forEach { hex ->
        val selected = hex.equals(style.colorHex, ignoreCase = true)
        Box(
          modifier =
            Modifier.size(28.dp)
              .clip(CircleShape)
              .background(Color(parseHexColor(hex)!!))
              .border(
                if (selected) 3.dp else 0.dp,
                if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                CircleShape,
              )
              .clickable(enabled = enabled) { update { it.copy(colorHex = hex) } }
        )
      }
    }
    OutlinedTextField(
      value = style.colorHex,
      onValueChange = { v -> update { it.copy(colorHex = v.trim()) } },
      enabled = enabled,
      label = { Text(stringResource(Res.string.surveyeditor_dataset_color)) },
      singleLine = true,
      isError = enabled && parseHexColor(style.colorHex) == null,
      textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = appMonospaceFontFamily()),
      modifier = Modifier.fillMaxWidth(),
    )
    if (dataset.geometryType == GeometryType.POINT) {
      LayerIconPicker(
        selectedIconName = style.iconName,
        layerColor =
          parseHexColor(style.colorHex)?.let { Color(it) } ?: MaterialTheme.colorScheme.primary,
        enabled = enabled,
        onSelect = { name -> update { it.copy(iconName = name) } },
      )
    }
    if (dataset.geometryType != GeometryType.POINT) {
      Text(
        stringResource(Res.string.surveyeditor_dataset_stroke_width, style.strokeWidth.toInt()),
        style = MaterialTheme.typography.bodySmall,
      )
      Slider(
        value = style.strokeWidth.toFloat(),
        onValueChange = { v -> update { it.copy(strokeWidth = v.toDouble()) } },
        enabled = enabled,
        valueRange = 1f..8f,
        steps = 6,
      )
    }
    if (dataset.geometryType == GeometryType.POLYGON) {
      Text(
        stringResource(
          Res.string.surveyeditor_dataset_fill_opacity,
          (style.fillOpacity * 100).toInt(),
        ),
        style = MaterialTheme.typography.bodySmall,
      )
      Slider(
        value = style.fillOpacity.toFloat(),
        onValueChange = { v -> update { it.copy(fillOpacity = v.toDouble()) } },
        enabled = enabled,
        valueRange = 0f..1f,
      )
    }
    SwitchRow(
      title = stringResource(Res.string.surveyeditor_dataset_visible_by_default),
      description = stringResource(Res.string.surveyeditor_dataset_visible_by_default_description),
      checked = style.visibleByDefault,
      enabled = enabled,
      onCheckedChange = { v -> update { it.copy(visibleByDefault = v) } },
    )
  }
}

@Composable
private fun SwitchRow(
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  enabled: Boolean = true,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(
        description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
  }
}
