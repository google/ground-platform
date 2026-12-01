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
package org.openforis.collectone.v2.web.ui.surveyeditor.dataset

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.app.domain.model.editor.PropertyType
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.app.domain.model.editor.slugify
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.v2.core.forms.ui.controls.Checkbox
import org.openforis.collectone.v2.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.domain.model.GroupedTableColumn
import org.openforis.collectone.v2.web.domain.model.groupColumnsByCommonPrefix
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_properties
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_properties_managed_by_form
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_property_internal_id
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_property_internal_id_supporting
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_property_label
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_property_required
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_property_type
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_remove_property
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.common.table.CollapsiblePropertyGroupRow
import org.openforis.collectone.v2.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDatasetsUiState
import org.openforis.collectone.v2.web.ui.surveyeditor.area.text

private val PropertyTypeColumnWidth = 84.dp

private val PropertyRequiredColumnWidth = 38.dp

private val PropertyActionColumnWidth = 28.dp

internal fun LazyListScope.datasetPropertiesTableItems(
  uiState: SurveyDatasetsUiState,
  actions: DatasetActions,
  dataset: EntityDataset,
  extraRemoteProperties: List<EntityProperty>,
  expandedGroups: Set<String>,
  onToggleGroup: (String) -> Unit,
) {
  val key = dataset.key
  val hasEditableRows = !uiState.isReadOnly && !dataset.isLinkedToForm
  item(key = "properties-header") {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      SectionLabel(stringResource(Res.string.surveyeditor_dataset_properties))
      if (dataset.isLinkedToForm) {
        DatasetPropertiesLinkedToFormNotice()
      }
      PropertiesTableHeaderRow(showActionsColumn = hasEditableRows)
    }
  }
  itemsIndexed(dataset.properties, key = { index, _ -> "property-$index" }) { index, property ->
    val reserved = dataset.isGenerated && property.name in SamplePlotProperties.all
    CompactDeclaredPropertyRow(
      property = property,
      readOnly = dataset.isLinkedToForm || reserved || uiState.isReadOnly,
      showActionsColumn = hasEditableRows,
      canRemove = hasEditableRows && !reserved && dataset.properties.size > 1,
      onChange = { actions.updateProperty(key, index, it) },
      onRemove = { actions.removeProperty(key, index) },
    )
  }
  if (extraRemoteProperties.isNotEmpty()) {
    val groupedRemote =
      groupColumnsByCommonPrefix(columns = extraRemoteProperties, keyOf = { it.name })
    groupedRemote.groups.forEach { group ->
      val expanded = group.id in expandedGroups
      item(key = "remote-group-header-${group.id}") {
        CollapsiblePropertyGroupRow(
          groupId = group.id,
          wildcardLabel = group.wildcardLabel,
          count = group.size,
          expanded = expanded,
          onToggle = { onToggleGroup(group.id) },
        )
      }
      if (expanded) {
        items(group.items, key = { prop -> "remote-property-${prop.name}" }) { prop ->
          CompactRemotePropertyRow(
            prop = prop,
            indented = true,
            showActionsColumn = hasEditableRows,
          )
        }
      }
    }
    val ungroupedRemote =
      groupedRemote.displaySlots.filterIsInstance<GroupedTableColumn.Single<EntityProperty>>()
    items(ungroupedRemote, key = { slot -> "remote-property-${slot.item.name}" }) { slot ->
      CompactRemotePropertyRow(
        prop = slot.item,
        indented = false,
        showActionsColumn = hasEditableRows,
      )
    }
  }
}

@Composable
private fun DatasetPropertiesLinkedToFormNotice() {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        Icons.Outlined.Link,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
      Spacer(Modifier.width(6.dp))
      Text(
        stringResource(Res.string.surveyeditor_dataset_properties_managed_by_form),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun PropertiesTableHeaderRow(showActionsColumn: Boolean) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(colors.surfaceContainerHigh, MaterialTheme.shapes.extraSmall)
        .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = stringResource(Res.string.surveyeditor_dataset_property_label),
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurfaceVariant,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = stringResource(Res.string.surveyeditor_dataset_property_type),
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurfaceVariant,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.width(PropertyTypeColumnWidth),
    )
    Box(
      modifier = Modifier.width(PropertyRequiredColumnWidth),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = stringResource(Res.string.surveyeditor_dataset_property_required),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (showActionsColumn) {
      Spacer(Modifier.width(PropertyActionColumnWidth))
    }
  }
}

