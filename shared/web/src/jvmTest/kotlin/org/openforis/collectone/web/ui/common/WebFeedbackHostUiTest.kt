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
package org.openforis.collectone.web.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.model.FeedbackPlatform
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.ui.AppTheme
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.feedback.feedbackTarget

@OptIn(ExperimentalTestApi::class)
class WebFeedbackHostUiTest {

  private val sampleDiagnostics =
    DeviceDiagnostics(
      deviceName = "Chrome 132",
      osVersion = "macOS 15",
      appVersion = "2.1.0",
      platform = FeedbackPlatform.WEB,
      buildNumber = "a1b2c3d",
    )

  private fun fakeFeedbackRepository(
    onSubmit: (FeedbackDraft) -> String = { "fb-web" }
  ): FeedbackRepository =
    object : FeedbackRepository {
      override suspend fun submit(draft: FeedbackDraft): String = onSubmit(draft)
    }

  @Test
  fun primaryMouseExtraLongPress_opensDialogWithTargetElementAndSubmits() = runComposeUiTest {
    val submitted = mutableListOf<FeedbackDraft>()
    val repo =
      object : FeedbackRepository {
        override suspend fun submit(draft: FeedbackDraft): String {
          submitted += draft
          return "fb-web-1"
        }
      }

    setContent {
      AppTheme {
        WebFeedbackHost(
          feedbackRepository = repo,
          deviceInfoProvider = DeviceInfoProvider { sampleDiagnostics },
          fallbackElementId = { "web.screen.surveys" },
          reporterName = { "Maya Lin" },
          reporterEmail = { "maya.lin@collect-one.example.org" },
          holdDurationMs = 200L,
        ) {
          Box(
            modifier =
              Modifier.size(160.dp)
                .feedbackTarget("web.surveys.new_survey_button")
                .testTag("web_target_box")
          ) {
            Text("New survey")
          }
        }
      }
    }

    onNodeWithTag("web_target_box").performMouseInput {
      moveTo(Offset(20f, 20f))
      press(MouseButton.Primary)
    }
    mainClock.advanceTimeBy(300L)
    waitForIdle()
    onNodeWithTag("web_target_box").performMouseInput { release(MouseButton.Primary) }
    waitForIdle()

    onNodeWithTag(WEB_FEEDBACK_DIALOG_TAG).assertIsDisplayed()
    onNodeWithTag("web_feedback_diagnostics_toggle").performClick()
    waitForIdle()
    onNodeWithText("web.surveys.new_survey_button").performScrollTo().assertIsDisplayed()
    onNodeWithText("Web").performScrollTo().assertIsDisplayed()
    onNodeWithText("2.1.0").performScrollTo().assertIsDisplayed()
    onNodeWithText("a1b2c3d").performScrollTo().assertIsDisplayed()
    onNodeWithText("Maya Lin").performScrollTo().assertIsDisplayed()

    onNodeWithTag("web_feedback_submit_button").assertIsNotEnabled()
    onNodeWithTag("web_feedback_description_field")
      .performScrollTo()
      .performTextInput("Button label clipped")
    onNodeWithTag("web_feedback_submit_button").assertIsEnabled().performClick()
    waitForIdle()

    assertEquals(1, submitted.size)
    val draft = submitted.single()
    assertEquals(FeedbackCategory.BUG, draft.category)
    assertEquals("Button label clipped", draft.description)
    assertEquals("web.surveys.new_survey_button", draft.uiElementId)
    assertEquals(sampleDiagnostics, draft.diagnostics)
  }

  @Test
  fun secondaryMouseLongPress_doesNotOpenDialog() = runComposeUiTest {
    val repo = fakeFeedbackRepository { "fb-unused" }

    setContent {
      AppTheme {
        WebFeedbackHost(
          feedbackRepository = repo,
          deviceInfoProvider = DeviceInfoProvider { sampleDiagnostics },
          fallbackElementId = { "web.screen.surveys" },
          holdDurationMs = 200L,
        ) {
          Box(modifier = Modifier.size(160.dp).testTag("web_target_box")) { Text("Surveys") }
        }
      }
    }

    onNodeWithTag("web_target_box").performMouseInput {
      moveTo(Offset(20f, 20f))
      press(MouseButton.Secondary)
    }
    mainClock.advanceTimeBy(300L)
    waitForIdle()
    onNodeWithTag("web_target_box").performMouseInput { release(MouseButton.Secondary) }
    waitForIdle()

    onNodeWithTag(WEB_FEEDBACK_DIALOG_TAG).assertDoesNotExist()
  }

  @Test
  fun touchExtraLongPressOutsideTarget_usesFallbackRouteElementId() = runComposeUiTest {
    val submitted = mutableListOf<FeedbackDraft>()
    val repo = fakeFeedbackRepository { draft ->
      submitted += draft
      "fb-web-2"
    }

    setContent {
      AppTheme {
        WebFeedbackHost(
          feedbackRepository = repo,
          deviceInfoProvider = DeviceInfoProvider { sampleDiagnostics },
          fallbackElementId = { "web.screen.survey_dashboard" },
          holdDurationMs = 200L,
        ) {
          Box(modifier = Modifier.size(160.dp).testTag("web_untagged_box")) { Text("Dashboard") }
        }
      }
    }

    onNodeWithTag("web_untagged_box").performTouchInput { down(Offset(20f, 20f)) }
    mainClock.advanceTimeBy(300L)
    waitForIdle()
    onNodeWithTag("web_untagged_box").performTouchInput { up() }
    waitForIdle()

    onNodeWithTag(WEB_FEEDBACK_DIALOG_TAG).assertIsDisplayed()
    onNodeWithTag("web_feedback_description_field").performTextInput("Map legend overlaps")
    onNodeWithTag("web_feedback_submit_button").performClick()
    waitForIdle()

    assertEquals(1, submitted.size)
    assertEquals("web.screen.survey_dashboard", submitted.single().uiElementId)
  }

  @Test
  fun overflowTrigger_opensDialogWithOverflowElementId() = runComposeUiTest {
    val submitted = mutableListOf<FeedbackDraft>()
    val repo = fakeFeedbackRepository { draft ->
      submitted += draft
      "fb-web-3"
    }

    setContent {
      AppTheme {
        WebFeedbackHost(
          feedbackRepository = repo,
          deviceInfoProvider = DeviceInfoProvider { sampleDiagnostics },
          fallbackElementId = { "web.screen.surveys" },
          holdDurationMs = 200L,
        ) {
          val openFeedback = LocalOpenWebFeedback.current
          Column {
            Button(
              onClick = { openFeedback?.invoke() },
              modifier = Modifier.testTag("open_feedback_menu_button"),
            ) {
              Text("Send feedback")
            }
          }
        }
      }
    }

    onNodeWithTag("open_feedback_menu_button").performClick()
    waitForIdle()

    onNodeWithTag(WEB_FEEDBACK_DIALOG_TAG).assertIsDisplayed()
    onNodeWithTag("web_feedback_description_field").performTextInput("Opened from menu")
    onNodeWithTag("web_feedback_submit_button").performClick()
    waitForIdle()

    assertEquals(1, submitted.size)
    assertEquals("web.header.overflow.feedback", submitted.single().uiElementId)
  }
}
