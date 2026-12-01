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

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.TableRows
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.relatedEntityForPropertyValue
import org.openforis.collectone.v2.app.domain.usecase.DatasetExportOptions
import org.openforis.collectone.v2.app.ui.dashboard.DashboardExportActions
import org.openforis.collectone.v2.app.ui.dashboard.DashboardTableActions
import org.openforis.collectone.v2.app.ui.dashboard.DashboardUiState
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Tab
import org.openforis.collectone.v2.web.domain.model.ColumnPrefixGroup
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_collapse_table
import org.openforis.collectone.v2.web.resources.web_expand_table
import org.openforis.collectone.v2.web.resources.web_table_tab_title
import org.openforis.collectone.v2.web.ui.common.table.ColumnPrefixGroupChipsRow
import org.openforis.collectone.v2.web.ui.dashboard.DashboardExportButton
import org.openforis.collectone.v2.web.ui.dashboard.DashboardTableTabsHeight

@Composable
internal fun DashboardDataTablesHeader(
  tabs: List<DashboardDatasetTab>,
  selectedIndex: Int,
  activeTab: DashboardDatasetTab,
  uiState: DashboardUiState,
  selectedEntityId: String?,
  isExpanded: Boolean,
  columnGroups: List<ColumnPrefixGroup<String>>,
  expandedGroupIds: Set<String>,
  onToggleGroup: (ColumnPrefixGroup<String>) -> Unit,
  exportOptions: DatasetExportOptions?,
  actions: DashboardTableActions,
  exportActions: DashboardExportActions,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth().height(DashboardTableTabsHeight).padding(start = 16.dp, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = Icons.Outlined.TableRows,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(8.dp))
    DashboardDatasetTabBar(
      tabs = tabs,
      selectedIndex = selectedIndex,
      actions = actions,
      modifier = Modifier.weight(1f),
    )
    if (isExpanded && columnGroups.isNotEmpty()) {
      ColumnPrefixGroupChipsRow(
        groups = columnGroups,
        expandedGroupIds = expandedGroupIds,
        onToggle = onToggleGroup,
        modifier = Modifier.widthIn(max = 360.dp).padding(horizontal = 8.dp),
      )
    }
    DashboardExportButton(
      datasetId = activeTab.datasetId,
      buildLocalCsvTable = {
        buildSingleDashboardCsvTable(activeTab.entities, selectedEntityId, uiState)
      },
      buildCsvTableFromEntities = { fullEntities ->
        buildSingleDashboardCsvTable(fullEntities, selectedEntityId, uiState)
      },
      options = exportOptions,
      actions = exportActions,
    )
    IconButton(onClick = { actions.toggleDashboardTableExpanded() }) {
      Icon(
        imageVector =
          if (isExpanded) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowUp,
        contentDescription =
          stringResource(
            if (isExpanded) Res.string.web_collapse_table else Res.string.web_expand_table
          ),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardDatasetTabBar(
  tabs: List<DashboardDatasetTab>,
  selectedIndex: Int,
  actions: DashboardTableActions,
  modifier: Modifier = Modifier,
) {
  PrimaryScrollableTabRow(
    selectedTabIndex = selectedIndex,
    modifier = modifier,
    containerColor = Color.Transparent,
    edgePadding = 0.dp,
    divider = {},
  ) {
    tabs.forEachIndexed { index, tab ->
      Tab(
        selected = index == selectedIndex,
        onClick = {
          actions.selectDashboardTable(tab.datasetId)
          actions.updateDashboardTableExpanded(true)
        },
        text = {
          Text(
            text = stringResource(Res.string.web_table_tab_title, tab.title, tab.entities.size),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
      )
    }
  }
}

private fun buildSingleDashboardCsvTable(
  entities: List<GeospatialEntityItem>,
  selectedEntityId: String?,
  uiState: DashboardUiState,
): DashboardDataTable =
  buildDashboardDataTables(
      entities = entities,
      selectedEntityId = selectedEntityId,
      relatedLabel = { entity, value ->
        uiState.relatedEntityForPropertyValue(entity, value)?.label
      },
    )
    .first()
