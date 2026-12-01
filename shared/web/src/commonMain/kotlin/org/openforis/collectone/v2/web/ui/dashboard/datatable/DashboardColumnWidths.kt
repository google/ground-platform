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

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.web.domain.model.GroupedTableColumn
import org.openforis.collectone.v2.web.ui.common.table.CollapsedColumnGroupWidth

/** Width of the [DASHBOARD_STATUS_COLUMN], which holds a compact status chip. */
private val DashboardStatusColumnWidth = 140.dp

private const val DASHBOARD_WIDTH_SAMPLE_ROWS = 20

private fun estimateDashboardSlotWidth(
  colIndex: Int,
  slot: GroupedTableColumn<String>?,
  entities: List<GeospatialEntityItem>,
  totalSlots: Int,
): Dp {
  if (colIndex == 0) return DashboardStatusColumnWidth
  if (slot is GroupedTableColumn.CollapsedGroup) return CollapsedColumnGroupWidth
  val sample = entities.take(DASHBOARD_WIDTH_SAMPLE_ROWS)
  val columnName =
    when (colIndex) {
      1 -> DASHBOARD_LABEL_COLUMN
      2 -> "Submissions"
      3 -> DASHBOARD_GEO_ID_COLUMN
      else -> (slot as? GroupedTableColumn.Single)?.item.orEmpty()
    }
  val maxSampleChars =
    sample.maxOfOrNull { entity ->
      when (colIndex) {
        1 -> entity.label.length
        2 -> entity.submissionCount.toString().length
        3 -> entity.geoId.length
        else -> entity.properties[columnName]?.length ?: 0
      }
    } ?: 0
  val maxChars = maxOf(columnName.length, maxSampleChars)
  val extra = if (slot is GroupedTableColumn.Single && slot.isGroupStart) 24f else 0f
  val minWidth = if (colIndex == 1) 160.dp else 110.dp
  val maxWidthCap = if (colIndex == totalSlots - 1) 420.dp else 320.dp
  return (maxChars * 7.2f + 32f + extra).dp.coerceIn(minWidth, maxWidthCap)
}

@Composable
internal fun rememberDashboardColumnWidths(
  tab: DashboardDatasetTab,
  propSlots: List<GroupedTableColumn<String>>,
): Pair<List<Dp>, (Int, Dp) -> Unit> {
  val totalColumns = DASHBOARD_FIXED_COLUMN_COUNT + propSlots.size
  val defaultColumnWidths =
    remember(tab.id, propSlots, tab.entities) {
      List(totalColumns) { idx ->
        val slot = propSlots.getOrNull(idx - DASHBOARD_FIXED_COLUMN_COUNT)
        estimateDashboardSlotWidth(idx, slot, tab.entities, totalColumns)
      }
    }
  val customColumnWidths =
    remember(tab.id) { androidx.compose.runtime.mutableStateMapOf<String, Dp>() }
  val slotKeys =
    remember(propSlots) {
      listOf("fixed:0", "fixed:1", "fixed:2", "fixed:3") + propSlots.map { it.slotKey }
    }
  val columnWidths =
    defaultColumnWidths.indices.map { idx ->
      customColumnWidths[slotKeys[idx]] ?: defaultColumnWidths[idx]
    }
  return columnWidths to { index, newWidth -> customColumnWidths[slotKeys[index]] = newWidth }
}
