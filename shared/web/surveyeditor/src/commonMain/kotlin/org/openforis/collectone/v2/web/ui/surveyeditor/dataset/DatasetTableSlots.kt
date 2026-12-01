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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.editor.GeometryText
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.core.sync.EntityFieldMask
import org.openforis.collectone.v2.web.domain.model.GroupedTableColumn
import org.openforis.collectone.v2.web.domain.model.PagedEntityTableCache
import org.openforis.collectone.v2.web.domain.model.TableCellLoadState
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_column_geometry
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_column_key
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_column_label
import org.openforis.collectone.v2.web.resources.surveyeditor_delete
import org.openforis.collectone.v2.web.ui.common.table.CollapsedColumnGroupBodyCell
import org.openforis.collectone.v2.web.ui.common.table.CollapsedColumnGroupHeaderCell
import org.openforis.collectone.v2.web.ui.common.table.ExpandedGroupAccentStrip
import org.openforis.collectone.v2.web.ui.common.table.ExpandedGroupCollapseButton
import org.openforis.collectone.v2.web.ui.common.table.VirtualTableLoadingCell
import org.openforis.collectone.v2.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDatasetsUiState

private const val GEOMETRY_COLUMN_KEY = "__geometry__"

@Composable
internal fun DatasetTableTrailingHeader(isMap: Boolean) {
  if (isMap) {
    HeaderCell(stringResource(Res.string.surveyeditor_dataset_column_geometry), GeometryCellWidth)
  }
  HeaderCell("", IndexCellWidth)
}

@Composable
internal fun DatasetTableTrailingSlot(
  dataset: EntityDataset,
  row: EntityRow,
  isMap: Boolean,
  isReadOnly: Boolean,
  selectedRow: String?,
  editingCell: Pair<String, String>?,
  onEditingCellChange: (Pair<String, String>?) -> Unit,
  onSelectRow: (String?) -> Unit,
  actions: DatasetActions,
) {
  val colors = MaterialTheme.colorScheme
  val selected = row.key == selectedRow
  RowTrailingCells(
    dataset = dataset,
    row = row,
    isMap = isMap,
    isReadOnly = isReadOnly,
    selected = selected,
    textColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
    editingColumn = editingCell?.takeIf { it.first == row.key }?.second,
    onSelectRow = { onSelectRow(row.key) },
    onStartEditingGeometry = {
      onSelectRow(row.key)
      onEditingCellChange(row.key to GEOMETRY_COLUMN_KEY)
    },
    onStopEditing = { col -> if (editingCell == row.key to col) onEditingCellChange(null) },
    actions = actions,
  )
}

@Composable
internal fun DatasetTableHeaderSlot(
  dataset: EntityDataset,
  slot: GroupedTableColumn<DatasetTableColumn>,
  width: Dp,
  onToggleGroup: (String) -> Unit,
) {
  when (slot) {
    is GroupedTableColumn.CollapsedGroup ->
      CollapsedColumnGroupHeaderCell(
        groupId = slot.group.id,
        wildcardLabel = slot.group.wildcardLabel,
        count = slot.group.size,
        width = width,
        height = CellHeight,
        onExpand = { onToggleGroup(slot.group.id) },
      )
    is GroupedTableColumn.Single ->
      DatasetTableHeaderCell(
        dataset = dataset,
        slot = slot,
        width = width,
        onCollapseGroup = onToggleGroup,
      )
  }
}

@Composable
internal fun DatasetTableCellSlot(
  uiState: SurveyDatasetsUiState,
  actions: DatasetActions,
  dataset: EntityDataset,
  rowIndex: Int,
  colIndex: Int,
  slot: GroupedTableColumn<DatasetTableColumn>,
  entityId: String,
  width: Dp,
  selectedRow: String?,
  editingCell: Pair<String, String>?,
  onEditingCellChange: (Pair<String, String>?) -> Unit,
  onSelectRow: (String?) -> Unit,
  tableCache: PagedEntityTableCache?,
  cacheRevision: Int,
  onToggleGroup: (String) -> Unit,
) {
  when (slot) {
    is GroupedTableColumn.CollapsedGroup ->
      CollapsedColumnGroupBodyCell(
        width = width,
        height = CellHeight,
        onExpand = { onToggleGroup(slot.group.id) },
      )
    is GroupedTableColumn.Single -> {
      // Read cacheRevision before resolving loadState so tile loads invalidate visible
      // cells and pass immutable TableCellLoadState directly into DatasetTableBodyCell.
      val row = dataset.rows[rowIndex]
      val col = slot.item
      val loadState =
        resolveEditorCellLoadState(
          dataset = dataset,
          row = row,
          column = col,
          entityId = entityId,
          rowIndex = rowIndex,
          colIndex = colIndex,
          tableCache = tableCache,
          cacheRevision = cacheRevision,
        )
      DatasetTableBodyCell(
        uiState = uiState,
        actions = actions,
        dataset = dataset,
        row = row,
        column = col,
        entityId = entityId,
        loadState = loadState,
        width = width,
        selected = row.key == selectedRow,
        editingCell = editingCell,
        onEditingCellChange = onEditingCellChange,
        onSelectRow = onSelectRow,
        tableCache = tableCache,
      )
    }
  }
}

