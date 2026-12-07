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

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.library.LibraryPrograms
import org.openforis.collectone.web.ui.common.purpose.ProgramPicker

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

  @Test
  fun programChips_wrapWithTheSameGapBetweenRowsAsBetweenChips() =
    runDesktopComposeUiTest(width = 600, height = 600) {
      val programs = listOf("eudr", "uk_frc", "rainforest_alliance", "fairtrade", "organic")
      setContent {
        MaterialTheme {
          Row {
            ProgramPicker(
              programIds = programs,
              selectedIds = listOf("eudr"),
              onToggle = {},
              modifier = Modifier.width(520.dp),
            )
          }
        }
      }
      waitForIdle()

      val rows = programs.map { chipBounds(LibraryPrograms.label(it)) }.groupBy { it.top }.values
      assertTrue(rows.size > 1, "the chips should wrap onto several rows")
      val sharedRow = rows.first { it.size > 1 }.sortedBy { it.left }
      val columnGap = sharedRow[1].left - sharedRow[0].right

      rows
        .map { it.first() }
        .sortedBy { it.top }
        .zipWithNext { above, below -> below.top - above.bottom }
        .forEach { rowGap -> assertEquals(columnGap, rowGap, "row gap should match chip gap") }
    }

  private fun ComposeUiTest.chipBounds(label: String) =
    onNodeWithText(label).getUnclippedBoundsInRoot()
}
