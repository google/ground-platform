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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.CapturedScreenshot
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.model.FeedbackPlatform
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
      platform = FeedbackPlatform.ANDROID,
      buildNumber = "a1b2c3d",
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
            reporterName = { "Maya Lin" },
            reporterEmail = { "maya.lin@collect-one.example.org" },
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
    expandFeedbackSheet()
    // Diagnostics included is collapsed by default.
    onNodeWithText("Diagnostics included").performScrollTo().assertIsDisplayed()
    onNodeWithText("Pixel 8").assertDoesNotExist()
    onNodeWithText("Maya Lin").assertDoesNotExist()

    // Expanding diagnostics reveals Name, Email, Element, Platform, Device, OS, App version, Build.
    onNodeWithTag("feedback_diagnostics_toggle").performScrollTo().performClick()
    waitForIdle()
    assertExpandedDiagnosticsDisplayed()

    // Toggling anonymous hides Name and Email from the diagnostics table, then toggling back shows
    // them.
    onNodeWithTag("feedback_anonymous_switch").performScrollTo().performClick()
    waitForIdle()
    onNodeWithText("Maya Lin").assertDoesNotExist()
    onNodeWithText("maya.lin@collect-one.example.org").assertDoesNotExist()
    onNodeWithTag("feedback_anonymous_switch").performScrollTo().performClick()
    waitForIdle()
    onNodeWithText("Maya Lin").performScrollTo().assertIsDisplayed()
    onNodeWithText("maya.lin@collect-one.example.org").performScrollTo().assertIsDisplayed()

    // Description is required.
    onNodeWithTag("feedback_submit_button").performScrollTo().assertIsNotEnabled()

    // Select Improvement, type description, and submit with screenshot attached.
    onNodeWithTag("feedback_category_improvement").performScrollTo().performClick()
    onNodeWithTag("feedback_description_field")
      .performScrollTo()
      .performTextInput("Make layer labels larger")
    onNodeWithTag("feedback_submit_button").performScrollTo().assertIsEnabled().performClick()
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

  @Test
  fun swipeUpOnFeedbackSheet_expandsSheetBeforeScrolling() = runComposeUiTest {
    setContent {
      AppTheme {
        ProvideFeedbackBottomSheet(
          session =
            FeedbackSession(
              uiElementId = "mobile.screen.data_collection",
              diagnostics = sampleDiagnostics,
            ),
          isSubmitting = false,
          onDismiss = {},
          onSubmit = {},
        )
      }
    }
    waitForIdle()

    val initialTop = onNodeWithTag("provide_feedback_sheet").getUnclippedBoundsInRoot().top
    expandFeedbackSheet()
    val expandedTop = onNodeWithTag("provide_feedback_sheet").getUnclippedBoundsInRoot().top
    assertTrue(
      expandedTop < initialTop - 40.dp,
      "Expected swiping up to expand the sheet (initialTop=$initialTop, expandedTop=$expandedTop)",
    )
  }

  private fun androidx.compose.ui.test.ComposeUiTest.assertExpandedDiagnosticsDisplayed() {
    onNodeWithText("Maya Lin").performScrollTo().assertIsDisplayed()
    onNodeWithText("maya.lin@collect-one.example.org").performScrollTo().assertIsDisplayed()
    onNodeWithText("mobile.map.layers_button").performScrollTo().assertIsDisplayed()
    onNodeWithText("Android").performScrollTo().assertIsDisplayed()
    onNodeWithText("Pixel 8").performScrollTo().assertIsDisplayed()
    onNodeWithText("Android 15 (API 35)").performScrollTo().assertIsDisplayed()
    onNodeWithText("2.1.0").performScrollTo().assertIsDisplayed()
    onNodeWithText("a1b2c3d").performScrollTo().assertIsDisplayed()
  }

  private fun androidx.compose.ui.test.ComposeUiTest.expandFeedbackSheet() {
    onNodeWithTag("provide_feedback_sheet").performTouchInput {
      swipeUp(startY = bottom * 0.5f, endY = 0f, durationMillis = 300L)
    }
    mainClock.advanceTimeBy(1_000L)
    waitForIdle()
  }
}
