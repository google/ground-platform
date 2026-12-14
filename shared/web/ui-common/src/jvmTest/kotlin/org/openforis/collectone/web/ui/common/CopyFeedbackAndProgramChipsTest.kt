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

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.Test

/** Copy buttons' "Copied" confirmation and the spacing of the program chips. */
@OptIn(ExperimentalTestApi::class)
class CopyFeedbackAndProgramChipsTest {

  @Test
  fun copyButton_showsCopied_thenOffersToCopyAgainAfterAFewSeconds() =
    runDesktopComposeUiTest(width = 400, height = 200) {
      mainClock.autoAdvance = false
      setContent {
        MaterialTheme {
          val feedback = rememberCopyFeedback("https://example.org/s/1")
          TextButton(onClick = feedback::markCopied) {
            CopyButtonContent(
              copied = feedback.copied,
              copyLabel = "Copy link",
              copiedLabel = "Copied",
            )
          }
        }
      }
      mainClock.advanceTimeBy(100)
      onNodeWithText("Copy link").assertIsDisplayed()

      onNodeWithText("Copy link").performClick()
      mainClock.advanceTimeBy(COPIED_FEEDBACK_MILLIS - 500)
      onNodeWithText("Copied").assertIsDisplayed()
      onNodeWithText("Copy link").assertDoesNotExist()

      // Copying again restarts the wait instead of ending at the first press's time.
      onNodeWithText("Copied").performClick()
      mainClock.advanceTimeBy(COPIED_FEEDBACK_MILLIS - 500)
      onNodeWithText("Copied").assertIsDisplayed()

      mainClock.advanceTimeBy(1_000)
      onNodeWithText("Copy link").assertIsDisplayed()
      onNodeWithText("Copied").assertDoesNotExist()
    }
}
