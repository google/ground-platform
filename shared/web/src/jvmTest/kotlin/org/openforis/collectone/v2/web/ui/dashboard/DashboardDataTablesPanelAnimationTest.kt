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
package org.openforis.collectone.v2.web.ui.dashboard

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import org.openforis.collectone.v2.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.v2.web.ui.WebAppState
import org.openforis.collectone.v2.web.ui.dashboard.datatable.DashboardDataTablesPanel

/**
 * Collapsing the web dashboard's data table panel must keep the table rows composed while the panel
 * animates down so the header and rows slide down together rather than the rows disappearing
 * immediately.
 */
@OptIn(ExperimentalTestApi::class)
class DashboardDataTablesPanelAnimationTest {

  @Test
  fun collapsingTable_keepsRowsComposedDuringCollapseAnimation() =
    runDesktopComposeUiTest(width = 1200, height = 600) {
      val state = WebAppState(dataHolder = sampleDataHolder())
      state.viewModels.dashboard.updateDashboardTableExpanded(true)
      val firstRowLabel =
        state.viewModels.dataCollection.uiState.value.survey.entities.first().label

      setContent {
        val uiState by state.viewModels.dashboard.uiState.collectAsState()
        val exports by state.viewModels.dashboardExports.uiState.collectAsState()
        MaterialTheme {
          DashboardDataTablesPanel(
            uiState = uiState,
            exports = exports,
            actions = state.viewModels.dashboard,
            exportActions = state.viewModels.dashboardExports,
            selectedEntityId = null,
            onRowClick = {},
            expandedTableHeight = 240.dp,
          )
        }
      }
      waitForIdle()
      onNodeWithText(firstRowLabel).assertExists()

      mainClock.autoAdvance = false
      onNodeWithContentDescription("Collapse table").performClick()
      assertFalse(state.viewModels.dashboard.uiState.value.layout.isDashboardTableExpanded)

      // Advance partway through the collapse animation: rows must still be composed as the panel
      // slides down.
      mainClock.advanceTimeByFrame()
      mainClock.advanceTimeBy(64)
      onNodeWithText(firstRowLabel).assertExists()

      // Once the collapse animation finishes, the table body uncomposes.
      mainClock.advanceTimeBy(1_000)
      mainClock.autoAdvance = true
      waitForIdle()
      onNodeWithText(firstRowLabel).assertDoesNotExist()
    }
}