@Composable
private fun CompactDeclaredPropertyRow(
  property: EntityProperty,
  readOnly: Boolean,
  showActionsColumn: Boolean,
  canRemove: Boolean,
  onChange: (EntityProperty) -> Unit,
  onRemove: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val hasInvalidName =
    !FormEditorValidator.isValidName(property.name) || property.name == "geometry"

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(colors.surfaceContainerLowest)
          .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      CompactPropertyLabelCell(
        property = property,
        readOnly = readOnly,
        hasInvalidName = hasInvalidName,
        onChange = onChange,
        modifier = Modifier.weight(1f),
      )
      CompactPropertyTypeCell(property = property, readOnly = readOnly, onChange = onChange)
      CompactPropertyRequiredCell(property = property, readOnly = readOnly, onChange = onChange)
      if (showActionsColumn) {
        if (!readOnly) {
          IconButton(
            onClick = onRemove,
            enabled = canRemove,
            modifier = Modifier.size(PropertyActionColumnWidth),
          ) {
            Icon(
              Icons.Outlined.Close,
              contentDescription = stringResource(Res.string.surveyeditor_dataset_remove_property),
              modifier = Modifier.size(16.dp),
            )
          }
        } else {
          Spacer(Modifier.width(PropertyActionColumnWidth))
        }
      }
    }
    if (hasInvalidName && !readOnly) {
      OutlinedTextField(
        value = property.name,
        onValueChange = { onChange(property.copy(name = it.trim())) },
        label = { Text(stringResource(Res.string.surveyeditor_dataset_property_internal_id)) },
        singleLine = true,
        isError = true,
        supportingText = {
          Text(stringResource(Res.string.surveyeditor_dataset_property_internal_id_supporting))
        },
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = appMonospaceFontFamily()),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
      )
    }
    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
  }
}

@Composable
private fun CompactPropertyLabelCell(
  property: EntityProperty,
  readOnly: Boolean,
  hasInvalidName: Boolean,
  onChange: (EntityProperty) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  if (readOnly) {
    Text(
      text = property.label.ifBlank { property.name },
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = modifier,
    )
    return
  }
  @Suppress("DEPRECATION")
  BasicTextField(
    value = property.label,
    onValueChange = { newLabel ->
      val currentAutoSlug = slugify(property.label, fallback = property.name)
      val shouldSyncName = property.name == currentAutoSlug || property.name.startsWith("property")
      val updatedName =
        if (shouldSyncName) slugify(newLabel, fallback = property.name) else property.name
      onChange(property.copy(label = newLabel, name = updatedName))
    },
    singleLine = true,
    textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.onSurface),
    cursorBrush = SolidColor(colors.primary),
    modifier =
      modifier
        .border(
          width = 0.5.dp,
          color = if (hasInvalidName) colors.error else colors.outlineVariant,
          shape = MaterialTheme.shapes.extraSmall,
        )
        .padding(horizontal = 6.dp, vertical = 5.dp),
  )
}

@Composable
private fun CompactPropertyTypeCell(
  property: EntityProperty,
  readOnly: Boolean,
  onChange: (EntityProperty) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  var typeMenuExpanded by remember { mutableStateOf(false) }
  Box(modifier = Modifier.width(PropertyTypeColumnWidth)) {
    if (readOnly) {
      Text(
        text = stringResource(property.type.labelRes),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    } else {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .border(0.5.dp, colors.outlineVariant, MaterialTheme.shapes.extraSmall)
            .clickable { typeMenuExpanded = true }
            .padding(start = 6.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(property.type.labelRes),
          style = MaterialTheme.typography.bodySmall,
          color = colors.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Icon(
          Icons.Outlined.ArrowDropDown,
          contentDescription = null,
          tint = colors.onSurfaceVariant,
          modifier = Modifier.size(16.dp),
        )
      }
      DropdownMenu(
        expanded = typeMenuExpanded,
        onDismissRequest = { typeMenuExpanded = false },
      ) {
        PropertyType.entries.forEach { option ->
          DropdownMenuItem(
            text = { Text(stringResource(option.labelRes)) },
            onClick = {
              typeMenuExpanded = false
              onChange(property.copy(type = option))
            },
          )
        }
      }
    }
  }
}

@Composable
private fun CompactPropertyRequiredCell(
  property: EntityProperty,
  readOnly: Boolean,
  onChange: (EntityProperty) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier = Modifier.width(PropertyRequiredColumnWidth),
    contentAlignment = Alignment.Center,
  ) {
    if (readOnly) {
      if (property.required) {
        Icon(
          Icons.Outlined.Check,
          contentDescription = stringResource(Res.string.surveyeditor_dataset_property_required),
          tint = colors.primary,
          modifier = Modifier.size(16.dp),
        )
      } else {
        Text(
          text = "—",
          style = MaterialTheme.typography.bodySmall,
          color = colors.onSurfaceVariant,
        )
      }
    } else {
      Checkbox(
        checked = property.required,
        onCheckedChange = { onChange(property.copy(required = it)) },
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
private fun CompactRemotePropertyRow(
  prop: EntityProperty,
  indented: Boolean,
  showActionsColumn: Boolean,
) {
  val colors = MaterialTheme.colorScheme
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(colors.surfaceContainerLowest)
          .padding(start = if (indented) 18.dp else 8.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = prop.label.ifBlank { prop.name },
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = stringResource(prop.type.labelRes),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(PropertyTypeColumnWidth),
      )
      Box(
        modifier = Modifier.width(PropertyRequiredColumnWidth),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "—",
          style = MaterialTheme.typography.bodySmall,
          color = colors.onSurfaceVariant,
        )
      }
      if (showActionsColumn) {
        Spacer(Modifier.width(PropertyActionColumnWidth))
      }
    }
    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
  }
}
