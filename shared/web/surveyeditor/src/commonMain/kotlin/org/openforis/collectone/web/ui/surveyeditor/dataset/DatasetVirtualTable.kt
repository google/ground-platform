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
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.derivation.RuntimeEntityRows
import org.openforis.collectone.core.ids.RecordIds
import org.openforis.collectone.web.domain.model.GroupedColumnsLayout
import org.openforis.collectone.web.domain.model.GroupedTableColumn
import org.openforis.collectone.web.domain.model.PagedEntityTableCache
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_dataset_empty_features
import org.openforis.collectone.web.resources.surveyeditor_dataset_empty_rows
import org.openforis.collectone.web.resources.surveyeditor_dataset_empty_sample_plots
import org.openforis.collectone.web.ui.common.table.VirtualDataTable
import org.openforis.collectone.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDatasetsUiState

@Composable
internal fun rememberDatasetRowEntityIds(dataset: EntityDataset, surveyId: String): List<String> =
  remember(dataset.rows, dataset.keyProperty, dataset.id, dataset.kind, surveyId) {
    dataset.rows.map { row ->
      if (RecordIds.isUuid(row.key)) row.key
      else RuntimeEntityRows.entityIdOf(dataset, row, surveyId)
    }
  }

// Collapsed group slots map to "" so PagedEntityTableCache skips fetching collapsed group columns.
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

internal data class DatasetTableData(
  val uiState: SurveyDatasetsUiState,
  val actions: DatasetActions,
  val dataset: EntityDataset,
  val isMap: Boolean,
  val tableCache: PagedEntityTableCache?,
  val cacheRevision: Int,
)

internal data class DatasetTableLayout(
  val displaySlots: List<GroupedTableColumn<DatasetTableColumn>>,
  val columnWidths: List<Dp>,
  val listState: LazyListState,
  val horizontalScroll: ScrollState,
  val rowIssues: Set<String>,
  val rowEntityIds: List<String>,
)

internal data class DatasetTableInteraction(
  val selectedRow: String?,
  val editingCell: Pair<String, String>?,
  val onEditingCellChange: (Pair<String, String>?) -> Unit,
  val onToggleGroup: (String) -> Unit,
  val onSelectRow: (String?) -> Unit,
  val onViewportChanged: (IntRange, IntRange) -> Unit,
)

@Composable
internal fun DatasetVirtualTable(
  data: DatasetTableData,
  layout: DatasetTableLayout,
  interaction: DatasetTableInteraction,
) {
  val colors = MaterialTheme.colorScheme
  val dataset = data.dataset
  val selectedRow = interaction.selectedRow
  val selectedIndex =
    remember(dataset.rows, selectedRow) {
      if (selectedRow == null) -1 else dataset.rows.indexOfFirst { it.key == selectedRow }
    }
  VirtualDataTable(
    rowCount = dataset.rows.size,
    rowKey = { dataset.rows[it].key },
    columnWidths = layout.columnWidths,
    listState = layout.listState,
    horizontalScroll = layout.horizontalScroll,
    leadingWidth = IndexCellWidth,
    trailingWidth = (if (data.isMap) GeometryCellWidth else 0.dp) + IndexCellWidth,
    scrollToRowIndex = selectedIndex,
    onVisibleWindowChanged = if (data.tableCache != null) interaction.onViewportChanged else null,
    modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    emptyContent = { DatasetTableEmptyState(dataset, data.isMap) },
    leadingHeader = { HeaderCell("#", IndexCellWidth) },
    headerCell = { colIndex, width ->
      DatasetTableHeaderSlot(
        dataset,
        layout.displaySlots[colIndex],
        width,
        interaction.onToggleGroup,
      )
    },
    trailingHeader = { DatasetTableTrailingHeader(data.isMap) },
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
        hasIssue = row.key in layout.rowIssues,
        onClick = { interaction.onSelectRow(if (selected) null else row.key) },
      )
    },
    cell = { rowIndex, colIndex, width ->
      DatasetTableCellSlot(
        data = data,
        interaction = interaction,
        rowIndex = rowIndex,
        colIndex = colIndex,
        slot = layout.displaySlots[colIndex],
        entityId = layout.rowEntityIds[rowIndex],
        width = width,
      )
    },
    trailingCell = { rowIndex ->
      DatasetTableTrailingSlot(
        dataset = dataset,
        row = dataset.rows[rowIndex],
        isMap = data.isMap,
        isReadOnly = data.uiState.isReadOnly,
        selectedRow = selectedRow,
        editingCell = interaction.editingCell,
        onEditingCellChange = interaction.onEditingCellChange,
        onSelectRow = interaction.onSelectRow,
        actions = data.actions,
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
