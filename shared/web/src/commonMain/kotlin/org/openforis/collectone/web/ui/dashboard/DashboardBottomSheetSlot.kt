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
package org.openforis.collectone.web.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import org.openforis.collectone.app.ui.dashboard.DashboardExportsUiState
import org.openforis.collectone.app.ui.dashboard.DashboardUiState
import org.openforis.collectone.web.ui.dashboard.datatable.DashboardDataTablesPanel

/**
 * Gap on either side of the bottom panel, to the map area's edges or the floating card: wide enough
 * to clear the left-hand panel's collapse tab, so the two don't overlap.
 */
internal val DashboardBottomPanelGutter = DashboardSidePanelTabWidth + 4.dp

/** Hosts the dashboard's bottom sheet slot: the collapsible data tables panel. */
@Composable
internal fun DashboardBottomSheetSlot(
  hasTables: Boolean,
  dashboard: DashboardUiState,
  activeSurveyId: String,
  exports: DashboardExportsUiState,
  actions: WebDashboardActions,
  selectedEntityId: String?,
  expandedTableHeight: Dp,
  isLoading: Boolean,
) {
  Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
    AnimatedVisibility(
      visible = hasTables,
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
  }
}
