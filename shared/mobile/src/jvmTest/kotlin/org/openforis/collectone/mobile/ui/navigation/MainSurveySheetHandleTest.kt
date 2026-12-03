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
package org.openforis.collectone.mobile.ui.navigation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What tops the Main Survey's bottom sheet: the compact drag handle stays visible in every state
 * (peeking, half-docked, and expanded), the expanded sheet covers the floating search bar instead
 * of docking under it, the feature list has no Close button (users drag down to collapse), and a
 * selected feature always shows its Close button.
 */
@OptIn(ExperimentalTestApi::class)
class MainSurveySheetHandleTest {
  @Test
  fun list_keepsTheHandleWhenExpanded_coversTheSearchBar_andHasNoCloseButton() =
    runMobileNavigationTest {
      val state = show()
      val screenHeight = it.onRoot().getUnclippedBoundsInRoot().bottom
      fun handleBounds() =
        it.onNodeWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true).getUnclippedBoundsInRoot()

      // Peeking: compact handle (16 dp tall) sits on the sheet's edge at the bottom of the screen.
      val peekingBounds = handleBounds()
      assertTrue(peekingBounds.top >= screenHeight - 104.dp, "peeking handle at $peekingBounds")
      assertTrue(peekingBounds.top < screenHeight - 60.dp, "peeking handle at $peekingBounds")
      assertTrue(
        peekingBounds.bottom - peekingBounds.top <= 20.dp,
        "compact handle height: ${peekingBounds.bottom - peekingBounds.top}",
      )

      it.runOnIdle { state.viewModels.surveyMap.updateEntityBottomSheetExpanded(true) }
      it.waitForIdle()

      // Expanded: handle stays visible and covers the floating search bar (top near 8 dp, well
      // above the search bar's 66 dp bottom), without filling 100% of the screen.
      val expandedHandle = handleBounds()
      assertTrue(expandedHandle.top > 0.dp, "sheet leaves a top sliver: ${expandedHandle.top}")
      assertTrue(expandedHandle.top < 24.dp, "sheet covers search bar: ${expandedHandle.top}")
      // No Close button on the feature list; users drag down to collapse.
      it.onAllNodesWithContentDescription(COLLAPSE_LIST).assertCountEquals(0)
      val title =
        it.onNodeWithText(state.activeSurveyAccess.activeSurvey.title).getUnclippedBoundsInRoot()
      assertTrue(title.top < 66.dp, "list title covers search bar area: ${title.top}")
    }

  @Test
  fun selectedFeature_alwaysShowsHandleAndCloseButton_evenWhenHalfDocked() =
    runMobileNavigationTest {
      val state = show()
      it.runOnIdle { state.viewModels.surveyMap.selectEntity(NYR_104) }
      it.waitForIdle()

      // Half-docked: both the drag handle and the Close button are visible.
      it.onNodeWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true).assertExists()
      it.onNodeWithContentDescription(CLOSE_FEATURE).assertExists()

      it.runOnIdle { state.viewModels.surveyMap.updateEntityBottomSheetExpanded(true) }
      it.waitForIdle()

      // Expanded: drag handle stays visible; sheet covers the search bar area.
      it.onNodeWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true).assertExists()
      it.onAllNodesWithContentDescription(COLLAPSE_LIST).assertCountEquals(0)
      val closeTop = it.onNodeWithContentDescription(CLOSE_FEATURE).getUnclippedBoundsInRoot().top
      assertTrue(closeTop < 66.dp, "close button at $closeTop covers search bar")

      it.onNodeWithContentDescription(CLOSE_FEATURE).performClick()
      it.waitForIdle()

      // Back at the list, which stays expanded and has no Close button.
      assertTrue(state.viewModels.dataCollection.uiState.value.selection.selectedEntityId == null)
      assertTrue(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)
      it.onAllNodesWithContentDescription(COLLAPSE_LIST).assertCountEquals(0)
    }

  private companion object {
    const val NYR_104 = "00000007-640e-5ed7-9874-4d6b6717f21d"
    const val COLLAPSE_LIST = "Collapse list sheet to map"
    const val CLOSE_FEATURE = "Close details"
  }
}
