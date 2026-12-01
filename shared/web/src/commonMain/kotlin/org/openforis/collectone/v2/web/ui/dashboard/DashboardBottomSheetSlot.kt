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
package org.openforis.collectone.v2.web.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.app.ui.dashboard.DashboardExportsUiState
import org.openforis.collectone.v2.app.ui.dashboard.DashboardUiState
import org.openforis.collectone.v2.web.ui.dashboard.datatable.DashboardDataTablesPanel
import org.openforis.collectone.v2.web.ui.timeseries.TimeSeriesUiState

/**
 * Gap on either side of the bottom panel, to the map area's edges or the floating card: wide enough
 * to clear the left-hand panel's collapse tab, so the two don't overlap.
 */
internal val DashboardBottomPanelGutter = DashboardSidePanelTabWidth + 4.dp

/**
 * Hosts the dashboard's bottom sheet slot: either the collapsible data tables panel or, once
 * triggered from the right-hand place card, the dedicated time series bottom sheet.
 */
@Composable
internal fun DashboardBottomSheetSlot(
  hasTables: Boolean,
  isFormOpen: Boolean,
  isTimeSeriesOpen: Boolean,
  isTimeSeriesExpanded: Boolean,
  dashboard: DashboardUiState,
  activeSurveyId: String,
  exports: DashboardExportsUiState,
  actions: WebDashboardActions,
  selectedEntityId: String?,
  expandedTableHeight: Dp,
  isLoading: Boolean,
  timeSeries: TimeSeriesUiState,
) {
  Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
    AnimatedVisibility(
      visible = hasTables && !isTimeSeriesOpen,
      enter = fadeIn(),
      exit = fadeOut(),
    ) {
      // The same gutter on both sides, whether or not the card is open.
      DashboardDataTablesPanel(
        uiState = dashboard,
        exports = exports,
        actions = actions.dashboard,
        exportActions = actions.exports,
        selectedEntityId = selectedEntityId,
        onRowClick = { row -> actions.map.selectEntity(row.id) },
        expandedTableHeight = expandedTableHeight,
        activeSurveyId = activeSurveyId,
        isLoading = isLoading,
        modifier = Modifier.padding(horizontal = DashboardBottomPanelGutter),
      )
    }
    AnimatedVisibility(
      visible = isTimeSeriesOpen,
      enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
      exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
      DashboardTimeSeriesSheet(
        timeSeries = timeSeries,
        actions = actions.timeSeries,
        isExpanded = isTimeSeriesExpanded,
        onToggleExpanded = { actions.dashboard.toggleTimeSeriesExpanded() },
        onClose = if (isFormOpen) null else ({ actions.dashboard.closeTimeSeries() }),
        expandedHeight = expandedTableHeight,
        modifier = Modifier.padding(horizontal = DashboardBottomPanelGutter),
      )
    }
  }
}
