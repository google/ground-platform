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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.derivation.RuntimeEntityRows
import org.openforis.collectone.v2.core.ids.RecordIds
import org.openforis.collectone.v2.web.domain.model.GroupedColumnsLayout
import org.openforis.collectone.v2.web.domain.model.GroupedTableColumn
import org.openforis.collectone.v2.web.domain.model.PagedEntityTableCache
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_empty_features
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_empty_rows
import org.openforis.collectone.v2.web.resources.surveyeditor_dataset_empty_sample_plots
import org.openforis.collectone.v2.web.ui.common.table.VirtualDataTable
import org.openforis.collectone.v2.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyDatasetsUiState

@Composable
internal fun rememberDatasetRowEntityIds(dataset: EntityDataset, surveyId: String): List<String> =
  remember(dataset.rows, dataset.keyProperty, dataset.id, dataset.kind, surveyId) {
    dataset.rows.map { row ->
      if (RecordIds.isUuid(row.key)) row.key
      else RuntimeEntityRows.entityIdOf(dataset, row, surveyId)
    }
  }

// Placeholder slots map to "" so PagedEntityTableCache skips fetching collapsed group columns.
internal fun datasetSlotRuntimeKeys(
  displaySlots: List<GroupedTableColumn<DatasetTableColumn>>
): List<String> = displaySlots.map { slot ->
  when (slot) {
    is GroupedTableColumn.Single -> slot.item.runtimeKey
    is GroupedTableColumn.CollapsedGroup -> ""
  }
}

@Composable
internal fun ScrollToExpandedDatasetGroupEffect(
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
internal fun DatasetVirtualTable(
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
