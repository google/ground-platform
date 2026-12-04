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
package org.openforis.collectone.mobile.ui.navigation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The three positions of the Main Survey's list sheet: collapsed, half-docked (so the map stays
 * visible while its layers are toggled in the list), and covering the screen.
 */
@OptIn(ExperimentalTestApi::class)
class MainSurveySheetDockingTest {
  // A touch on the handle can leave its tooltip up, in a root of its own; the screen is the first.
  private fun ComposeUiTest.screenHeight(): Dp =
    onAllNodes(isRoot()).onFirst().getUnclippedBoundsInRoot().bottom

  private fun ComposeUiTest.handleTop(): Dp =
    onNodeWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true).getUnclippedBoundsInRoot().top

  /** Drags the sheet by its handle [dy] pixels (negative is up) and waits for it to settle. */
  private fun ComposeUiTest.dragHandle(dy: Float) {
    onNodeWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true).performTouchInput {
      swipe(center, center + Offset(0f, dy), durationMillis = 300)
    }
    waitForIdle()
  }

  private fun ComposeUiTest.assertHalfDocked() {
    val expected = screenHeight() * 0.55f
    val top = handleTop()
    assertTrue(top > expected - 8.dp && top < expected + 8.dp, "half-docked at $top of $expected")
  }

  private fun ComposeUiTest.assertCollapsed() {
    val top = handleTop()
    assertTrue(top >= screenHeight() - 104.dp, "collapsed at $top of ${screenHeight()}")
    assertTrue(top < screenHeight() - 60.dp, "collapsed at $top of ${screenHeight()}")
  }

  @Test
  fun collapsedList_draggedUp_stopsHalfDocked_withTheMapStillVisible() = runMobileNavigationTest {
    val state = show()
    it.assertCollapsed()

    it.dragHandle(-160f)

    it.assertHalfDocked()
    assertFalse(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)
    // The list's layer toggles are on screen, below a map that still takes the top of it.
    val toggle =
      it.onAllNodesWithContentDescription(HIDE_LAYER).onFirst().getUnclippedBoundsInRoot()
    assertTrue(toggle.top > it.handleTop(), "toggle at ${toggle.top}")
    assertTrue(toggle.bottom < it.screenHeight(), "toggle at ${toggle.bottom}")
  }

  @Test
  fun halfDockedList_togglingALayer_keepsTheSheetHalfDocked() = runMobileNavigationTest {
    show()
    it.dragHandle(-160f)
    val shown = it.onAllNodesWithContentDescription(HIDE_LAYER).fetchSemanticsNodes().size

    it.onAllNodesWithContentDescription(HIDE_LAYER).onFirst().performClick()
    it.waitForIdle()

    it.assertHalfDocked()
    it.onAllNodesWithContentDescription(HIDE_LAYER).assertCountEquals(shown - 1)
    it.onAllNodesWithContentDescription(SHOW_LAYER).onFirst().assertExists()
  }

  @Test
  fun halfDockedList_draggedUp_expandsWithHandleVisible_andHasNoCloseButton() =
    runMobileNavigationTest {
      val state = show()
      it.dragHandle(-160f)
      it.assertHalfDocked()
      it.onAllNodesWithContentDescription(COLLAPSE_LIST).assertCountEquals(0)

      it.dragHandle(-200f)

      assertTrue(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)
      it.onNodeWithTag(SHEET_DRAG_HANDLE_TAG, useUnmergedTree = true).assertExists()
      it.onAllNodesWithContentDescription(COLLAPSE_LIST).assertCountEquals(0)
    }

  @Test
  fun halfDockedList_draggedDown_collapses() = runMobileNavigationTest {
    val state = show()
    it.dragHandle(-160f)
    it.assertHalfDocked()

    it.dragHandle(120f)

    it.assertCollapsed()
    assertFalse(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)
  }

  @Test
  fun listCoveringTheScreen_draggedDown_stopsHalfDockedBeforeItCollapses() =
    runMobileNavigationTest {
      val state = show()
      it.runOnIdle { state.viewModels.surveyMap.updateEntityBottomSheetExpanded(true) }
      it.waitForIdle()

      it.dragHandle(200f)

      it.assertHalfDocked()
      assertFalse(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)

      it.dragHandle(120f)
      it.assertCollapsed()
    }

  @Test
  fun collapsedList_draggedDown_staysOnScreen() = runMobileNavigationTest {
    show()

    it.dragHandle(60f)

    it.assertCollapsed()
  }

  @Test
  fun selectedFeature_showsHalfDocked_andCollapsesLikeTheList() = runMobileNavigationTest {
    val state = show()
    it.assertCollapsed()

    it.runOnIdle { state.viewModels.surveyMap.selectEntity(NYR_104) }
    it.waitForIdle()
    it.assertHalfDocked()

    it.dragHandle(120f)

    it.assertCollapsed()
    assertNotNull(state.viewModels.dataCollection.uiState.value.selection.selectedEntityId)
  }

  @Test
  fun returningToTheList_leavesTheSheetWhereTheFeatureDetailsWere() = runMobileNavigationTest {
    val state = show()
    it.runOnIdle { state.viewModels.surveyMap.selectEntity(NYR_104) }
    it.waitForIdle()
    it.assertHalfDocked()

    it.runOnIdle { state.viewModels.dataCollection.returnToBottomSheetList() }
    it.waitForIdle()

    assertNull(state.viewModels.dataCollection.uiState.value.selection.selectedEntityId)
    it.assertHalfDocked()

    // Collapsed details return to a collapsed list.
    it.runOnIdle { state.viewModels.surveyMap.selectEntity(NYR_104) }
    it.waitForIdle()
    it.dragHandle(120f)
    it.assertCollapsed()
    it.runOnIdle { state.viewModels.dataCollection.returnToBottomSheetList() }
    it.waitForIdle()
    it.assertCollapsed()
  }

  @Test
  fun featureSelectedFromTheExpandedList_showsHalfDocked() = runMobileNavigationTest {
    val state = show()
    it.runOnIdle { state.viewModels.surveyMap.updateEntityBottomSheetExpanded(true) }
    it.waitForIdle()

    it.runOnIdle { state.searchableListActions.selectEntityFromList(NYR_104) }
    it.waitForIdle()

    assertFalse(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)
    it.assertHalfDocked()
  }

  @Test
  fun startingNavigation_docksFeatureDetailsSheetToBottom_fromHalfAndExpanded() =
    runMobileNavigationTest {
      val state = show()
      it.runOnIdle {
        state.viewModels.surveyMapWayfinding.updateUserGpsLocation(0.50f, 0.50f)
        state.viewModels.surveyMap.selectEntity(NYR_104)
      }
      it.waitForIdle()
      it.assertHalfDocked()

      it.runOnIdle { state.viewModels.surveyMapWayfinding.startNavigationToEntity(NYR_104) }
      it.waitForIdle()
      it.assertCollapsed()

      // The user can still drag the sheet back up while navigating.
      it.dragHandle(-160f)
      it.assertHalfDocked()

      // Starting navigation again while expanded also docks it to the bottom.
      it.runOnIdle {
        state.viewModels.surveyMapWayfinding.stopNavigation()
        state.viewModels.surveyMap.updateEntityBottomSheetExpanded(true)
      }
      it.waitForIdle()
      it.runOnIdle { state.viewModels.surveyMapWayfinding.startNavigationToEntity(NYR_104) }
      it.waitForIdle()

      assertFalse(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)
      it.assertCollapsed()
    }

  private companion object {
    const val NYR_104 = "00000007-640e-5ed7-9874-4d6b6717f21d"
    const val HIDE_LAYER = "Hide layer"
    const val SHOW_LAYER = "Show layer"
    const val COLLAPSE_LIST = "Collapse list sheet to map"
  }
}
