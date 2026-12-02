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
 * What tops the Main Survey's bottom sheet once it has settled: the drag handle while it peeks, and
 * a way back down instead of the handle once it covers the screen.
 */
@OptIn(ExperimentalTestApi::class)
class MainSurveySheetHandleTest {
  @Test
  fun list_showsTheHandleWhilePeekingAndACloseButtonUnderTheSearchBarOnceExpanded() =
    runMobileNavigationTest {
      val state = show()
      val screenHeight = it.onRoot().getUnclippedBoundsInRoot().bottom
      fun handleTop() =
        it
          .onNodeWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true)
          .getUnclippedBoundsInRoot()
          .top

      // Peeking: on the sheet's edge at the bottom of the screen, not pushed down inside it.
      val peekingTop = handleTop()
      assertTrue(peekingTop >= screenHeight - 104.dp, "peeking handle at $peekingTop")
      assertTrue(peekingTop < screenHeight - 60.dp, "peeking handle at $peekingTop")

      it.runOnIdle { state.viewModels.surveyMap.updateEntityBottomSheetExpanded(true) }
      it.waitForIdle()

      // Expanded: no handle; the Close button sits right under the floating search bar, which
      // reserves 66 dp, to the right of the survey's title.
      it.onAllNodesWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true).assertCountEquals(0)
      val close = it.onNodeWithContentDescription(COLLAPSE_LIST)
      val closeBounds = close.getUnclippedBoundsInRoot()
      assertTrue(closeBounds.top >= 66.dp, "close button at ${closeBounds.top}")
      assertTrue(closeBounds.top < 66.dp + 40.dp, "close button at ${closeBounds.top}")
      val title =
        it.onNodeWithText(state.activeSurveyAccess.activeSurvey.title).getUnclippedBoundsInRoot()
      assertTrue(closeBounds.left >= title.right, "close ($closeBounds) right of title ($title)")
      assertTrue(closeBounds.top < title.bottom && closeBounds.bottom > title.top, "same line")

      close.performClick()
      it.waitForIdle()

      assertFalse(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)
      assertTrue(handleTop() >= screenHeight - 104.dp, "handle after collapsing at ${handleTop()}")
    }

  @Test
  fun selectedFeature_hasNoHandleOnceExpanded_andItsCloseButtonIsInItsHeader() =
    runMobileNavigationTest {
      val state = show()
      it.runOnIdle { state.viewModels.surveyMap.selectEntity(NYR_104) }
      it.waitForIdle()

      // Half-docked: the handle, and no Close button while the sheet can be dragged.
      it.onNodeWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true).assertExists()
      it.onAllNodesWithContentDescription(CLOSE_FEATURE).assertCountEquals(0)

      it.runOnIdle { state.viewModels.surveyMap.updateEntityBottomSheetExpanded(true) }
      it.waitForIdle()

      it.onAllNodesWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true).assertCountEquals(0)
      // The list's Close button doesn't show: the feature's own returns to the list.
      it.onAllNodesWithContentDescription(COLLAPSE_LIST).assertCountEquals(0)
      val closeTop = it.onNodeWithContentDescription(CLOSE_FEATURE).getUnclippedBoundsInRoot().top
      assertTrue(closeTop >= 66.dp, "close button at $closeTop")

      it.onNodeWithContentDescription(CLOSE_FEATURE).performClick()
      it.waitForIdle()

      // Back at the list, which covers the screen as the feature's details did.
      assertTrue(state.viewModels.dataCollection.uiState.value.selection.selectedEntityId == null)
      assertTrue(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)
      it.onNodeWithContentDescription(COLLAPSE_LIST).assertExists()
    }

  private companion object {
    const val NYR_104 = "00000007-640e-5ed7-9874-4d6b6717f21d"
    const val COLLAPSE_LIST = "Collapse list sheet to map"
    const val CLOSE_FEATURE = "Close details"
  }
}
