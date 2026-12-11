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

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.SampleSurveysData
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.ui.common.SURVEY_VISIBILITY_ICON_TAG
import org.openforis.collectone.mobile.ui.navigation.MobileRoute
import org.openforis.collectone.mobile.ui.navigation.runMobileNavigationTest
import org.openforis.collectone.mobile.ui.surveys.SwitchDownloadedSurveysSubScreen
import org.openforis.collectone.ui.AppTheme

@OptIn(ExperimentalTestApi::class)
class MobileSurveyCardLayoutTest {

  @Test
  fun downloadSurveyScreen_cardsHaveConsistentHeightButtonSemanticsAndCatalogFeatures() =
    runMobileNavigationTest {
      val state = show(MobileRoute.DownloadSurvey)
      val surveys = state.viewModels.dashboardSurveys.uiState.value.surveys

      // Non-downloaded catalog survey (Mekong Delta) renders map features from SurveyOverview
      // before full entity datasets are downloaded.
      val mekong = surveys.first { it.id == "00000035-caf4-571e-b907-f506f92666ab" }
      assertFalse(mekong.isDownloaded)
      assertTrue(
        mekong.thumbnail.features.isNotEmpty(),
        "Expected catalog survey thumbnail to carry map features from SurveyOverview",
      )

      val kenya = surveys.first { it.id == "00000033-6b50-51cd-ac94-baea2ea06d65" }
      assertTrue(kenya.isDownloaded)

      it.onNodeWithContentDescription("Search surveys").performTextReplacement("Mekong")
      it.waitForIdle()
      it
        .onNodeWithContentDescription(mekong.title, useUnmergedTree = true)
        .assertHeightIsEqualTo(308.dp)
      it.onNodeWithContentDescription("Download ${mekong.title}").assertIsDisplayed()

      it.onNodeWithContentDescription("Search surveys").performTextReplacement("Kenya Coffee")
      it.waitForIdle()
      // A downloaded survey has no Open button: its card opens it, and is described that way.
      it
        .onNodeWithContentDescription("Open ${kenya.title}", useUnmergedTree = true)
        .assertHeightIsEqualTo(308.dp)
        .assertHasClickAction()
      it.onNodeWithText("Available offline", useUnmergedTree = true).assertIsDisplayed()
      it.onNodeWithContentDescription("More options for ${kenya.title}").assertIsDisplayed()
      it
        .onNode(
          hasText("Open") and hasAnyAncestor(hasContentDescription("Open ${kenya.title}")),
          useUnmergedTree = true,
        )
        .assertDoesNotExist()

      // Public survey shows a visibility icon instead of a thumbnail chip. On mobile the icon has
      // no tooltip; its label is only its accessibility description.
      val publicSurvey = surveys.first { it.isPublicData }
      it.onNodeWithContentDescription("Search surveys").performTextReplacement(publicSurvey.title)
      it.waitForIdle()
      it.onNodeWithText("Public data", useUnmergedTree = true).assertDoesNotExist()
      val visibilityIcon =
        it.onNodeWithTag("$SURVEY_VISIBILITY_ICON_TAG-${publicSurvey.id}", useUnmergedTree = true)
      visibilityIcon.assertIsDisplayed()
      it.onNodeWithContentDescription("Public data", useUnmergedTree = true).assertExists()
      visibilityIcon.performMouseInput { moveTo(center) }
      it.waitForIdle()
      it.onNodeWithText("Public data").assertDoesNotExist()
      visibilityIcon.performMouseInput { exit() }
      it.waitForIdle()

      // Restricted and organization surveys get a visibility icon too.
      for ((policy, label) in
        listOf(
          SharingPolicy.RESTRICTED to "Restricted",
          SharingPolicy.ORGANIZATION to "Anyone in the organization",
        )) {
        val survey = surveys.first { it.sharingPolicy == policy }
        it.onNodeWithContentDescription("Search surveys").performTextReplacement(survey.title)
        it.waitForIdle()
        val icon =
          it.onNodeWithTag("$SURVEY_VISIBILITY_ICON_TAG-${survey.id}", useUnmergedTree = true)
        icon.assertIsDisplayed()
        it.onNodeWithContentDescription(label, useUnmergedTree = true).assertExists()
        icon.performMouseInput { moveTo(center) }
        it.waitForIdle()
        it.onNodeWithText(label).assertDoesNotExist()
        icon.performMouseInput { exit() }
        it.waitForIdle()
      }
    }