@Composable
private fun DatasetTableHeaderCell(
  dataset: EntityDataset,
  slot: GroupedTableColumn.Single<DatasetTableColumn>,
  width: Dp,
  onCollapseGroup: (String) -> Unit,
) {
  val property = slot.item.property
  val base = property.label.ifBlank { property.name } + (if (property.required) " *" else "")
  val label =
    when (property.name) {
      dataset.keyProperty -> stringResource(Res.string.surveyeditor_dataset_column_key, base)
      dataset.labelProperty -> stringResource(Res.string.surveyeditor_dataset_column_label, base)
      else -> base
    }
  val groupId = slot.groupId
  if (groupId == null) {
    HeaderCell(label, width)
  } else {
    Box(
      modifier =
        Modifier.width(width)
          .height(CellHeight)
          .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
      ExpandedGroupAccentStrip(modifier = Modifier.align(Alignment.TopStart))
      Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (slot.isGroupStart) {
          ExpandedGroupCollapseButton(
            groupId = groupId,
            wildcardLabel = slot.groupLabel,
            count = slot.groupSize,
            onCollapse = { onCollapseGroup(groupId) },
          )
        }
        Text(
          label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurface,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun DatasetTableBodyCell(
  uiState: SurveyDatasetsUiState,
  actions: DatasetActions,
  dataset: EntityDataset,
  row: EntityRow,
  column: DatasetTableColumn,
  entityId: String,
  loadState: TableCellLoadState,
  width: Dp,
  selected: Boolean,
  editingCell: Pair<String, String>?,
  onEditingCellChange: (Pair<String, String>?) -> Unit,
  onSelectRow: (String?) -> Unit,
  tableCache: PagedEntityTableCache?,
) {
  val colors = MaterialTheme.colorScheme
  val cellTextColor = if (selected) colors.onSecondaryContainer else colors.onSurface
  when (loadState) {
    TableCellLoadState.Loading -> VirtualTableLoadingCell(width = width, height = CellHeight)
    is TableCellLoadState.Loaded ->
      DatasetPropertyCell(
        dataset = dataset,
        property = column.property,
        value = loadState.value,
        width = width,
        isReadOnly = uiState.isReadOnly || column.isRemoteOnly,
        editing = !column.isRemoteOnly && editingCell == row.key to column.property.name,
        textColor = cellTextColor,
        onSelectRow = { onSelectRow(row.key) },
        onStartEditing = {
          onSelectRow(row.key)
          onEditingCellChange(row.key to column.property.name)
        },
        onStopEditing = {
          if (editingCell == row.key to column.property.name) onEditingCellChange(null)
        },
        onValueChange = { newValue ->
          tableCache?.putLocalValue(entityId, column.runtimeKey, newValue)
          actions.updateCell(dataset.key, row.key, column.property.name, newValue)
        },
      )
  }
}

private fun resolveEditorCellLoadState(
  dataset: EntityDataset,
  row: EntityRow,
  column: DatasetTableColumn,
  entityId: String,
  rowIndex: Int,
  colIndex: Int,
  tableCache: PagedEntityTableCache?,
  @Suppress("UNUSED_PARAMETER") cacheRevision: Int = 0,
): TableCellLoadState {
  val localValue = row.values[column.property.name]
  if (tableCache == null) return TableCellLoadState.Loaded(localValue.orEmpty())
  val hasLocal =
    localValue != null ||
      column.property.name == dataset.keyProperty ||
      column.property.name == dataset.labelProperty ||
      column.runtimeKey in EntityFieldMask.CORE_PROPERTY_KEYS
  return tableCache.cellState(
    entityId = entityId,
    rowIndex = rowIndex,
    colIndex = colIndex,
    columnKey = column.runtimeKey,
    hasLocalValue = hasLocal,
    localValue = localValue.orEmpty(),
  )
}

@Composable
internal fun RowIndexCell(
  index: Int,
  selected: Boolean,
  hasIssue: Boolean,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier = Modifier.width(IndexCellWidth).height(CellHeight).clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      "${index + 1}",
      style = MaterialTheme.typography.labelMedium,
      color =
        when {
          hasIssue -> colors.error
          selected -> colors.onSecondaryContainer
          else -> colors.onSurfaceVariant
        },
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
    )
  }
}

@Composable
private fun RowTrailingCells(
  dataset: EntityDataset,
  row: EntityRow,
  isMap: Boolean,
  isReadOnly: Boolean,
  selected: Boolean,
  textColor: Color,
  editingColumn: String?,
  onSelectRow: () -> Unit,
  onStartEditingGeometry: () -> Unit,
  onStopEditing: (String) -> Unit,
  actions: DatasetActions,
) {
  val colors = MaterialTheme.colorScheme
  val locked = dataset.isGenerated || isReadOnly
  if (isMap && locked) {
    ReadOnlyCell(
      GeometryText.format(row.geometry),
      width = GeometryCellWidth,
      monospace = true,
      onClick = onSelectRow,
    )
  } else if (isMap) {
    GeometryCell(
      dataset = dataset,
      row = row,
      editing = editingColumn == GEOMETRY_COLUMN_KEY,
      onStartEditing = onStartEditingGeometry,
      onStopEditing = { onStopEditing(GEOMETRY_COLUMN_KEY) },
      textColor = textColor,
    ) {
      actions.updateGeometry(dataset.key, row.key, it)
    }
  }
  if (locked) {
    Spacer(Modifier.width(IndexCellWidth))
  } else {
    IconButton(
      onClick = {
        if (editingColumn != null) onStopEditing(editingColumn)
        actions.removeRow(dataset.key, row.key)
      },
      modifier = Modifier.size(IndexCellWidth),
    ) {
      Icon(
        Icons.Outlined.Close,
        contentDescription = stringResource(Res.string.surveyeditor_delete),
        tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}
