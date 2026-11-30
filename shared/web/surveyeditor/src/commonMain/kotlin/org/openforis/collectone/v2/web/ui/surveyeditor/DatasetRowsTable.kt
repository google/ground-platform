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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.editor.GeometryText
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDerivation
import org.openforis.collectone.v2.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.core.ids.RecordIds
import org.openforis.collectone.v2.core.sync.EntityFieldMask
import org.openforis.collectone.v2.web.domain.model.ColumnPrefixGroup
import org.openforis.collectone.v2.web.domain.model.GroupedColumnsLayout
import org.openforis.collectone.v2.web.domain.model.GroupedTableColumn
import org.openforis.collectone.v2.web.domain.model.PagedEntityTableCache
import org.openforis.collectone.v2.web.domain.model.TableCellLoadState
import org.openforis.collectone.v2.web.domain.model.groupColumnsByCommonPrefix
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_add_feature
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_add_row
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_column_geometry
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_column_key
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_column_label
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_empty_features
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_empty_rows
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_empty_sample_plots
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_features
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_more_issues
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_rows
import org.openforis.collectone.v2.web.resources.surveyeditor_delete
import org.openforis.collectone.v2.web.ui.common.CollapsedColumnGroupBodyCell
import org.openforis.collectone.v2.web.ui.common.CollapsedColumnGroupHeaderCell
import org.openforis.collectone.v2.web.ui.common.CollapsedColumnGroupWidth
import org.openforis.collectone.v2.web.ui.common.ColumnPrefixGroupChipsRow
import org.openforis.collectone.v2.web.ui.common.ExpandedGroupAccentStrip
import org.openforis.collectone.v2.web.ui.common.ExpandedGroupCollapseButton
import org.openforis.collectone.v2.web.ui.common.VirtualDataTable
import org.openforis.collectone.v2.web.ui.common.VirtualTableLoadingCell

internal data class DatasetTableColumn(
  val property: EntityProperty,
  val runtimeKey: String,
  val isRemoteOnly: Boolean = false,
)

/** A dataset issue in the UI language, optionally tied to the row with [rowKey]. */
internal data class DatasetIssueText(val text: String, val rowKey: String?)

private const val GEOMETRY_COLUMN_KEY = "__geometry__"

private const val HORIZONTAL_COLUMN_OVERSCAN = 2

/**
 * Indices of fixed-width columns intersecting the horizontally scrolled viewport, expanded by
 * [overscan] columns on each side so rapid scrolling doesn't flash blank cells. Returns
 * [IntRange.EMPTY] when [columnCount] is 0.
 */
internal fun visibleColumnRange(
  columnCount: Int,
  scrollPx: Int,
  viewportWidthPx: Int,
  leadingWidthPx: Float,
  columnWidthPx: Float,
  overscan: Int = HORIZONTAL_COLUMN_OVERSCAN,
): IntRange {
  if (columnCount <= 0) return IntRange.EMPTY
  if (viewportWidthPx <= 0 || columnWidthPx <= 0f) return 0 until columnCount
  val startPx = (scrollPx - leadingWidthPx).coerceAtLeast(0f)
  val endPx = (scrollPx + viewportWidthPx - leadingWidthPx).coerceAtLeast(0f)
  val first = ((startPx / columnWidthPx).toInt() - overscan).coerceIn(0, columnCount - 1)
  val last = ((endPx / columnWidthPx).toInt() + overscan).coerceIn(first, columnCount - 1)
  return first..last
}

