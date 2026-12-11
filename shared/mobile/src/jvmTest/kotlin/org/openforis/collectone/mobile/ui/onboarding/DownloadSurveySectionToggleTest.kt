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
package org.openforis.collectone.mobile.ui.onboarding

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import kotlin.test.Test
import org.openforis.collectone.mobile.ui.navigation.MobileRoute
import org.openforis.collectone.mobile.ui.navigation.runMobileNavigationTest

/**
 * A section heading of Download survey's list shows its expand/collapse control, and collapses its
 * section, only while it is at its own place in the list, not while it is pinned over its surveys.
 */
@OptIn(ExperimentalTestApi::class)
class DownloadSurveySectionToggleTest {

  @Test
  fun pinnedSectionHeading_hidesItsCollapseControl_andDoesNotCollapseTheSection() =
    runMobileNavigationTest {
      val state = show(MobileRoute.DownloadSurvey)
      val uiState = state.viewModels.onboarding.uiState.value
      val (sectionTitle, sectionSurveys) =
        downloadSurveySections(
            uiState.filteredSurveys.matchingStatusFilter(DownloadSurveyFilter.OPEN),
            uiState.organizationNames,
            "Public",
          )
          .first()
      val heading = "$sectionTitle (${sectionSurveys.size})"
      val firstSurvey = sectionSurveys.first()
      val firstCard =
        if (firstSurvey.isDownloaded) "Open ${firstSurvey.title}" else firstSurvey.title
      fun firstSectionToggle() =
        it.onNode(
          hasTestTag(DOWNLOAD_SURVEY_SECTION_TOGGLE_TAG) and hasAnySibling(hasText(heading)),
          useUnmergedTree = true,
        )
      fun scrollListBy(pixels: Float) {
        it.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
          scrollBy ->
          scrollBy(0f, pixels)
        }
        it.waitForIdle()
      }

      // At the top of the list, the heading is at its own place and shows the control.
      firstSectionToggle().assertExists()

      // Scrolled a little, the heading is pinned over its first survey: no control, and tapping
      // the heading leaves the section as it is.
      scrollListBy(60f)
      firstSectionToggle().assertDoesNotExist()
      it.onNodeWithText(heading).performClick()
      it.waitForIdle()
      it.onNodeWithContentDescription(firstCard, useUnmergedTree = true).assertExists()

      // Back at the top, the control returns and the heading collapses the section.
      scrollListBy(-60f)
      firstSectionToggle().assertExists()
      it.onNodeWithText(heading).performClick()
      it.waitForIdle()
      it.onNodeWithContentDescription(firstCard, useUnmergedTree = true).assertDoesNotExist()
    }
}