  @Test
  fun downloadSurveyScreen_overflowMenuRemovesADownloadedSurveyOnlyAfterConfirmation() =
    runMobileNavigationTest {
      val state = show(MobileRoute.DownloadSurvey)
      val kenya =
        state.viewModels.dashboardSurveys.uiState.value.surveys.first {
          it.id == "00000033-6b50-51cd-ac94-baea2ea06d65"
        }
      fun isKenyaDownloaded() =
        state.viewModels.dashboardSurveys.uiState.value.surveys
          .first { survey -> survey.id == kenya.id }
          .isDownloaded
      it.onNodeWithContentDescription("Search surveys").performTextReplacement("Kenya Coffee")
      it.waitForIdle()

      // The menu's item only asks; the dialog warns about unsent data and needing a connection.
      it.onNodeWithContentDescription("More options for ${kenya.title}").performClick()
      it.waitForIdle()
      it.onNodeWithText("Remove from device").performClick()
      it.waitForIdle()
      it.onNodeWithText("Remove from device?").assertIsDisplayed()
      it
        .onNodeWithText("hasn't been uploaded yet will be lost", substring = true)
        .assertIsDisplayed()
      it.onNodeWithText("network connection", substring = true).assertIsDisplayed()
      assertTrue(isKenyaDownloaded())

      it.onNodeWithText("Cancel").performClick()
      it.waitForIdle()
      it.onNodeWithText("Remove from device?").assertDoesNotExist()
      assertTrue(isKenyaDownloaded())

      it.onNodeWithContentDescription("More options for ${kenya.title}").performClick()
      it.waitForIdle()
      it.onNodeWithText("Remove from device").performClick()
      it.waitForIdle()
      it.onNodeWithText("Remove").performClick()
      it.waitForIdle()
      assertFalse(isKenyaDownloaded())
      it.onNodeWithContentDescription("Download ${kenya.title}").assertIsDisplayed()
    }

  @Test
  fun downloadSurveyScreen_downloadOnlyDownloads_andTheCardThenOpensTheSurvey() =
    runMobileNavigationTest {
      val state = show(MobileRoute.DownloadSurvey)
      val mekongId = "00000035-caf4-571e-b907-f506f92666ab"
      fun mekong() =
        state.viewModels.dashboardSurveys.uiState.value.surveys.first { survey ->
          survey.id == mekongId
        }
      val title = mekong().title
      assertFalse(mekong().isDownloaded)
      it.onNodeWithContentDescription("Search surveys").performTextReplacement("Mekong")
      it.waitForIdle()

      it.onNodeWithContentDescription("Download $title").performClick()
      it.waitForIdle()

      // Downloaded, but still on Download survey: the survey wasn't opened.
      assertTrue(mekong().isDownloaded)
      assertEquals(MobileRoute.DownloadSurvey, state.navigator.backStack.last())
      it.onNodeWithContentDescription("Search surveys").assertIsDisplayed()
      it.onNodeWithText("Available offline", useUnmergedTree = true).assertIsDisplayed()

      // Tapping the downloaded survey's card opens it.
      it.onNodeWithContentDescription("Open $title").performClick()
      it.waitForIdle()
      assertEquals(MobileRoute.MainSurvey, state.navigator.backStack.last())
      assertEquals(mekongId, state.dataHolder.appData.value.activeSurveyId)
    }

  @Test
  fun downloadSurveyScreen_marksOnlyTheSurveyTheUserHasOpenAsCurrent() =
    runDesktopComposeUiTest(width = 412, height = 915) {
      val sample = SampleSurveysData.defaultSampleSurveys().first()
      val current = sample.copy(id = "open", title = "Open survey", isDownloaded = true)
      val other = sample.copy(id = "other", title = "Other survey", isDownloaded = true)

      setContent {
        AppTheme(darkTheme = false) {
          Column {
            listOf(current, other).forEach { survey ->
              SurveyListItemCard(
                survey = survey,
                organizationName = null,
                onDownloadClick = {},
                onRemoveClick = {},
                onOpenSurveyClick = {},
                isCurrent = survey.id == current.id,
              )
            }
          }
        }
      }

      onAllNodesWithText("Current survey", useUnmergedTree = true).assertCountEquals(1)
      onNode(
          hasText("Current survey") and hasAnyAncestor(hasContentDescription("Open Open survey")),
          useUnmergedTree = true,
        )
        .assertIsDisplayed()
    }

