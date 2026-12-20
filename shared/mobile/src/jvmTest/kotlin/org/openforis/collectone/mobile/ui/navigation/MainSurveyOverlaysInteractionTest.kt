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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.ui.GeoLocationFix
import org.openforis.collectone.ui.GeoLocationSource

/**
 * What the Main Survey's overlays do when tapped: the forms button and its sheet, the layers sheet,
 * and the wayfinding banner.
 */
@OptIn(ExperimentalTestApi::class)
class MainSurveyOverlaysInteractionTest {

  @Test
  fun formsButton_opensTheFormsSheet_andCloseClosesIt() = runMobileNavigationTest { test ->
    val state = show()

    test.onNodeWithContentDescription("Collect data").performClick()
    test.waitForIdle()
    assertTrue(state.viewModels.dataCollection.uiState.value.openForm.isAvailableFormsSheetOpen)
    test.onNodeWithText("Available data collection forms").assertExists()

    test.onNodeWithContentDescription("Close Available Forms").performClick()
    test.waitForIdle()
    assertFalse(state.viewModels.dataCollection.uiState.value.openForm.isAvailableFormsSheetOpen)
    test.onNodeWithText("Available data collection forms").assertDoesNotExist()
  }

  @Test
  fun formsSheet_showsEachFormsLengthAsPlainText() = runMobileNavigationTest { test ->
    val state = show()
    test.runOnIdle { state.viewModels.dataCollection.openAvailableFormsSheet() }
    test.waitForIdle()
    val forms = state.viewModels.dataCollection.uiState.value.mobileForms
    val form = assertNotNull(forms.firstOrNull { it.questionCount > 1 }, "a form with questions")

    // Question count and estimated minutes (2 per question) share one descriptive line.
    val length = "${form.questionCount} questions • About ${form.questionCount * 2} min"
    test.onAllNodesWithText(length).onFirst().assertExists()
    // The count alone, as the badge showed it, is gone.
    test.onNodeWithText("${form.questionCount} questions").assertDoesNotExist()
  }

  @Test
  fun formsSheet_leftAlignsDataCollectionButtonWithFormTitle() = runMobileNavigationTest { test ->
    val state = show()
    test.runOnIdle { state.viewModels.dataCollection.openAvailableFormsSheet() }
    test.waitForIdle()
    val form =
      assertNotNull(
        state.viewModels.dataCollection.uiState.value.mobileForms.firstOrNull {
          it.collectDataButtonLabel.isNotBlank()
        },
        "the sample survey has a form with a collect data button label",
      )

    val titleBounds = test.onNodeWithText(form.title).getUnclippedBoundsInRoot()
    val buttonBounds = test.onNodeWithText(form.collectDataButtonLabel).getUnclippedBoundsInRoot()
    assertEquals(titleBounds.left, buttonBounds.left)
  }

  @Test
  fun tappingAFormThatCanStart_startsItFromTheSheet() = runMobileNavigationTest { test ->
    val state = show()
    test.runOnIdle { state.viewModels.dataCollection.openAvailableFormsSheet() }
    test.waitForIdle()
    val dataCollection = state.viewModels.dataCollection.uiState.value
    val form =
      assertNotNull(
        dataCollection.mobileForms.firstOrNull {
          !it.requiresEntity || dataCollection.eligibleEntitiesForForm(it).isNotEmpty()
        },
        "the sample survey has a form that can start",
      )

    test.onNodeWithText(form.title).performScrollTo().performClick()
    test.waitForIdle()

    val after = state.viewModels.dataCollection.uiState.value
    assertFalse(after.openForm.isAvailableFormsSheetOpen)
    // The form opens at once, or after the collector's consent when the survey asks for it.
    assertTrue(after.isDataCollectionFormOpen || after.survey.pendingCollectorConsent != null)
  }

