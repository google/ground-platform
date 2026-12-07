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
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.web.ui.WebAppState

/** The "Create survey" placeholder card of the web surveys page. */
@OptIn(ExperimentalTestApi::class)
class WebSurveysCreateCardTest {

  @Test
  fun surveysList_showsOneCreateSurveyCard_aheadOfTheFirstSurvey_thatOpensTheWizard() =
    runDesktopComposeUiTest(width = 1200, height = 800) {
      val state = WebAppState(dataHolder = sampleDataHolder())
      val uiState = state.viewModels.dashboardSurveys.uiState.value
      val sections = WebSurveysList.sections(uiState.surveys, uiState.organizations)
      val firstSurvey = sections.first().surveys.first()
      var wizardOpenings = 0

      setContent {
        MaterialTheme {
          WebSurveysPage(
            uiState = uiState,
            onOpenSurvey = {},
            onCreateSurvey = {},
            header = {},
            onOpenCreateSurveyWizard = { wizardOpenings++ },
          )
        }
      }
      waitForIdle()

      // One card for the whole list, not one per section.
      assertTrue(sections.size > 1, "the sample surveys should span several sections")
      onAllNodesWithText("Create survey").assertCountEquals(1)

      val createCard = onNodeWithContentDescription("Create survey").getUnclippedBoundsInRoot()
      val firstCard = onNodeWithContentDescription(firstSurvey.title).getUnclippedBoundsInRoot()
      assertEquals(firstCard.top, createCard.top, "the card should share the first row")
      assertEquals(firstCard.bottom, createCard.bottom, "the card should be as tall as its row")
      assertTrue(createCard.right <= firstCard.left, "the card should come before the surveys")

      onNodeWithContentDescription("Create survey").performClick()
      waitForIdle()
      assertEquals(1, wizardOpenings)
    }
}
