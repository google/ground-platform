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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.ui.onboarding.OnboardingActions
import org.openforis.collectone.app.ui.onboarding.OnboardingUiState
import org.openforis.collectone.app.ui.onboarding.TermsOfServiceBodyRes
import org.openforis.collectone.app.ui.onboarding.splitTermsOfServiceParagraphs
import org.openforis.collectone.core.forms.ui.AppLightColorScheme
import org.openforis.collectone.core.forms.ui.AppTheme

@OptIn(ExperimentalTestApi::class)
class MobileTermsOfServiceTest {
  private val continueButton = "Continue"
  private val declineButton = "Decline"
  private val checkbox = "I have read and agree to the Collect One Terms of Service."

  private class RecordingActions(private val onTermsChecked: (Boolean) -> Unit) :
    OnboardingActions {
    var acceptCount = 0
    var declineCount = 0

    override fun signInWithGoogle() {
      // No-op in test stub.
    }

    override fun setTermsChecked(checked: Boolean) {
      onTermsChecked(checked)
    }

    override fun acceptTermsOfService() {
      acceptCount++
    }

    override fun declineTermsOfService() {
      declineCount++
    }

    override fun navigateBackFromDownloadSurvey() {
      // No-op in test stub.
    }

    override fun confirmSignOut() {
      // No-op in test stub.
    }

    override fun dismissSignOutPrompt() {
      // No-op in test stub.
    }

    override fun updateSearchQuery(query: String) {
      // No-op in test stub.
    }

    override fun clearSearchQuery() {
      // No-op in test stub.
    }

    override fun downloadSurvey(surveyId: String) {
      // No-op in test stub.
    }

    override fun promptRemoveDownloadedSurvey(surveyId: String) {
      // No-op in test stub.
    }

    override fun confirmRemoveDownloadedSurvey() {
      // No-op in test stub.
    }

    override fun dismissRemoveDownloadedSurvey() {
      // No-op in test stub.
    }

    override fun openSurvey(surveyId: String) {
      // No-op in test stub.
    }
  }

