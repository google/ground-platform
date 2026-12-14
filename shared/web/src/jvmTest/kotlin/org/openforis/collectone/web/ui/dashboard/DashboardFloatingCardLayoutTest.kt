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
import androidx.compose.ui.test.onNodeWithText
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
import org.openforis.collectone.web.ui.common.WebFormPanelWidth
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

  @Test
  fun dataCollectionMode_collapsesSidePanel_hidesTable_andRestoresOnExit() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      val state = WebAppState(dataHolder = sampleDataHolder())
      assertTrue(state.viewModels.dashboard.uiState.value.layout.isSidePanelExpanded)
      state.viewModels.dataCollection.launchFormForEntity(
        entityId = "0000000a-56d7-5c1d-9457-7457267120a3",
        formId = "form-shade-canopy-audit",
      )
      showDashboard(state)

      // Entering data collection mode auto-collapses the left-hand side panel and hides the
      // data table.
      assertFalse(state.viewModels.dashboard.uiState.value.layout.isSidePanelExpanded)
      onNodeWithContentDescription("Close form").assertExists()
      onNodeWithTag(DASHBOARD_DATA_TABLES_PANEL_TAG).assertDoesNotExist()
      val openCard = bounds(DASHBOARD_RIGHT_CARD_TAG)
      assertEquals(WebFormPanelWidth, openCard.right - openCard.left)

      // Collapsing the form card docks it into a compact pill without discarding answers.
      onNodeWithContentDescription("Collapse form").performClick()
      waitForIdle()
      assertFalse(state.viewModels.dashboard.uiState.value.layout.isDetailsPanelExpanded)
      assertTrue(state.viewModels.dataCollection.uiState.value.isDataCollectionFormOpen)
      onNodeWithTag(DASHBOARD_RIGHT_CARD_TAG).assertDoesNotExist()
      onNodeWithContentDescription("Expand form").assertExists()

      // Clicking the docked form pill re-expands the form.
      onNodeWithContentDescription("Expand form").performClick()
      waitForIdle()
      assertTrue(state.viewModels.dashboard.uiState.value.layout.isDetailsPanelExpanded)
      onNodeWithTag(DASHBOARD_RIGHT_CARD_TAG).assertExists()

      // Attempting to close the form warns and asks for confirmation; "Keep editing" keeps it open.
      onNodeWithContentDescription("Close form").performClick()
      waitForIdle()
      onNodeWithText("Discard form responses?").assertExists()
      onNodeWithText("Keep editing").performClick()
      waitForIdle()
      onNodeWithText("Discard form responses?").assertDoesNotExist()
      assertTrue(state.viewModels.dataCollection.uiState.value.isDataCollectionFormOpen)

      // Confirming "Discard" closes the form, restores the normal table, and re-expands the left
      // side panel (since it was open before starting data collection).
      onNodeWithContentDescription("Close form").performClick()
      waitForIdle()
      onNodeWithText("Discard").performClick()
      waitForIdle()
      assertFalse(state.viewModels.dataCollection.uiState.value.isDataCollectionFormOpen)
      assertTrue(state.viewModels.dashboard.uiState.value.layout.isSidePanelExpanded)
      onNodeWithTag(DASHBOARD_DATA_TABLES_PANEL_TAG).assertExists()
    }

  @Test
  fun dataCollectionMode_warnsWhenNavigatingAwayViaToolbarOrFeatureSelection() =
    runDesktopComposeUiTest(width = 1440, height = 900) {
      val state = WebAppState(dataHolder = sampleDataHolder())
      val entities = state.viewModels.dataCollection.uiState.value.survey.entities
      val parcel = entities.first { it.id == "0000000a-56d7-5c1d-9457-7457267120a3" }
      val otherEntity = entities.first { it.id != parcel.id }
      val navigation = RecordingPageNavigation()
      state.viewModels.dataCollection.launchFormForEntity(
        entityId = parcel.id,
        formId = "form-shade-canopy-audit",
      )
      setContent {
        AppTheme {
          ProvideWebSession(state) {
            WebDashboardDestination(web = state, navigation = navigation, onSignOut = {})
          }
        }
      }
      waitForIdle()

      // Expanding the left side panel and selecting another feature prompts before leaving.
      state.viewModels.dashboard.expandSidePanel()
      waitForIdle()
      onNodeWithText(otherEntity.label).performClick()
      waitForIdle()
      onNodeWithText("Discard form responses?").assertExists()
      onNodeWithText("Keep editing").performClick()
      waitForIdle()
      assertTrue(state.viewModels.dataCollection.uiState.value.isDataCollectionFormOpen)
      assertEquals(
        parcel.id,
        state.viewModels.dataCollection.uiState.value.selection.selectedEntityId,
      )

      // Confirming discards the form and selects the other feature.
      onNodeWithText(otherEntity.label).performClick()
      waitForIdle()
      onNodeWithText("Discard").performClick()
      waitForIdle()
      assertFalse(state.viewModels.dataCollection.uiState.value.isDataCollectionFormOpen)
      assertEquals(
        otherEntity.id,
        state.viewModels.dataCollection.uiState.value.selection.selectedEntityId,
      )
    }
}
