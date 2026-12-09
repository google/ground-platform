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
package org.openforis.collectone.mobile.ui.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.openforis.collectone.app.domain.model.CapturedScreenshot
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.app.domain.repository.ScreenCaptureClient
import org.openforis.collectone.ui.AppTheme
import org.openforis.collectone.ui.feedback.feedbackTarget

@OptIn(ExperimentalTestApi::class)
class FeedbackHostUiTest {

  private val sampleDiagnostics =
    DeviceDiagnostics(
      deviceName = "Pixel 8",
      osVersion = "Android 15 (API 35)",
      appVersion = "2.1.0",
    )

  @Test
  fun extraLongPress_opensSheetWithDiagnosticsAndSubmitsFeedback() = runComposeUiTest {
    val submitted = mutableListOf<FeedbackDraft>()
    var captureCount = 0
    val screenshot = CapturedScreenshot(bytes = byteArrayOf(10, 20, 30), mimeType = "image/jpeg")
    val repo =
      object : FeedbackRepository {
        override suspend fun submit(draft: FeedbackDraft): String {
          submitted += draft
          return "fb-ui-1"
        }
      }

    setContent {
      AppTheme {
        CompositionLocalProvider(
          LocalScreenCaptureClient provides
            ScreenCaptureClient {
              captureCount++
              screenshot
            }
        ) {
          FeedbackHost(
            feedbackRepository = repo,
            deviceInfoProvider = DeviceInfoProvider { sampleDiagnostics },
            fallbackElementId = { "mobile.screen.main_survey" },
            holdDurationMs = 200L,
          ) {
            Box(
              modifier =
                Modifier.size(120.dp)
                  .feedbackTarget("mobile.map.layers_button")
                  .testTag("target_box")
            ) {
              Text("Layers")
            }
          }
        }
      }
    }

    onNodeWithTag("target_box").performTouchInput { down(Offset(20f, 20f)) }
    mainClock.advanceTimeBy(300L)
    waitForIdle()
    onNodeWithTag("target_box").performTouchInput { up() }
    waitForIdle()

    assertEquals(1, captureCount)
    onNodeWithText("Provide feedback").assertIsDisplayed()
    onNodeWithText("mobile.map.layers_button").assertIsDisplayed()
    onNodeWithText("Pixel 8").assertIsDisplayed()
    onNodeWithText("Android 15 (API 35)").assertIsDisplayed()
    onNodeWithText("2.1.0").assertIsDisplayed()

    // Description is required.
    onNodeWithTag("feedback_submit_button").assertIsNotEnabled()

    // Select Improvement, type description, and submit with screenshot attached.
    onNodeWithTag("feedback_category_improvement").performClick()
    onNodeWithTag("feedback_description_field").performTextInput("Make layer labels larger")
    onNodeWithTag("feedback_submit_button").assertIsEnabled().performClick()
    waitForIdle()

    assertEquals(1, submitted.size)
    val draft = submitted.single()
    assertEquals(FeedbackCategory.IMPROVEMENT, draft.category)
    assertEquals("Make layer labels larger", draft.description)
    assertEquals("mobile.map.layers_button", draft.uiElementId)
    assertEquals(sampleDiagnostics, draft.diagnostics)
    assertNotNull(draft.screenshot)
  }

  @Test
  fun togglingScreenshotOff_omitsScreenshotFromSubmittedDraft() = runComposeUiTest {
    val submitted = mutableListOf<FeedbackDraft>()
    val screenshot = CapturedScreenshot(bytes = byteArrayOf(1, 2, 3), mimeType = "image/jpeg")
    val repo =
      object : FeedbackRepository {
        override suspend fun submit(draft: FeedbackDraft): String {
          submitted += draft
          return "fb-ui-2"
        }
      }

    setContent {
      AppTheme {
        ProvideFeedbackBottomSheet(
          session =
            FeedbackSession(
              uiElementId = "mobile.map.search_bar",
              diagnostics = sampleDiagnostics,
              screenshot = screenshot,
            ),
          isSubmitting = false,
          onDismiss = {},
          onSubmit = { submitted += it },
        )
      }
    }

    onNodeWithTag("feedback_screenshot_switch").performClick()
    onNodeWithTag("feedback_description_field").performTextInput("Search bar typo")
    onNodeWithTag("feedback_submit_button").performClick()
    waitForIdle()

    assertEquals(1, submitted.size)
    assertNull(submitted.single().screenshot)
    assertEquals(FeedbackCategory.BUG, submitted.single().category)
  }
}
