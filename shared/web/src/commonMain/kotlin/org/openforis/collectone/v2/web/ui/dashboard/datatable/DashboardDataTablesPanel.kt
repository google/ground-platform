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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.app.domain.model.EntityPresentationPropertyKeys
import org.openforis.collectone.v2.app.ui.dashboard.DashboardExportActions
import org.openforis.collectone.v2.app.ui.dashboard.DashboardExportsUiState
import org.openforis.collectone.v2.app.ui.dashboard.DashboardTableActions
import org.openforis.collectone.v2.app.ui.dashboard.DashboardUiState
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.domain.model.GroupedColumnsLayout
import org.openforis.collectone.v2.web.domain.model.PagedEntityTableCache
import org.openforis.collectone.v2.web.ui.common.table.VirtualDataTable

/** Test tag of the dashboard's bottom data table panel ([DashboardDataTablesPanel]). */
internal const val DASHBOARD_DATA_TABLES_PANEL_TAG = "dashboard-data-tables-panel"

/**
 * Collapsible panel over the bottom of the map with one tab per entity dataset (
 * [DashboardDataTable]) in [uiState], with the row of [selectedEntityId] highlighted. It stays
 * collapsed until the user expands it (▲ toggle, a tab, or the details' "Show in table" button),
 * and follows the selected entity's dataset. Each tab's export choices come from [exports]. Tab,
 * expand, and collapse intents go to [actions] and exports to [exportActions]; clicking a row
 * reports it through [onRowClick].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DashboardDataTablesPanel(
  uiState: DashboardUiState,
  exports: DashboardExportsUiState,
  actions: DashboardTableActions,
  exportActions: DashboardExportActions,
  selectedEntityId: String?,
  onRowClick: (DashboardDataTableRow) -> Unit,
  expandedTableHeight: Dp,
  activeSurveyId: String = "",
  isLoading: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val tabs =
    remember(uiState.survey.entities) { buildDashboardDatasetTabs(uiState.survey.entities) }
  if (tabs.isEmpty()) return

  val isExpanded = uiState.layout.isDashboardTableExpanded
  val selectedIndex =
    tabs.indexOfFirst { it.datasetId == uiState.layout.dashboardTableDatasetId }.coerceAtLeast(0)
  val activeTab = tabs[selectedIndex]
  val expandedFraction by
    animateFloatAsState(
      targetValue = if (isExpanded) 1f else 0f,
      label = "tableExpandedFraction",
    )
  val isTableShown = expandedFraction > 0f
  val tableCache =
    if (isTableShown) {
      rememberDashboardTableCache(
        activeSurveyId,
        activeTab.datasetId,
        exportActions.tableRepository(),
      )
    } else {
      null
    }
  val remoteSchema by (tableCache?.schema?.collectAsState() ?: remember { mutableStateOf(null) })
  val propertyColumns =
    remember(activeTab.localPropertyKeys, remoteSchema) {
      mergeDashboardPropertyColumns(activeTab.localPropertyKeys, remoteSchema?.propertyKeys)
    }
  val groupState = rememberDashboardColumnGroupState(activeTab.id, propertyColumns)

  Surface(
    modifier = modifier.fillMaxWidth().testTag(DASHBOARD_DATA_TABLES_PANEL_TAG),
    shape =
      MaterialTheme.shapes.large.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)),
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shadowElevation = 6.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      DashboardDataTablesHeader(
        tabs = tabs,
        selectedIndex = selectedIndex,
        activeTab = activeTab,
        uiState = uiState,
        selectedEntityId = selectedEntityId,
        isExpanded = isExpanded,
        columnGroups = groupState.groupedProperties.groups,
        expandedGroupIds = groupState.expandedGroupIds,
        onToggleGroup = { group -> groupState.toggle(group.id, true) },
        exportOptions = exports.exportOptions[activeTab.datasetId],
        actions = actions,
        exportActions = exportActions,
      )
      if (isTableShown) {
        DashboardDataTablesBody(
          tableHeight = expandedTableHeight * expandedFraction,
          expandedTableHeight = expandedTableHeight,
          activeTab = activeTab,
          uiState = uiState,
          tableCache = tableCache,
          groupedProperties = groupState.groupedProperties,
          scrollToGroupId = groupState.scrollToGroupId,
          onClearScrollToGroup = groupState.clearScrollTarget,
          onToggleGroup = { groupId -> groupState.toggle(groupId, false) },
          selectedEntityId = selectedEntityId,
          onRowClick = onRowClick,
          isLoading = isLoading,
        )
      }
    }
  }
}

private fun mergeDashboardPropertyColumns(
  localPropertyKeys: List<String>,
  remotePropertyKeys: List<String>?,
): List<String> {
  val seen = LinkedHashSet<String>(localPropertyKeys)
  remotePropertyKeys.orEmpty().forEach { key ->
    if (key !in EntityPresentationPropertyKeys) seen += key
  }
  return seen.toList()
}

@Composable
private fun DashboardDataTablesBody(
  tableHeight: Dp,
  expandedTableHeight: Dp,
  activeTab: DashboardDatasetTab,
  uiState: DashboardUiState,
  tableCache: PagedEntityTableCache?,
  groupedProperties: GroupedColumnsLayout<String>,
  scrollToGroupId: String?,
  onClearScrollToGroup: () -> Unit,
  onToggleGroup: (String) -> Unit,
  selectedEntityId: String?,
  onRowClick: (DashboardDataTableRow) -> Unit,
  isLoading: Boolean,
) {
  Box(modifier = Modifier.fillMaxWidth().height(tableHeight).clipToBounds()) {
    Column(
      modifier =
        Modifier.wrapContentHeight(Alignment.Top, unbounded = true)
          .fillMaxWidth()
          .height(expandedTableHeight)
    ) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      DashboardDataTableView(
        tab = activeTab,
        uiState = uiState,
        tableCache = tableCache,
        groupedProperties = groupedProperties,
        scrollToGroupId = scrollToGroupId,
        onClearScrollToGroup = onClearScrollToGroup,
        onToggleGroup = onToggleGroup,
        selectedEntityId = selectedEntityId,
        onRowClick = onRowClick,
        isLoading = isLoading,
        modifier = Modifier.fillMaxWidth().weight(1f),
      )
    }
  }
}

/**
 * 2D-virtualized spreadsheet view of a [DashboardDatasetTab] powered by [VirtualDataTable] and
 * [PagedEntityTableCache]. Only visible rows and visible columns are composed, and remote property
 * tiles (including all `whisp_*` enrichment fields) lazy-load on scroll with bounded LRU eviction.
 */
@Composable
private fun rememberDashboardTableCache(
  surveyId: String,
  datasetId: String,
  tableRepo: org.openforis.collectone.v2.app.domain.repository.EntityTableRepository?,
): PagedEntityTableCache? {
  val lazyRepo = tableRepo?.takeIf { it.isLazyLoadingEnabled }
  val hasIds = surveyId.isNotBlank() && datasetId.isNotBlank()
  val tableCache =
    remember(surveyId, datasetId, lazyRepo, hasIds) {
      if (lazyRepo != null && hasIds) PagedEntityTableCache(surveyId, datasetId, lazyRepo) else null
    }
  DisposableEffect(tableCache) { onDispose { tableCache?.clear() } }
  LaunchedEffect(tableCache) { tableCache?.ensureSchemaLoaded(this) }
  return tableCache
}
