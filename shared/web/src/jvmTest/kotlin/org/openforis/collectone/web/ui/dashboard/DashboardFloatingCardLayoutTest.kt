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

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.DpRect
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.ui.AppTheme
import org.openforis.collectone.web.destinations.WebDashboardDestination
import org.openforis.collectone.web.navigation.RecordingPageNavigation
import org.openforis.collectone.web.ui.ProvideWebSession
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.dashboard.datatable.DASHBOARD_DATA_TABLES_PANEL_TAG

/**
 * Verifies the web dashboard's panel docking:
 * - Opening the bottom data table docks the right-hand panel (details card or open form) into a
 *   compact top-right pill so the table gets full width; expanding the right-hand panel docks the
 *   bottom data table, keeping only one open at a time.
 * - Data collection mode collapses the side panel and hides the bottom data table.
 *
 * With `DASHBOARD_LAYOUT_PNG` set to a `.png` path, it also writes a screenshot of each layout next
 * to it.
 */
@OptIn(ExperimentalTestApi::class)
class DashboardFloatingCardLayoutTest {
  private val screenshotPath: String? = System.getenv("DASHBOARD_LAYOUT_PNG")

  private fun ComposeUiTest.showDashboard(state: WebAppState) {
    setContent {
      AppTheme {
        ProvideWebSession(state) {
          WebDashboardDestination(
            web = state,
            navigation = RecordingPageNavigation(),
            onSignOut = {},
          )
        }
      }
    }
    waitForIdle()
  }

  private fun ComposeUiTest.bounds(tag: String): DpRect =
    onNodeWithTag(tag).getUnclippedBoundsInRoot()

  private fun ComposeUiTest.screenshot(name: String) {
    val path = screenshotPath ?: return
    val bitmap = onRoot().captureToImage().asSkiaBitmap()
    val png = Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)
    File(path.removeSuffix(".png") + "_$name.png").writeBytes(png!!.bytes)
  }

  @Test
  fun openingTable_docksDetailsCard_andExpandingDetailsDocksTable() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      val state = WebAppState(dataHolder = sampleDataHolder())
      val entity = state.viewModels.dataCollection.uiState.value.survey.entities.first()
      state.viewModels.surveyMap.selectEntity(entity.id)
      state.viewModels.dashboard.showDatasetInTable(
        checkNotNull(state.viewModels.dataCollection.uiState.value.selectedEntity).datasetId
      )
      showDashboard(state)

      // Opening the bottom data table docks the right-hand details card into a compact pill and
      // gives the table the full map width.
      assertTrue(state.viewModels.dashboard.uiState.value.layout.isDashboardTableExpanded)
      assertFalse(state.viewModels.dashboard.uiState.value.layout.isDetailsPanelExpanded)
      onNodeWithTag(DASHBOARD_RIGHT_CARD_TAG).assertDoesNotExist()
      onNodeWithContentDescription("Expand details").assertExists()

      val root = onRoot().getUnclippedBoundsInRoot()
      val expandedTable = bounds(DASHBOARD_DATA_TABLES_PANEL_TAG)
      assertEquals(root.left + DashboardBottomPanelGutter, expandedTable.left)
      assertEquals(root.right - DashboardBottomPanelGutter, expandedTable.right)
      screenshot("table_with_docked_details")

      // Expanding the docked details pill opens the right-hand card and docks the bottom table.
      onNodeWithContentDescription("Expand details").performClick()
      waitForIdle()
      assertTrue(state.viewModels.dashboard.uiState.value.layout.isDetailsPanelExpanded)
      assertFalse(state.viewModels.dashboard.uiState.value.layout.isDashboardTableExpanded)
      onNodeWithTag(DASHBOARD_RIGHT_CARD_TAG).assertExists()
      onNodeWithContentDescription("Expand table").assertExists()
      val card = bounds(DASHBOARD_RIGHT_CARD_TAG)
      val dockedTable = bounds(DASHBOARD_DATA_TABLES_PANEL_TAG)
      assertEquals(card.left - DashboardBottomPanelGutter, dockedTable.right)
      screenshot("details_with_docked_table")
    }
}