  @Test
  fun basemapCard_opensTheLayersSheet_whereTheBasemapSwitchesBothWays() =
    runMobileNavigationTest { test ->
      val state = show()
      val surveyMap = state.viewModels.surveyMap
      val surveyMapImagery = state.viewModels.surveyMapImagery

      test.onNodeWithContentDescription("Layers").performClick()
      test.waitForIdle()
      assertTrue(surveyMap.uiState.value.isLayersSheetOpen)

      test.onAllNodesWithText("Satellite").onFirst().performClick()
      test.waitForIdle()
      assertEquals(BasemapType.SATELLITE, surveyMapImagery.uiState.value.selectedBasemapType)

      test.onAllNodesWithText("Terrain").onFirst().performClick()
      test.waitForIdle()
      assertEquals(BasemapType.NORMAL, surveyMapImagery.uiState.value.selectedBasemapType)
    }

  @Test
  fun gpsChip_offersRecenterOnlyWhilePanned_andRecentersTheMap() = runMobileNavigationTest { test ->
    val state = show()
    val surveyMap = state.viewModels.surveyMap
    test.onNodeWithText(PANNED).assertDoesNotExist()

    test.runOnIdle { surveyMap.panMap(deltaNormalizedX = 0.12f, deltaNormalizedY = -0.09f) }
    test.waitForIdle()
    assertFalse(surveyMap.uiState.value.camera.isCameraFollowingUser)

    // Recenter is part of the GPS chip at the top left, not a button of its own at the bottom.
    test.onAllNodesWithText(PANNED).assertCountEquals(1)
    val chip = test.onNodeWithTag(GNSS_STATUS_CHIP_TAG).getUnclippedBoundsInRoot()
    val screen = test.onRoot().getUnclippedBoundsInRoot()
    assertTrue(chip.left < screen.right / 2, "chip ($chip) at the left")
    assertTrue(chip.bottom < screen.bottom / 2, "chip ($chip) at the top")

    test.onNodeWithText(PANNED).performClick()
    test.waitForIdle()

    assertTrue(surveyMap.uiState.value.camera.isCameraFollowingUser)
    test.onNodeWithText(PANNED).assertDoesNotExist()
  }

  @Test
  fun gpsChip_showsTheAccuracyToOneDecimal_andPannedInsteadWhilePanned() =
    runMobileNavigationTest { test ->
      val state = show()
      val surveyMap = state.viewModels.surveyMap
      test.runOnIdle {
        state.viewModels.surveyMapWayfinding.updateDeviceLocation(
          40.0,
          -74.0,
          accuracyMeters = 3.14159,
        )
      }
      test.waitForIdle()

      // Following the user: the accuracy alone.
      test.onNodeWithText("GPS: ±3.1 m").assertExists()
      test.onNodeWithText(PANNED).assertDoesNotExist()

      test.runOnIdle { surveyMap.panMap(deltaNormalizedX = 0.12f, deltaNormalizedY = -0.09f) }
      test.waitForIdle()

      // Panned: the chip says so instead of showing the accuracy, as on the geo question maps.
      test.onNodeWithText(PANNED).assertExists()
      test.onNodeWithText("GPS:", substring = true).assertDoesNotExist()
    }

  @Test
  fun gpsChip_isAsTallAsATouchTarget() = runMobileNavigationTest { test ->
    val state = show()
    test.runOnIdle {
      state.viewModels.surveyMapWayfinding.updateDeviceLocation(40.0, -74.0, accuracyMeters = 3.0)
    }
    test.waitForIdle()

    val chip = test.onNodeWithTag(GNSS_STATUS_CHIP_TAG).getUnclippedBoundsInRoot()
    assertTrue(chip.bottom - chip.top >= 48.dp, "chip ($chip) at least 48 dp tall")
  }

  @Test
  fun layersSheet_closesWithItsCloseButton() = runMobileNavigationTest { test ->
    val state = show()
    test.runOnIdle { state.viewModels.surveyMap.updateLayersSheetOpen(true) }
    test.waitForIdle()
    test.onNodeWithText("Basemap").assertExists()

    test.onNodeWithContentDescription("Close layers").performClick()
    test.waitForIdle()

    assertFalse(state.viewModels.surveyMap.uiState.value.isLayersSheetOpen)
    test.onNodeWithText("Basemap").assertDoesNotExist()
  }

