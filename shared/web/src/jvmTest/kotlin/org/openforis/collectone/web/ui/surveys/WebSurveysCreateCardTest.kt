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
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.web.ui.WebAppState

/** The "Create survey" placeholder cards of the web surveys page. */
@OptIn(ExperimentalTestApi::class)
class WebSurveysCreateCardTest {

  @Test
  fun surveysList_showsOneCreateSurveyCardPerSection_atTheEnd_withCenteredBody_andPreselectsOrg() =
    runDesktopComposeUiTest(width = 1200, height = 800) {
      val state = WebAppState(dataHolder = sampleDataHolder())
      val uiState = state.viewModels.dashboardSurveys.uiState.value
      val sections = WebSurveysList.sections(uiState.surveys, uiState.organizations)
      val kfsSection = sections.first()
      val mekongSection = sections[1]
      val opened = mutableListOf<Pair<String?, Boolean>>()

      setContent {
        MaterialTheme {
          WebSurveysPage(
            uiState = uiState,
            onOpenSurvey = {},
            onCreateSurvey = {},
            header = {},
            onOpenCreateSurveyWizard = { orgId, personal -> opened += orgId to personal },
          )
        }
      }
      waitForIdle()

      // One card per section (each organization the user is a member of, plus Personal surveys).
      assertTrue(sections.size > 1, "the sample surveys should span several sections")
      onAllNodesWithText("Create survey").assertCountEquals(sections.size)

      // Kenya Forest Service has 3 surveys (full row 1), so its Create survey card wraps to row 2
      // as the last card, keeping a consistent height.
      val kfsCreateNode =
        onNodeWithContentDescription("Create survey in ${kfsSection.organization!!.name}")
      val kfsLastSurvey =
        onNodeWithContentDescription(kfsSection.surveys.last().title).getUnclippedBoundsInRoot()
      val kfsCreateCard = kfsCreateNode.getUnclippedBoundsInRoot()
      assertTrue(
        kfsCreateCard.top >= kfsLastSurvey.bottom,
        "when row 1 is full, the trailing card should sit on the next row below the surveys",
      )
      val heroHeight = 140.dp
      assertTrue(
        kfsCreateCard.bottom - kfsCreateCard.top >= heroHeight + 150.dp,
        "a Create survey card alone on a row should keep a full card height",
      )

      // Mekong Delta Mangrove Alliance has 1 survey, so its Create survey card shares row 1 to the
      // right of that survey and matches its row height.
      val mekongCreateNode =
        onNodeWithContentDescription("Create survey in ${mekongSection.organization!!.name}")
      mekongCreateNode.performScrollTo()
      waitForIdle()
      val mekongSurveyCard =
        onNodeWithContentDescription(mekongSection.surveys.last().title).getUnclippedBoundsInRoot()
      val mekongCreateCard = mekongCreateNode.getUnclippedBoundsInRoot()
      assertEquals(mekongSurveyCard.top, mekongCreateCard.top, "the card should share the row")
      assertEquals(
        mekongSurveyCard.bottom,
        mekongCreateCard.bottom,
        "the card should be as tall as its row",
      )
      assertTrue(
        mekongCreateCard.left >= mekongSurveyCard.right,
        "the card should come after the section's surveys",
      )

      // The "Create survey" text and icon are vertically centered in the body below the hero.
      val mekongBodyTop = mekongCreateCard.top + heroHeight + 1.dp
      val mekongBodyCenterY = (mekongBodyTop + mekongCreateCard.bottom) / 2f
      val mekongLabelBounds =
        onAllNodesWithText("Create survey", useUnmergedTree = true)[1].getUnclippedBoundsInRoot()
      // The label sits below the 48dp icon + 12dp gap, so its vertical center is ~30dp below the
      // body center (the group's center is at bodyCenterY).
      val expectedLabelCenterOffset = 30.dp
      val actualLabelCenterY = (mekongLabelBounds.top + mekongLabelBounds.bottom) / 2f
      assertTrue(
        abs((actualLabelCenterY - (mekongBodyCenterY + expectedLabelCenterOffset)).value) <= 6f,
        "Create survey action should be vertically centered in the card body",
      )

      // Clicking each card passes its organization (or personal = true for Personal surveys).
      kfsCreateNode.performScrollTo().performClick()
      waitForIdle()
      mekongCreateNode.performScrollTo().performClick()
      waitForIdle()
      onNodeWithContentDescription("Create survey").performScrollTo().performClick()
      waitForIdle()

      assertEquals(
        listOf(
          kfsSection.organization!!.id to false,
          mekongSection.organization!!.id to false,
          null to true,
        ),
        opened,
      )
    }
}
