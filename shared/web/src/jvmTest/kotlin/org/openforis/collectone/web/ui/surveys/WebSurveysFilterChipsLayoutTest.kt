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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import kotlin.test.Test
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationMember
import org.openforis.collectone.app.ui.common.FlatFilterChipMaxWidth
import org.openforis.collectone.app.ui.dashboard.DashboardSurveysUiState

@OptIn(ExperimentalTestApi::class)
class WebSurveysFilterChipsLayoutTest {

  private val userEmail = "tester@example.org"

  private fun org(id: String, name: String): Organization =
    Organization(
      id = id,
      name = name,
      members = listOf(OrganizationMember(email = userEmail)),
    )

  @Test
  fun filterChips_wrapWholeChipsOntoNextRowWithoutWrappingTextInternally() =
    runDesktopComposeUiTest(width = 960, height = 800) {
      val organizations =
        listOf(
          org("org-1", "Kenya Forest Service"),
          org("org-2", "Mekong Delta Mangrove Alliance"),
          org("org-3", "Open Foris Community"),
          org("org-4", "Template testers"),
        )
      val uiState =
        DashboardSurveysUiState(
          signedInUserEmail = userEmail,
          organizations = organizations,
        )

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

      val allBounds = onNodeWithContentDescription("All").getUnclippedBoundsInRoot()
      val templateBounds =
        onNodeWithContentDescription("Template testers").getUnclippedBoundsInRoot()

      for (name in listOf("My surveys") + organizations.map { it.name }) {
        val bounds = onNodeWithContentDescription(name).getUnclippedBoundsInRoot()
        assertTrue(
          bounds.height <= allBounds.height + 1.dp,
          "Expected chip '$name' to stay single-line (height=${bounds.height}, all=${allBounds.height})",
        )
      }

      assertTrue(
        templateBounds.top >= allBounds.bottom,
        "Expected 'Template testers' chip to wrap cleanly onto the next row " +
          "(templateTop=${templateBounds.top}, allBottom=${allBounds.bottom})",
      )
      val rowGap = templateBounds.top - allBounds.bottom
      assertTrue(
        rowGap <= 10.dp,
        "Expected compact vertical spacing between chip rows (gap=$rowGap)",
      )
    }

  @Test
  fun filterChips_truncateLongOrganizationNameAtMaxWidthOnSingleLine() =
    runDesktopComposeUiTest(width = 1200, height = 800) {
      val longName =
        "International Association for Sustainable Forest Management and Conservation Research"
      val uiState =
        DashboardSurveysUiState(
          signedInUserEmail = userEmail,
          organizations = listOf(org("org-long", longName)),
        )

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

      val allBounds = onNodeWithContentDescription("All").getUnclippedBoundsInRoot()
      val longBounds = onNodeWithContentDescription(longName).getUnclippedBoundsInRoot()

      assertTrue(
        longBounds.height <= allBounds.height + 1.dp,
        "Expected long chip to stay single-line (height=${longBounds.height}, all=${allBounds.height})",
      )
      assertTrue(
        longBounds.width <= FlatFilterChipMaxWidth + 1.dp,
        "Expected long chip width (${longBounds.width}) to be bounded by $FlatFilterChipMaxWidth",
      )
    }
}
