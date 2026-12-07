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
package org.openforis.collectone.app.ui.datacollection

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.domain.model.EntityDatasetFeaturesGroup
import org.openforis.collectone.app.domain.model.StatusFilterChip
import org.openforis.collectone.app.ui.datacollection.searchablelist.BottomSheetSearchableListContent
import org.openforis.collectone.app.ui.session.SurveyRecordsUiStates
import org.openforis.collectone.app.ui.session.TestAppSession
import org.openforis.collectone.app.ui.session.collectSurveyRecordsUiStates
import org.openforis.collectone.app.ui.session.searchableListUiState
import org.openforis.collectone.app.ui.session.surveyBottomSheetUiState
import org.openforis.collectone.core.forms.ui.AppTheme

/**
 * Characterizes the status filter chips of the survey's persistent bottom sheet (mobile) and the
 * web dashboard's side panel list: one row of text-only chips above the datasets, filtering every
 * dataset.
 */
@OptIn(ExperimentalTestApi::class)
class SurveyListStatusFilterUiTest {

  private val session = TestAppSession(sampleDataHolder())

  private fun ComposeUiTest.showSheet(isSidePanel: Boolean = false) {
    setContent {
      AppTheme {
        if (isSidePanel) {
          BottomSheetSearchableListContent(
            uiState =
              collectRecords().searchableListUiState(session.viewModels.surveyMapWayfinding),
            actions = session.searchableListActions,
            modifier = Modifier.fillMaxSize(),
            isSidePanel = true,
          )
        } else {
          SurveyPersistentBottomSheetContent(
            uiState =
              collectRecords().surveyBottomSheetUiState(session.viewModels.surveyMapWayfinding),
            listActions = session.searchableListActions,
            detailsActions = session.entityDetailsActions,
            onReturnToList = session.viewModels.dataCollection::returnToBottomSheetList,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }

  @Test
  fun mobileList_statusFilterChips_filterEveryDatasetAndHideWhenStatusNotUsed() = runComposeUiTest {
    showSheet(isSidePanel = false)
    val listSearch = session.viewModels.listSearch.uiState

    // Chips show the status label only, without its marker symbol.
    onNodeWithText("Pending").assertExists()
    onNodeWithText("In progress").assertExists()
    onNodeWithText("Completed").assertExists()
    onNodeWithText("○ Pending").assertDoesNotExist()
    onNodeWithText("Plot NYR-104 • Kamau Family Parcel").assertExists()
    onNodeWithText("Plot NYR-112 • Kariuki Hillside Parcel").assertExists()
    val notPending = listSearch.value.entities.filter { it.workflowStatus != "Pending" }
    assertTrue(notPending.isNotEmpty())
    // The chips are in one row above the first map layer.
    val pendingChip = onNodeWithText("Pending").getUnclippedBoundsInRoot()
    val completedChip = onNodeWithText("Completed").getUnclippedBoundsInRoot()
    val firstLayer = onNodeWithText(firstMapLayerLabel()).getUnclippedBoundsInRoot()
    assertEquals(pendingChip.top, completedChip.top, "The chips are on one row")
    assertTrue(pendingChip.bottom <= firstLayer.top, "The chips are above the map layers")

    onNodeWithText("Pending").performClick()
    waitForIdle()

    assertEquals("Pending", listSearch.value.selectedStatus)
    onNodeWithText("Plot NYR-112 • Kariuki Hillside Parcel").assertExists()
    // The filter applies to every layer.
    notPending.forEach { onNodeWithText(it.displayTitle).assertDoesNotExist() }

    // Clicking the active status filter chip again clears the filter.
    onNodeWithText("Pending").performClick()
    waitForIdle()

    assertEquals(null, listSearch.value.selectedStatus)
    onNodeWithText("Plot NYR-104 • Kamau Family Parcel").assertExists()

    // Switching to a survey where status is not used hides the status filter chips cleanly.
    session.viewModels.onboarding.openSurvey("00000036-1a1c-5c51-997f-28b67d813aa3")
    waitForIdle()

    onNodeWithText("Pending").assertDoesNotExist()
    onNodeWithText("In progress").assertDoesNotExist()
    onNodeWithText("Completed").assertDoesNotExist()
    onNodeWithText("Primary Forest").assertExists()
  }

  @Test
  fun sidePanel_statusFilterChips_filterEveryDatasetAndHideWhenStatusNotUsed() = runComposeUiTest {
    showSheet(isSidePanel = true)
    val listSearch = session.viewModels.listSearch.uiState

    onNodeWithText("Pending").assertExists()
    onNodeWithText("In progress").assertExists()
    onNodeWithText("Completed").assertExists()
    val notCompleted = listSearch.value.entities.filter { it.workflowStatus != "Completed" }
    assertTrue(notCompleted.isNotEmpty())

    onNodeWithText("Completed").performClick()
    waitForIdle()

    assertEquals("Completed", listSearch.value.selectedStatus)
    onNodeWithText("Plot NYR-104 • Kamau Family Parcel").assertExists()
    notCompleted.forEach { onNodeWithText(it.displayTitle).assertDoesNotExist() }

    session.viewModels.onboarding.openSurvey("00000036-1a1c-5c51-997f-28b67d813aa3")
    waitForIdle()

    onNodeWithText("Pending").assertDoesNotExist()
    onNodeWithText("In progress").assertDoesNotExist()
    onNodeWithText("Completed").assertDoesNotExist()
    onNodeWithText("Primary Forest").assertExists()
  }

  @Test
  fun statusFilterChips_showTextOnlyInOneRowAboveTheDatasets() = runComposeUiTest {
    val baseEntity = session.viewModels.dataCollection.uiState.value.survey.entities.first()
    val pendingFarmer =
      baseEntity.copy(
        id = "farmer-1",
        label = "Farmer F-001 • Wanjiku",
        datasetId = "farmers",
        datasetName = "Farmers",
        layerId = "",
        geometry = null,
        properties = mapOf("status" to "Pending", "marker-symbol" to "○"),
      )
    val verifiedFarmer =
      baseEntity.copy(
        id = "farmer-2",
        label = "Farmer F-002 • Muthoni",
        datasetId = "farmers",
        datasetName = "Farmers",
        layerId = "",
        geometry = null,
        properties = mapOf("status" to "Verified", "marker-symbol" to "✓"),
      )
    var toggledStatus: String? = null
    setContent {
      AppTheme {
        BottomSheetSearchableListContent(
          uiState =
            SearchableListUiState(
              surveyTitle = "Cooperative Roster",
              entityGroups =
                listOf(
                  EntityDatasetFeaturesGroup(
                    layer = null,
                    datasetName = "Farmers",
                    entities = listOf(pendingFarmer, verifiedFarmer),
                    datasetId = "farmers",
                    isMapLayer = false,
                  )
                ),
              statusFilterChips =
                listOf(StatusFilterChip(status = "Pending"), StatusFilterChip(status = "Verified")),
            ),
          actions =
            object : SearchableListActions by session.searchableListActions {
              override fun toggleListStatusFilter(status: String) {
                toggledStatus = status
              }
            },
          modifier = Modifier.fillMaxSize(),
          isSidePanel = true,
        )
      }
    }

    onNodeWithText("DATA TABLES").assertExists()
    onNodeWithText("Farmers").assertExists()
    // Chips show the status label without its marker symbol.
    onNodeWithText("○ Pending").assertDoesNotExist()
    val pendingChip = onNodeWithText("Pending").getUnclippedBoundsInRoot()
    val verifiedChip = onNodeWithText("Verified").getUnclippedBoundsInRoot()
    val datasetName = onNodeWithText("Farmers").getUnclippedBoundsInRoot()
    assertEquals(pendingChip.top, verifiedChip.top, "The chips are on one row")
    assertTrue(pendingChip.right <= verifiedChip.left, "The chips are side by side")
    assertTrue(pendingChip.bottom <= datasetName.top, "The chips are above the datasets")

    onNodeWithText("Verified").performClick()
    waitForIdle()

    assertEquals("Verified", toggledStatus)
  }

  /** The session's record surfaces, following its ViewModels as the clients' destinations do. */
  @Composable
  private fun collectRecords(): SurveyRecordsUiStates =
    collectSurveyRecordsUiStates(
      viewModels = session.viewModels,
      data = session.dataHolder.appData,
      notices = session.notices,
      isAlwaysOnline = false,
    )

  /** The name the list shows for the first map layer of the active survey. */
  private fun firstMapLayerLabel(): String =
    session.viewModels.listSearch.uiState.value.entityGroups
      .first { it.isMapLayer }
      .let { it.layer?.label ?: it.datasetName }
}