@Composable
internal fun RowsTableCard(
  uiState: SurveyDatasetsUiState,
  actions: DatasetActions,
  dataset: EntityDataset,
  tableColumns: List<DatasetTableColumn>,
  tableCache: PagedEntityTableCache?,
  issues: List<DatasetIssueText>,
  selectedRow: String?,
  onSelectRow: (String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isMap = dataset.kind == DatasetKind.MAP_LAYER
  val colors = MaterialTheme.colorScheme
  val scope = rememberCoroutineScope()
  val rowIssues = remember(issues) { issues.mapNotNull { it.rowKey }.toSet() }
  val listState = remember(dataset.key) { LazyListState() }
  val horizontalScroll = rememberScrollState()
  var editingCell by remember(dataset.key) { mutableStateOf<Pair<String, String>?>(null) }
  val groupState = rememberDatasetColumnGroupState(dataset, tableColumns)
  val displaySlots = groupState.groupedLayout.displaySlots
  val columnWidths = remember(displaySlots) { computeDatasetColumnWidths(displaySlots) }
  ScrollToExpandedDatasetGroupEffect(
    scrollToGroupId = groupState.scrollToGroupId,
    groupedLayout = groupState.groupedLayout,
    columnWidths = columnWidths,
    horizontalScroll = horizontalScroll,
    onClearScrollTarget = groupState.clearScrollTarget,
  )
  val surveyId = uiState.surveyId.ifBlank { uiState.details.surveyId }
  val rowEntityIds = rememberDatasetRowEntityIds(dataset, surveyId)
  val slotRuntimeKeys = remember(displaySlots) { datasetSlotRuntimeKeys(displaySlots) }
  val cacheRevision by (tableCache?.revision?.collectAsState() ?: remember { mutableStateOf(0) })

  ElevatedCard(
    modifier = modifier,
    colors = CardDefaults.elevatedCardColors(containerColor = colors.surface),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      RowsTableToolbar(
        isMap = isMap,
        canAddRow = !dataset.isGenerated && !uiState.isReadOnly,
        groups = groupState.groupedLayout.groups,
        expandedGroupIds = groupState.expandedGroupIds,
        onToggleGroup = { group -> groupState.toggle(group.id, true) },
        onAddRow = { onSelectRow(actions.addRow(dataset.key)) },
      )
      if (issues.isNotEmpty()) {
        DatasetIssuesBanner(issues = issues, onSelectRow = onSelectRow)
        Spacer(Modifier.height(8.dp))
      }
      DatasetVirtualTable(
        uiState = uiState,
        actions = actions,
        dataset = dataset,
        isMap = isMap,
        displaySlots = displaySlots,
        columnWidths = columnWidths,
        listState = listState,
        horizontalScroll = horizontalScroll,
        selectedRow = selectedRow,
        rowIssues = rowIssues,
        rowEntityIds = rowEntityIds,
        tableCache = tableCache,
        cacheRevision = cacheRevision,
        editingCell = editingCell,
        onEditingCellChange = { editingCell = it },
        onToggleGroup = { groupId -> groupState.toggle(groupId, false) },
        onSelectRow = onSelectRow,
        onViewportChanged = { rowRange, colRange ->
          tableCache?.onViewportChanged(
            scope = scope,
            rowRange = rowRange,
            colRange = colRange,
            rowEntityIds = rowEntityIds,
            columnKeys = slotRuntimeKeys,
          )
        },
      )
    }
  }
}

private class DatasetColumnGroupState(
  val groupedLayout: GroupedColumnsLayout<DatasetTableColumn>,
  val expandedGroupIds: Set<String>,
  val scrollToGroupId: String?,
  val toggle: (groupId: String, scrollOnExpand: Boolean) -> Unit,
  val clearScrollTarget: () -> Unit,
)

@Composable
private fun rememberDatasetColumnGroupState(
  dataset: EntityDataset,
  tableColumns: List<DatasetTableColumn>,
): DatasetColumnGroupState {
  var expandedGroupIds by remember(dataset.key) { mutableStateOf(emptySet<String>()) }
  var scrollToGroupId by remember(dataset.key) { mutableStateOf<String?>(null) }
  val groupedLayout =
    remember(tableColumns, expandedGroupIds, dataset.keyProperty, dataset.labelProperty) {
      groupColumnsByCommonPrefix(
        columns = tableColumns,
        keyOf = { it.runtimeKey },
        expandedGroupIds = expandedGroupIds,
        isGroupable = { col ->
          col.property.name != dataset.keyProperty &&
            col.property.name != dataset.labelProperty &&
            col.property.name != SurveyEditorDerivation.ID_PROPERTY &&
            col.property.name !in SamplePlotProperties.all
        },
      )
    }
  return DatasetColumnGroupState(
    groupedLayout = groupedLayout,
    expandedGroupIds = expandedGroupIds,
    scrollToGroupId = scrollToGroupId,
    toggle = { groupId, scrollOnExpand ->
      if (groupId in expandedGroupIds) {
        expandedGroupIds = expandedGroupIds - groupId
        scrollToGroupId = null
      } else {
        expandedGroupIds = expandedGroupIds + groupId
        if (scrollOnExpand) scrollToGroupId = groupId
      }
    },
    clearScrollTarget = { scrollToGroupId = null },
  )
}

