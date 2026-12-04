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

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.width
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.core.forms.ui.AppLightColorScheme
import org.openforis.collectone.core.forms.ui.AppTheme
import org.openforis.collectone.mobile.ui.MobileAppState
import org.openforis.collectone.mobile.ui.collectMainSurveyUiState
import org.openforis.collectone.mobile.ui.uploads.UploadStatusCounts

@OptIn(ExperimentalTestApi::class)
class MainSurveySearchBarTest {
  @Test
  fun uploadStatusPopup_hasLinkToUploadsScreen() =
    runDesktopComposeUiTest(width = 404, height = 840) {
      val state =
        MobileAppState(initialRoute = MobileRoute.MainSurvey, dataHolder = sampleDataHolder())
      var openedUploadsCount = 0
      val actions =
        object : MainSurveyActions by state {
          override fun drawerOpenUploads() {
            openedUploadsCount++
          }
        }

      setContent {
        AppTheme {
          val uiState = state.collectMainSurveyUiState()
          MobileMapSearchBar(
            uiState = uiState.copy(uploadStatusCounts = UploadStatusCounts()),
            actions = actions,
            listActions = state.searchableListActions,
            onOpenSearch = {},
          )
        }
      }
      waitForIdle()

      onNodeWithContentDescription("All changes saved").performClick()
      waitForIdle()

      onNodeWithText("View uploads").assertExists().performClick()
      waitForIdle()

      assertEquals(1, openedUploadsCount)
    }

  @Test
  fun tappingSearchBar_opensFullScreenSearch_insteadOfExpandingBottomSheet() =
    runMobileNavigationTest {
      val state = show()

      it.onNodeWithText("Search...").performClick()
      it.waitForIdle()
      it.onNode(hasSetTextAction()).performTextInput("-0.421, 36.9505")
      it.waitForIdle()

      // Full-screen search overlay opens and shows Places; the bottom sheet was NOT auto-expanded.
      it.onNodeWithTag(FULL_SCREEN_SEARCH_TAG).assertExists()
      assertFalse(state.viewModels.surveyMap.uiState.value.selection.isEntityBottomSheetExpanded)
      it.onNodeWithText("Coordinates (0.4210°S, 36.9505°E)").assertExists()

      // Tapping Back closes full-screen search and clears the query.
      it.onNodeWithContentDescription("Back").performClick()
      it.waitForIdle()

      it.onAllNodesWithTag(FULL_SCREEN_SEARCH_TAG).assertCountEquals(0)
      assertEquals("", state.viewModels.listSearch.uiState.value.query)
    }

  @Test
  fun selectingEntityInFullScreenSearch_selectsItAndClosesOverlay() = runMobileNavigationTest {
    val state = show()

    // Open full-screen search by tapping the search placeholder.
    it.onNodeWithText("Search...").performClick()
    it.waitForIdle()
    it.onNodeWithTag(FULL_SCREEN_SEARCH_TAG).assertExists()

    it.onNodeWithTag(FULL_SCREEN_SEARCH_INPUT_TAG).performTextInput("NYR-104")
    it.waitForIdle()

    it
      .onNode(
        hasAnyAncestor(hasTestTag(FULL_SCREEN_SEARCH_TAG)) and
          hasClickAction() and
          hasText("Kamau Family Parcel", substring = true)
      )
      .performClick()
    it.waitForIdle()

    it.onAllNodesWithTag(FULL_SCREEN_SEARCH_TAG).assertCountEquals(0)
    assertNotNull(state.viewModels.dataCollection.uiState.value.selection.selectedEntityId)
    assertEquals("", state.viewModels.listSearch.uiState.value.query)
  }

  @Test
  fun fullScreenSearchBar_turnsWhiteWhenFocused() = runMobileNavigationTest {
    show()

    it.onNodeWithText("Search...").performClick()
    it.waitForIdle()
    val input = it.onNodeWithTag(FULL_SCREEN_SEARCH_INPUT_TAG)
    val rootWidth = it.onRoot().getUnclippedBoundsInRoot().width.value
    val bounds = input.getUnclippedBoundsInRoot()
    val bitmap = it.onRoot().captureToImage().asSkiaBitmap()
    val scale = bitmap.width / rootWidth

    assertEquals(
      AppLightColorScheme.surfaceContainerLowest.toArgb(),
      bitmap.getColor(
        ((bounds.right.value - 8f) * scale).roundToInt(),
        (((bounds.top.value + bounds.bottom.value) / 2f) * scale).roundToInt(),
      ),
      "Focused full-screen search bar should turn white (surfaceContainerLowest)",
    )
  }
}
