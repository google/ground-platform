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
package org.openforis.collectone.web.ui.surveys

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.web.ui.WebAppState

/** The "Create survey" action cards of the web surveys page. */
@OptIn(ExperimentalTestApi::class)
class WebSurveysCreateCardTest {

  @Test
  fun surveysList_showsCreateSurveyCardAtTheEnd_withCenteredBody() =
    runDesktopComposeUiTest(width = 1200, height = 800) {
      val state = WebAppState(dataHolder = sampleDataHolder())
      val baseState = state.viewModels.dashboardSurveys.uiState.value
      val singleSurvey = baseState.surveys.first()
      val uiState = baseState.copy(surveys = listOf(singleSurvey))
      var openCount = 0

      setContent {
        MaterialTheme {
          WebSurveysPage(
            uiState = uiState,
            onOpenSurvey = {},
            onCreateSurvey = {},
            header = {},
            onOpenCreateSurveyWizard = { openCount++ },
          )
        }
      }
      waitForIdle()

      onAllNodesWithText("Create survey").assertCountEquals(1)

      val createNode = onNodeWithContentDescription("Create survey")
      val surveyCard = onNodeWithContentDescription(singleSurvey.title).getUnclippedBoundsInRoot()
      val createCard = createNode.getUnclippedBoundsInRoot()
      assertEquals(surveyCard.top, createCard.top, "the card should share the row")
      assertEquals(surveyCard.bottom, createCard.bottom, "the card should be as tall as its row")
      assertTrue(
        createCard.left >= surveyCard.right,
        "the card should come after the section's surveys",
      )

      // The "Create survey" text and icon are vertically centered in the body below the hero.
      val heroHeight = 140.dp
      val bodyTop = createCard.top + heroHeight + 1.dp
      val bodyCenterY = (bodyTop + createCard.bottom) / 2f
      val labelBounds =
        onAllNodesWithText("Create survey", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
      // The label sits below the 48dp icon + 12dp gap, so its vertical center is ~30dp below the
      // body center (the group's center is at bodyCenterY).
      val expectedLabelCenterOffset = 30.dp
      val actualLabelCenterY = (labelBounds.top + labelBounds.bottom) / 2f
      assertTrue(
        abs((actualLabelCenterY - (bodyCenterY + expectedLabelCenterOffset)).value) <= 6f,
        "Create survey action should be vertically centered in the card body",
      )

      createNode.performScrollTo().performClick()
      waitForIdle()
      assertEquals(1, openCount)
    }

  @Test
  fun createSurveyCard_hoverDoesNotDrawInnerShadowRingAlongBorder() =
    runDesktopComposeUiTest(width = 1200, height = 800) {
      val state = WebAppState(dataHolder = sampleDataHolder())
      val baseUiState = state.viewModels.dashboardSurveys.uiState.value
      val uiState = baseUiState.copy(surveys = baseUiState.surveys.take(1))

      setContent {
        MaterialTheme {
          WebSurveysPage(
            uiState = uiState,
            onOpenSurvey = {},
            onCreateSurvey = {},
            header = {},
          )
        }
      }
      waitForIdle()

      val cardNode = onNodeWithContentDescription("Create survey")
      cardNode.performScrollTo()
      waitForIdle()

      val rootBounds = onRoot().getUnclippedBoundsInRoot()
      val cardBounds = cardNode.getUnclippedBoundsInRoot()
      val bodyMidY = cardBounds.top.value + 200f

      val unhoveredBitmap = onRoot().captureToImage().asSkiaBitmap()
      val scale = unhoveredBitmap.width / rootBounds.width.value
      val unhoveredInterior =
        unhoveredBitmap.getColor(
          ((cardBounds.left.value + 40f) * scale).roundToInt(),
          (bodyMidY * scale).roundToInt(),
        )

      cardNode.performMouseInput {
        enter(center)
        moveTo(center)
      }
      mainClock.advanceTimeBy(500)
      waitForIdle()

      val bitmap = onRoot().captureToImage().asSkiaBitmap()

      fun pixelAt(xDp: Float, yDp: Float): Int =
        bitmap.getColor((xDp * scale).roundToInt(), (yDp * scale).roundToInt())

      // Sample inside the lower transparent body (below the 140dp hero image) near the left,
      // right, and bottom borders and just outside the left/right/bottom edges. Non-zero hover
      // shadow elevation draws a drop shadow around the border (and on Skia/WebGL bleeds a dark
      // inner ring through a transparent card container).
      val interiorPixel = pixelAt(cardBounds.left.value + 40f, bodyMidY)
      assertTrue(
        interiorPixel != unhoveredInterior,
        "Expected hovering the card to apply its hover state layer " +
          "(unhovered=0x${unhoveredInterior.toUInt().toString(16)}, " +
          "hovered=0x${interiorPixel.toUInt().toString(16)})",
      )

      val outsideSamples =
        listOf(
          "left" to pixelAt(cardBounds.left.value - 1f, bodyMidY),
          "right" to pixelAt(cardBounds.right.value + 1f, bodyMidY),
          "bottom" to pixelAt(cardBounds.left.value + 40f, cardBounds.bottom.value + 1f),
        )
      for ((edge, actual) in outsideSamples) {
        assertEquals(
          unhoveredInterior,
          actual,
          "Expected no hover shadow outside $edge border " +
            "(expected=0x${unhoveredInterior.toUInt().toString(16)}, " +
            "actual=0x${actual.toUInt().toString(16)})",
        )
      }

      val insideSamples =
        listOf(
          "left" to pixelAt(cardBounds.left.value + 6f, bodyMidY),
          "right" to pixelAt(cardBounds.right.value - 6f, bodyMidY),
          "bottom" to pixelAt(cardBounds.left.value + 40f, cardBounds.bottom.value - 6f),
        )
      for ((edge, actual) in insideSamples) {
        assertEquals(
          interiorPixel,
          actual,
          "Expected hovered card $edge inner edge (0x${actual.toUInt().toString(16)}) " +
            "to match body background (0x${interiorPixel.toUInt().toString(16)})",
        )
      }
    }

  @Test
  fun surveysList_rendersClosedSurveyLastBeforeCreateSurveyCard() =
    runDesktopComposeUiTest(width = 1200, height = 800) {
      val state = WebAppState(dataHolder = sampleDataHolder())
      val baseState = state.viewModels.dashboardSurveys.uiState.value
      val template = baseState.surveys.first()
      val closedFirstInInput =
        template.copy(
          id = "closed-survey",
          title = "Closed Baseline Survey",
          state = SurveyLifecycleState.CLOSED,
        )
      val openSecondInInput =
        template.copy(
          id = "open-survey",
          title = "Active Monitoring Survey",
          state = SurveyLifecycleState.PUBLISHED,
        )
      val uiState = baseState.copy(surveys = listOf(closedFirstInInput, openSecondInInput))

      setContent {
        MaterialTheme {
          WebSurveysPage(
            uiState = uiState,
            onOpenSurvey = {},
            onCreateSurvey = {},
            header = {},
          )
        }
      }
      waitForIdle()

      val openBounds =
        onNodeWithContentDescription(openSecondInInput.title).getUnclippedBoundsInRoot()
      val closedBounds =
        onNodeWithContentDescription(closedFirstInInput.title).getUnclippedBoundsInRoot()
      val createBounds = onNodeWithContentDescription("Create survey").getUnclippedBoundsInRoot()

      assertEquals(openBounds.top, closedBounds.top, "open and closed cards should share row 1")
      assertEquals(closedBounds.top, createBounds.top, "create card should share row 1")
      assertTrue(
        closedBounds.left >= openBounds.right,
        "closed survey card should render after open survey card",
      )
      assertTrue(
        createBounds.left >= closedBounds.right,
        "Create survey card should render after closed survey card",
      )
    }
}