private fun computeDatasetColumnWidths(
  displaySlots: List<GroupedTableColumn<DatasetTableColumn>>
): List<Dp> = displaySlots.map { slot ->
  when (slot) {
    is GroupedTableColumn.CollapsedGroup -> CollapsedColumnGroupWidth
    is GroupedTableColumn.Single -> {
      val headerChars = maxOf(slot.item.property.label.length, slot.item.property.name.length)
      val extra = if (slot.isGroupStart) 24f else 0f
      (headerChars * 7.5f + 28f + extra).dp.coerceIn(CellWidth, 260.dp)
    }
  }
}

@Composable
private fun rememberDatasetRowEntityIds(dataset: EntityDataset, surveyId: String): List<String> =
  remember(dataset.rows, dataset.keyProperty, dataset.id, dataset.kind, surveyId) {
    dataset.rows.map { row ->
      if (RecordIds.isUuid(row.key)) row.key
      else SurveyEditorDerivation.entityIdOf(dataset, row, surveyId)
    }
  }

// Placeholder slots map to "" so PagedEntityTableCache skips fetching collapsed group columns.
private fun datasetSlotRuntimeKeys(
  displaySlots: List<GroupedTableColumn<DatasetTableColumn>>
): List<String> = displaySlots.map { slot ->
  when (slot) {
    is GroupedTableColumn.Single -> slot.item.runtimeKey
    is GroupedTableColumn.CollapsedGroup -> ""
  }
}

@Composable
private fun ScrollToExpandedDatasetGroupEffect(
  scrollToGroupId: String?,
  groupedLayout: GroupedColumnsLayout<DatasetTableColumn>,
  columnWidths: List<Dp>,
  horizontalScroll: ScrollState,
  onClearScrollTarget: () -> Unit,
) {
  val density = LocalDensity.current
  LaunchedEffect(scrollToGroupId, groupedLayout.displaySlots) {
    val targetId = scrollToGroupId ?: return@LaunchedEffect
    val slotIndex = groupedLayout.firstExpandedSlotIndex(targetId)
    if (slotIndex >= 0) {
      val leadingDp = columnWidths.take(slotIndex).fold(IndexCellWidth) { acc, w -> acc + w }
      val targetPx = with(density) { (leadingDp - 16.dp).coerceAtLeast(0.dp).toPx() }.toInt()
      withFrameNanos {}
      if (horizontalScroll.maxValue < targetPx) {
        withFrameNanos {}
      }
      horizontalScroll.animateScrollTo(targetPx.coerceIn(0, horizontalScroll.maxValue))
      onClearScrollTarget()
    }
  }
}

@Composable
private fun DatasetVirtualTable(
  uiState: SurveyDatasetsUiState,
  actions: DatasetActions,
  dataset: EntityDataset,
  isMap: Boolean,
  displaySlots: List<GroupedTableColumn<DatasetTableColumn>>,
  columnWidths: List<Dp>,
  listState: LazyListState,
  horizontalScroll: ScrollState,
  selectedRow: String?,
  rowIssues: Set<String>,
  rowEntityIds: List<String>,
  tableCache: PagedEntityTableCache?,
  cacheRevision: Int,
  editingCell: Pair<String, String>?,
  onEditingCellChange: (Pair<String, String>?) -> Unit,
  onToggleGroup: (String) -> Unit,
  onSelectRow: (String?) -> Unit,
  onViewportChanged: (IntRange, IntRange) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val selectedIndex =
    remember(dataset.rows, selectedRow) {
      if (selectedRow == null) -1 else dataset.rows.indexOfFirst { it.key == selectedRow }
    }
  VirtualDataTable(
    rowCount = dataset.rows.size,
    rowKey = { dataset.rows[it].key },
    columnWidths = columnWidths,
    listState = listState,
    horizontalScroll = horizontalScroll,
    leadingWidth = IndexCellWidth,
    trailingWidth = (if (isMap) GeometryCellWidth else 0.dp) + IndexCellWidth,
    scrollToRowIndex = selectedIndex,
    onVisibleWindowChanged = if (tableCache != null) onViewportChanged else null,
    modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    emptyContent = { DatasetTableEmptyState(dataset, isMap) },
    leadingHeader = { HeaderCell("#", IndexCellWidth) },
    headerCell = { colIndex, width ->
      DatasetTableHeaderSlot(dataset, displaySlots[colIndex], width, onToggleGroup)
    },
    trailingHeader = { DatasetTableTrailingHeader(isMap) },
    rowModifier = { rowIndex ->
      val selected = dataset.rows[rowIndex].key == selectedRow
      Modifier.background(if (selected) colors.secondaryContainer else Color.Transparent)
    },
    leadingCell = { rowIndex ->
      val row = dataset.rows[rowIndex]
      val selected = row.key == selectedRow
      RowIndexCell(
        index = rowIndex,
        selected = selected,
        hasIssue = row.key in rowIssues,
        onClick = { onSelectRow(if (selected) null else row.key) },
      )
    },
    cell = { rowIndex, colIndex, width ->
      DatasetTableCellSlot(
        uiState = uiState,
        actions = actions,
        dataset = dataset,
        rowIndex = rowIndex,
        colIndex = colIndex,
        slot = displaySlots[colIndex],
        entityId = rowEntityIds[rowIndex],
        width = width,
        selectedRow = selectedRow,
        editingCell = editingCell,
        onEditingCellChange = onEditingCellChange,
        onSelectRow = onSelectRow,
        tableCache = tableCache,
        cacheRevision = cacheRevision,
        onToggleGroup = onToggleGroup,
      )
    },
    trailingCell = { rowIndex ->
      DatasetTableTrailingSlot(
        dataset = dataset,
        row = dataset.rows[rowIndex],
        isMap = isMap,
        isReadOnly = uiState.isReadOnly,
        selectedRow = selectedRow,
        editingCell = editingCell,
        onEditingCellChange = onEditingCellChange,
        onSelectRow = onSelectRow,
        actions = actions,
      )
    },
  )
}