  @Test
  fun switchDownloadedSurveysSubScreen_cardsKeepExact260DpHeightAcrossStates() =
    runDesktopComposeUiTest(width = 412, height = 915) {
      val sample = SampleSurveysData.defaultSampleSurveys().first()
      val activeCard =
        sample.copy(
          id = "dl-active",
          title = "Short title",
          description = "",
          isDownloaded = true,
        )
      val inactiveUnavailableCard =
        sample.copy(
          id = "dl-inactive",
          title = "Extended two-line mangrove restoration and coastal carbon plot inventory 2026",
          description =
            "Multi-line description covering transect walks, canopy cover quadrats, and community nursery survival audits across coastal wards.",
          isDownloaded = true,
          state = SurveyLifecycleState.CLOSED,
        )

      val opened = mutableListOf<String>()

      setContent {
        AppTheme(darkTheme = false) {
          SwitchDownloadedSurveysSubScreen(
            downloadedSurveys = listOf(inactiveUnavailableCard, activeCard),
            activeSurveyId = activeCard.id,
            onOpenSurvey = { opened += it },
            onBrowseMoreSurveys = {},
            onBack = {},
          )
        }
      }
      waitForIdle()

      val currentCard = onNode(hasClickAction() and hasText(activeCard.title, substring = true))
      val otherCard =
        onNode(hasClickAction() and hasText("Extended two-line mangrove", substring = true))
      currentCard.assertHeightIsEqualTo(260.dp)

      // The survey the user has open is listed first, though it came second, and is labelled.
      assertTrue(
        currentCard.fetchSemanticsNode().positionInRoot.y <
          otherCard.fetchSemanticsNode().positionInRoot.y
      )
      onNodeWithText("Current survey", useUnmergedTree = true).assertIsDisplayed()
      onNodeWithText("Closed", useUnmergedTree = true).assertIsDisplayed()
      onNodeWithText("ACTIVE", useUnmergedTree = true).assertDoesNotExist()

      // The cards have no Open or Switch buttons; tapping a card opens its survey.
      onNodeWithText("Open", useUnmergedTree = true).assertDoesNotExist()
      onNodeWithText("Switch", useUnmergedTree = true).assertDoesNotExist()
      otherCard.performScrollTo().assertHeightIsEqualTo(260.dp).performClick()
      currentCard.performScrollTo().performClick()
      waitForIdle()
      assertEquals(listOf(inactiveUnavailableCard.id, activeCard.id), opened)
    }

  @Test
  fun downloadSurveyScreen_filterChipsDefaultToOpenAndClosedSurveysShowClosedChipAtEndOfOrg() =
    runMobileNavigationTest {
      val state = show(MobileRoute.DownloadSurvey)
      val surveys = state.viewModels.dashboardSurveys.uiState.value.surveys
      val closedSurvey = surveys.first { it.isClosed }

      // The "Surveys shared with you" heading is replaced by All / Open / Closed filter chips,
      // with Open selected by default.
      it.onNodeWithText("Surveys shared with you", substring = true).assertDoesNotExist()
      it.onNodeWithText("Open").assertIsDisplayed().assertIsSelected()
      it.onNodeWithText("All").assertIsDisplayed().assertIsNotSelected()
      it.onNodeWithText("Closed").assertIsDisplayed().assertIsNotSelected()

      // Under default "Open" filter, searching for the closed survey returns no matches.
      it.onNodeWithContentDescription("Search surveys").performTextReplacement(closedSurvey.title)
      it.waitForIdle()
      it
        .onNodeWithContentDescription("Open ${closedSurvey.title}", useUnmergedTree = true)
        .assertDoesNotExist()

      // Switching to "Closed" shows the closed survey with its "Closed" badge.
      it.onNode(hasText("Closed") and isSelectable()).performClick()
      it.waitForIdle()
      it.onNode(hasText("Closed") and isSelectable()).assertIsSelected()
      val closedCardDesc =
        if (closedSurvey.isDownloaded) "Open ${closedSurvey.title}" else closedSurvey.title
      it.onNodeWithContentDescription(closedCardDesc, useUnmergedTree = true).assertIsDisplayed()
      it
        .onNode(
          hasText("Closed") and hasAnyAncestor(hasContentDescription(closedCardDesc)),
          useUnmergedTree = true,
        )
        .assertIsDisplayed()

      // Switching to "All" also shows the closed survey with its "Closed" badge.
      it.onNode(hasText("All") and isSelectable()).performClick()
      it.waitForIdle()
      it.onNode(hasText("All") and isSelectable()).assertIsSelected()
      it.onNodeWithContentDescription(closedCardDesc, useUnmergedTree = true).assertIsDisplayed()
      it
        .onNode(
          hasText("Closed") and hasAnyAncestor(hasContentDescription(closedCardDesc)),
          useUnmergedTree = true,
        )
        .assertIsDisplayed()
    }
}