  @Test
  fun checkbox_startsUncheckedAndDisabledUntilScrolledToBottom_andContinueFollowsCheckbox() =
    runDesktopComposeUiTest(width = 412, height = 860) {
      var uiState by
        mutableStateOf(
          OnboardingUiState(
            isSignedIn = true,
            profile = AuthProfile("Maya Lin", "maya.lin@collect-one.example.org", "ML"),
          )
        )
      val actions = RecordingActions { checked ->
        uiState = uiState.copy(termsCheckboxChecked = checked)
      }

      setContent { AppTheme { TermsOfServiceScreen(uiState = uiState, actions = actions) } }
      waitForIdle()

      // Initial state: checkbox unchecked & disabled, Continue disabled.
      onNodeWithContentDescription(checkbox).assertIsDisplayed().assertIsOff().assertIsNotEnabled()
      onNodeWithContentDescription(continueButton).assertIsDisplayed().assertIsNotEnabled()

      // Clicking the disabled checkbox before scrolling does nothing.
      onNodeWithContentDescription(checkbox).performClick()
      waitForIdle()
      onNodeWithContentDescription(checkbox).assertIsOff().assertIsNotEnabled()
      onNodeWithContentDescription(continueButton).assertIsNotEnabled()

      // Partial scroll keeps the checkbox disabled.
      onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100f) }
      waitForIdle()
      onNodeWithContentDescription(checkbox).assertIsNotEnabled()
      onNodeWithContentDescription(continueButton).assertIsNotEnabled()

      // Scrolling to the bottom enables the checkbox (still unchecked, Continue still disabled).
      onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
        it(0f, 10_000f)
      }
      waitForIdle()
      onNodeWithContentDescription(checkbox).assertIsOff().assertIsEnabled()
      onNodeWithContentDescription(continueButton).assertIsNotEnabled()

      // Scrolling back up keeps the checkbox enabled.
      onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
        it(0f, -10_000f)
      }
      waitForIdle()
      onNodeWithContentDescription(checkbox).assertIsEnabled()

      // Checking enables Continue; unchecking disables Continue again.
      onNodeWithContentDescription(checkbox).performClick()
      waitForIdle()
      onNodeWithContentDescription(checkbox).assertIsOn()
      onNodeWithContentDescription(continueButton).assertIsEnabled()

      onNodeWithContentDescription(checkbox).performClick()
      waitForIdle()
      onNodeWithContentDescription(checkbox).assertIsOff()
      onNodeWithContentDescription(continueButton).assertIsNotEnabled()

      // Re-checking and tapping Continue accepts the terms.
      onNodeWithContentDescription(checkbox).performClick()
      waitForIdle()
      onNodeWithContentDescription(continueButton).performClick()
      waitForIdle()
      assertEquals(1, actions.acceptCount)
    }

  @Test
  fun decline_remainsEnabledBeforeScrolling() =
    runDesktopComposeUiTest(width = 412, height = 860) {
      val actions = RecordingActions {}
      setContent {
        AppTheme {
          TermsOfServiceScreen(
            uiState =
              OnboardingUiState(
                isSignedIn = true,
                profile = AuthProfile("Maya Lin", "maya.lin@collect-one.example.org", "ML"),
              ),
            actions = actions,
          )
        }
      }
      waitForIdle()

      onNodeWithContentDescription(declineButton).assertIsEnabled().performClick()
      waitForIdle()
      assertEquals(1, actions.declineCount)
    }

  @Test
  fun buttonArea_hasTheSameBackgroundAsTheRestOfTheScreen() =
    runDesktopComposeUiTest(width = 412, height = 860) {
      setContent {
        AppTheme(darkTheme = false) {
          TermsOfServiceScreen(
            uiState =
              OnboardingUiState(
                isSignedIn = true,
                profile = AuthProfile("Maya Lin", "maya.lin@collect-one.example.org", "ML"),
              ),
            actions = RecordingActions {},
          )
        }
      }
      waitForIdle()

      val bitmap = onRoot().captureToImage().asSkiaBitmap()
      val surface = AppLightColorScheme.surface.toArgb()
      // The screen's start margin, beside the terms and beside the buttons, and just above the
      // buttons, where a bar of its own would show an edge or a shadow.
      val buttonsTop = onNodeWithContentDescription(declineButton).fetchSemanticsNode().boundsInRoot
      val margin = bitmap.width * 4 / 412
      assertEquals(surface, bitmap.getColor(margin, bitmap.height / 2), "beside the terms")
      assertEquals(surface, bitmap.getColor(margin, bitmap.height - margin - 1), "beside buttons")
      val scale = bitmap.height / 860f
      val aboveButtons = (buttonsTop.top * scale).toInt() - (14 * scale).toInt()
      assertEquals(surface, bitmap.getColor(margin, aboveButtons), "above the buttons")
    }

  @Test
  fun readOnly_hidesAcceptanceControlsAndBackDoesNotDecline() =
    runDesktopComposeUiTest(width = 412, height = 860) {
      val actions = RecordingActions {}
      var backCount = 0
      setContent {
        AppTheme {
          TermsOfServiceScreen(
            uiState =
              OnboardingUiState(
                isSignedIn = true,
                hasAcceptedTerms = true,
                profile = AuthProfile("Maya Lin", "maya.lin@collect-one.example.org", "ML"),
              ),
            actions = actions,
            readOnly = true,
            onBack = { backCount++ },
          )
        }
      }
      waitForIdle()

      val firstParagraph = runBlocking {
        splitTermsOfServiceParagraphs(getString(TermsOfServiceBodyRes)).first()
      }
      onNodeWithText(firstParagraph).assertIsDisplayed()
      onNodeWithContentDescription(checkbox).assertDoesNotExist()
      onNodeWithContentDescription(declineButton).assertDoesNotExist()
      onNodeWithContentDescription(continueButton).assertDoesNotExist()

      onNodeWithContentDescription("Back").assertIsDisplayed().performClick()
      waitForIdle()

      assertEquals(1, backCount)
      assertEquals(0, actions.declineCount)
      assertEquals(0, actions.acceptCount)
    }

  @Test
  fun whenTermsAlreadyAccepted_defaultsToReadOnly() =
    runDesktopComposeUiTest(width = 412, height = 860) {
      val actions = RecordingActions {}
      setContent {
        AppTheme {
          TermsOfServiceScreen(
            uiState =
              OnboardingUiState(
                isSignedIn = true,
                hasAcceptedTerms = true,
                profile = AuthProfile("Maya Lin", "maya.lin@collect-one.example.org", "ML"),
              ),
            actions = actions,
          )
        }
      }
      waitForIdle()

      val firstParagraph = runBlocking {
        splitTermsOfServiceParagraphs(getString(TermsOfServiceBodyRes)).first()
      }
      onNodeWithText(firstParagraph).assertIsDisplayed()
      onNodeWithContentDescription(checkbox).assertDoesNotExist()
      onNodeWithContentDescription(declineButton).assertDoesNotExist()
      onNodeWithContentDescription(continueButton).assertDoesNotExist()
    }
}
