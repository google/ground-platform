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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.v2.web.domain.model.GroupedColumnsLayout
import org.openforis.collectone.v2.web.domain.model.GroupedTableColumn
import org.openforis.collectone.v2.web.domain.model.groupColumnsByCommonPrefix
import org.openforis.collectone.v2.web.ui.common.table.CollapsedColumnGroupWidth

internal class DatasetColumnGroupState(
  val groupedLayout: GroupedColumnsLayout<DatasetTableColumn>,
  val expandedGroupIds: Set<String>,
  val scrollToGroupId: String?,
  val toggle: (groupId: String, scrollOnExpand: Boolean) -> Unit,
  val clearScrollTarget: () -> Unit,
)

@Composable
internal fun rememberDatasetColumnGroupState(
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

internal fun computeDatasetColumnWidths(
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