@Composable
private fun DatasetTableTrailingHeader(isMap: Boolean) {
  if (isMap) {
    HeaderCell(stringResource(Res.string.surveyeditor_dataset_column_geometry), GeometryCellWidth)
  }
  HeaderCell("", IndexCellWidth)
}

@Composable
private fun DatasetTableTrailingSlot(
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
private fun DatasetTableHeaderSlot(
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
private fun DatasetTableCellSlot(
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
private fun DatasetTableEmptyState(dataset: EntityDataset, isMap: Boolean) {
  Text(
    stringResource(
      when {
        dataset.isGenerated -> Res.string.surveyeditor_dataset_empty_sample_plots
        isMap -> Res.string.surveyeditor_dataset_empty_features
        else -> Res.string.surveyeditor_dataset_empty_rows
      }
    ),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(12.dp),
  )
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
private fun RowsTableToolbar(
  isMap: Boolean,
  canAddRow: Boolean,
  groups: List<ColumnPrefixGroup<DatasetTableColumn>>,
  expandedGroupIds: Set<String>,
  onToggleGroup: (ColumnPrefixGroup<DatasetTableColumn>) -> Unit,
  onAddRow: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      stringResource(
        if (isMap) Res.string.surveyeditor_dataset_features
        else Res.string.surveyeditor_dataset_rows
      ),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
    )
    ColumnPrefixGroupChipsRow(
      groups = groups,
      expandedGroupIds = expandedGroupIds,
      onToggle = onToggleGroup,
      modifier = Modifier.weight(1f),
    )
    if (groups.isEmpty()) Spacer(Modifier.weight(1f))
    if (canAddRow) {
      TextButton(onClick = onAddRow) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(
          stringResource(
            if (isMap) Res.string.surveyeditor_dataset_add_feature
            else Res.string.surveyeditor_dataset_add_row
          )
        )
      }
    }
  }
}

@Composable
private fun DatasetIssuesBanner(issues: List<DatasetIssueText>, onSelectRow: (String?) -> Unit) {
  val colors = MaterialTheme.colorScheme
  Surface(
    color = colors.errorContainer,
    contentColor = colors.onErrorContainer,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(max = 112.dp),
  ) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(10.dp)) {
      issues.take(6).forEach { issue ->
        Text(
          "• ${issue.text}",
          style = MaterialTheme.typography.bodySmall,
          modifier =
            if (issue.rowKey != null) Modifier.clickable { onSelectRow(issue.rowKey) }
            else Modifier,
        )
      }
      if (issues.size > 6) {
        Text(
          pluralStringResource(
            Res.plurals.surveyeditor_dataset_more_issues,
            issues.size - 6,
            issues.size - 6,
          ),
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

@Composable
private fun RowIndexCell(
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
