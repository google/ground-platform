/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.ui.dashboard.datatable

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.ui.dashboard.DashboardUiState
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.domain.model.GroupedColumnsLayout
import org.openforis.collectone.v2.web.domain.model.GroupedTableColumn
import org.openforis.collectone.v2.web.domain.model.PagedEntityTableCache
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_no_rows_yet
import org.openforis.collectone.v2.web.ui.common.table.VirtualDataTable

internal const val DASHBOARD_FIXED_COLUMN_COUNT = 4

@Composable
internal fun DashboardDataTableView(
  tab: DashboardDatasetTab,
  uiState: DashboardUiState,
  tableCache: PagedEntityTableCache?,
  groupedProperties: GroupedColumnsLayout<String>,
  scrollToGroupId: String?,
  onClearScrollToGroup: () -> Unit,
  onToggleGroup: (String) -> Unit,
  selectedEntityId: String?,
  onRowClick: (DashboardDataTableRow) -> Unit,
  isLoading: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  val cacheRevision by (tableCache?.revision?.collectAsState() ?: remember { mutableStateOf(0) })
  val propSlots = groupedProperties.displaySlots
  val entityIds = remember(tab.entities) { tab.entities.map { it.id } }
  // Collapsed placeholder slots map to "" so PagedEntityTableCache skips fetching collapsed fields.
  val slotPropertyKeys = remember(propSlots) { dashboardSlotPropertyKeys(propSlots) }
  val (columnWidths, onResizeColumn) = rememberDashboardColumnWidths(tab, propSlots)
  val listState = remember(tab.id) { LazyListState() }
  val horizontalScroll = rememberScrollState()
  val selectedRowIndex =
    remember(tab.entities, selectedEntityId) {
      if (selectedEntityId == null) -1 else tab.entities.indexOfFirst { it.id == selectedEntityId }
    }
  ScrollToExpandedDashboardGroupEffect(
    scrollToGroupId = scrollToGroupId,
    groupedProperties = groupedProperties,
    columnWidths = columnWidths,
    horizontalScroll = horizontalScroll,
    onClearScrollToGroup = onClearScrollToGroup,
  )

  VirtualDataTable(
    rowCount = tab.entities.size,
    rowKey = { tab.entities[it].id },
    columnWidths = columnWidths,
    listState = listState,
    horizontalScroll = horizontalScroll,
    headerBackground = MaterialTheme.colorScheme.surfaceContainerLowest,
    showHeaderDivider = true,
    scrollToRowIndex = selectedRowIndex,
    onVisibleWindowChanged =
      tableCache?.let { cache ->
        { rowRange, colRange ->
          dashboardPropertyColumnRange(colRange, slotPropertyKeys.size)?.let { propRange ->
            cache.onViewportChanged(
              scope = scope,
              rowRange = rowRange,
              colRange = propRange,
              rowEntityIds = entityIds,
              columnKeys = slotPropertyKeys,
            )
          }
        }
      },
    modifier = modifier,
    emptyContent = { DashboardTableEmptyContent(isLoading) },
    headerCell = { index, width ->
      DashboardTableHeaderSlot(
        index = index,
        propSlot = propSlots.getOrNull(index - DASHBOARD_FIXED_COLUMN_COUNT),
        width = width,
        onToggleGroup = onToggleGroup,
        onResize = { newWidth -> onResizeColumn(index, newWidth) },
      )
    },
    rowModifier = { rowIndex ->
      dashboardRowModifier(tab.entities[rowIndex], rowIndex, selectedEntityId, onRowClick)
    },
    cell = { rowIndex, colIndex, width ->
      DashboardTableBodySlot(
        entity = tab.entities[rowIndex],
        rowIndex = rowIndex,
        colIndex = colIndex,
        propSlot = propSlots.getOrNull(colIndex - DASHBOARD_FIXED_COLUMN_COUNT),
        width = width,
        selectedEntityId = selectedEntityId,
        uiState = uiState,
        tableCache = tableCache,
        cacheRevision = cacheRevision,
        onToggleGroup = onToggleGroup,
      )
    },
  )
}

private fun dashboardSlotPropertyKeys(propSlots: List<GroupedTableColumn<String>>): List<String> =
  propSlots.map { slot ->
    when (slot) {
      is GroupedTableColumn.Single -> slot.item
      is GroupedTableColumn.CollapsedGroup -> ""
    }
  }

private fun dashboardPropertyColumnRange(colRange: IntRange, slotCount: Int): IntRange? {
  if (slotCount == 0) return null
  val propStart = (colRange.first - DASHBOARD_FIXED_COLUMN_COUNT).coerceAtLeast(0)
  val propEnd = colRange.last - DASHBOARD_FIXED_COLUMN_COUNT
  if (propEnd < propStart) return null
  return propStart..propEnd.coerceAtMost(slotCount - 1)
}

@Composable
private fun ScrollToExpandedDashboardGroupEffect(
  scrollToGroupId: String?,
  groupedProperties: GroupedColumnsLayout<String>,
  columnWidths: List<Dp>,
  horizontalScroll: androidx.compose.foundation.ScrollState,
  onClearScrollToGroup: () -> Unit,
) {
  val density = LocalDensity.current
  LaunchedEffect(scrollToGroupId, groupedProperties.displaySlots) {
    val targetId = scrollToGroupId ?: return@LaunchedEffect
    val propIdx = groupedProperties.firstExpandedSlotIndex(targetId)
    if (propIdx >= 0) {
      val colIdx = DASHBOARD_FIXED_COLUMN_COUNT + propIdx
      val leadingDp = columnWidths.take(colIdx).fold(0.dp) { acc, w -> acc + w }
      val targetPx = with(density) { (leadingDp - 24.dp).coerceAtLeast(0.dp).toPx() }.toInt()
      withFrameNanos {}
      if (horizontalScroll.maxValue < targetPx) {
        withFrameNanos {}
      }
      horizontalScroll.animateScrollTo(targetPx.coerceIn(0, horizontalScroll.maxValue))
      onClearScrollToGroup()
    }
  }
}

@Composable
private fun DashboardTableEmptyContent(isLoading: Boolean) {
  if (isLoading) {
    Box(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator()
    }
  } else {
    Text(
      text = stringResource(Res.string.web_no_rows_yet),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(16.dp),
    )
  }
}

@Composable
private fun dashboardRowModifier(
  entity: GeospatialEntityItem,
  rowIndex: Int,
  selectedEntityId: String?,
  onRowClick: (DashboardDataTableRow) -> Unit,
): Modifier {
  val isSelected = entity.id == selectedEntityId
  val rowColor =
    when {
      isSelected -> MaterialTheme.colorScheme.secondaryContainer
      rowIndex % 2 == 1 -> MaterialTheme.colorScheme.surfaceContainer
      else -> Color.Transparent
    }
  return Modifier.fillMaxWidth().background(rowColor).clickable {
    onRowClick(
      DashboardDataTableRow(
        id = entity.id,
        cells = emptyList(),
        isSelected = isSelected,
        entity = entity,
      )
    )
  }
}