  @Test
  fun layersSheet_capsHeightAtReducedMaxHeight_andScrollsToAllImageryLayers() =
    runMobileNavigationTest { test ->
      val state = show()
      test.runOnIdle { state.viewModels.surveyMap.updateLayersSheetOpen(true) }
      test.waitForIdle()

      val screenBounds = test.onAllNodes(isRoot()).onFirst().getUnclippedBoundsInRoot()
      val sheetBounds = test.onNodeWithTag(LAYERS_CONTROL_SHEET_TAG).getUnclippedBoundsInRoot()
      val sheetHeight = sheetBounds.bottom - sheetBounds.top
      assertTrue(
        sheetHeight <= LayersControlSheetMaxHeight + 1.dp,
        "layers sheet height ($sheetHeight) should not exceed $LayersControlSheetMaxHeight",
      )
      assertTrue(
        sheetBounds.bottom >= screenBounds.bottom - 1.dp,
        "layers sheet ($sheetBounds) should be docked to the bottom of the screen ($screenBounds)",
      )

      val lastImagery =
        state.viewModels.surveyMapImagery.uiState.value.availableImagerySources.lastOrNull()
      if (lastImagery != null) {
        test.onNodeWithText(lastImagery.name).performScrollTo().assertExists()
      }
    }

  @Test
  fun wayfindingBanner_showsWhileNavigating_andEndStopsIt() = runMobileNavigationTest { test ->
    val state = show()
    test.runOnIdle {
      state.viewModels.surveyMapWayfinding.updateUserGpsLocation(0.50f, 0.50f)
      val entity = state.viewModels.dataCollection.uiState.value.survey.entities.first()
      state.viewModels.surveyMapWayfinding.startNavigationToEntity(entity.id)
    }
    test.waitForIdle()
    assertNotNull(state.viewModels.surveyMap.uiState.value.wayfinding.activeNavigation)

    test.onNodeWithContentDescription("Stop Straight-Line Navigation").performClick()
    test.waitForIdle()

    assertNull(state.viewModels.surveyMap.uiState.value.wayfinding.activeNavigation)
    test.onNodeWithContentDescription("Stop Straight-Line Navigation").assertDoesNotExist()
  }

  @Test
  fun simulatedLocationSource_activatesNavigationOnClick_andKeepsNavigateButtonVisible() =
    runMobileNavigationTest { test ->
      val simulatedSource =
        object : GeoLocationSource {
          override val isSimulated: Boolean = true
          override val currentFix: StateFlow<GeoLocationFix?> =
            MutableStateFlow(
              GeoLocationFix(latitude = -0.42, longitude = 36.95, accuracyMeters = 3.2)
            )
        }
      val state = show(geoLocationSource = simulatedSource)
      val entity = state.viewModels.dataCollection.uiState.value.survey.entities.first()
      test.runOnIdle { state.viewModels.surveyMap.selectEntity(entity.id) }
      test.waitForIdle()

      test.onNodeWithContentDescription("Navigate").performClick()
      test.waitForIdle()

      assertNotNull(state.viewModels.surveyMap.uiState.value.wayfinding.activeNavigation)
      test.onNodeWithContentDescription("Stop Straight-Line Navigation").assertExists()
      // Only the navigation HUD banner shows "End"; the sheet header keeps Navigate disabled.
      test.onAllNodesWithText("End").assertCountEquals(1)
      test.onNodeWithContentDescription("Navigate").assertIsNotEnabled()

      test.onNodeWithContentDescription("Stop Straight-Line Navigation").performClick()
      test.waitForIdle()

      assertNull(state.viewModels.surveyMap.uiState.value.wayfinding.activeNavigation)
      test.onNodeWithContentDescription("Stop Straight-Line Navigation").assertDoesNotExist()
      test.onNodeWithContentDescription("Navigate").assertIsEnabled()
    }

  private companion object {
    const val PANNED = "Panned • Recenter"
  }
}
