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

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.web.domain.model.ColumnPrefixGroup
import org.openforis.collectone.web.domain.model.PagedEntityTableCache
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_dataset_add_feature
import org.openforis.collectone.web.resources.surveyeditor_dataset_add_row
import org.openforis.collectone.web.resources.surveyeditor_dataset_features
import org.openforis.collectone.web.resources.surveyeditor_dataset_more_issues
import org.openforis.collectone.web.resources.surveyeditor_dataset_rows
import org.openforis.collectone.web.ui.common.table.ColumnPrefixGroupChipsRow
import org.openforis.collectone.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDatasetsUiState

internal data class DatasetTableColumn(
  val property: EntityProperty,
  val runtimeKey: String,
  val isRemoteOnly: Boolean = false,
)

/** A dataset issue in the UI language, optionally tied to the row with [rowKey]. */
internal data class DatasetIssueText(val text: String, val rowKey: String?)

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
        data =
          DatasetTableData(
            uiState = uiState,
            actions = actions,
            dataset = dataset,
            isMap = isMap,
            tableCache = tableCache,
            cacheRevision = cacheRevision,
          ),
        layout =
          DatasetTableLayout(
            displaySlots = displaySlots,
            columnWidths = columnWidths,
            listState = listState,
            horizontalScroll = horizontalScroll,
            rowIssues = rowIssues,
            rowEntityIds = rowEntityIds,
          ),
        interaction =
          DatasetTableInteraction(
            selectedRow = selectedRow,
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
          ),
      )
    }
  }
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
