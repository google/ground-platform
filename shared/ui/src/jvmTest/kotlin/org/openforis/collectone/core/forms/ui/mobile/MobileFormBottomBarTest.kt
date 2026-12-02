/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.ui.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.ui.AppTheme

/** Layout of the mobile form's bottom bar: the primary action's label is never cut short. */
@OptIn(ExperimentalTestApi::class)
class MobileFormBottomBarTest {

  private fun SkikoComposeUiTest.showBar(
    width: Dp,
    backLabel: String,
    primaryLabel: String,
    stepCounter: String = "12 / 34",
    onBack: () -> Unit = {},
    onPrimary: () -> Unit = {},
  ) = setContent {
    AppTheme {
      Box(modifier = Modifier.width(width)) {
        MobileFormBottomBar(
          backLabel = backLabel,
          canGoBack = true,
          onBack = onBack,
          stepCounter = stepCounter,
          stepCounterDescription = "34 steps",
          onOpenSteps = {},
        ) {
          MobileFormPrimaryButton(label = primaryLabel, onClick = onPrimary, showArrow = true)
        }
      }
    }
  }

  private fun SemanticsNodeInteraction.isTruncated(): Boolean {
    val layouts = mutableListOf<TextLayoutResult>()
    fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
    // Not `hasVisualOverflow`: a one-line text that doesn't wrap reports a width overflow even
    // when it fits.
    val layout = layouts.single()
    return (0 until layout.lineCount).any { layout.isLineEllipsized(it) }
  }

  @Test
  fun wideBar_showsEveryLabelInFull() =
    runDesktopComposeUiTest(width = 412, height = 200) {
      showBar(width = 412.dp, backLabel = "Back", primaryLabel = "Next")

      assertFalse(onNodeWithText("Back", useUnmergedTree = true).isTruncated())
      assertFalse(onNodeWithText("Next", useUnmergedTree = true).isTruncated())
      assertFalse(onNodeWithText("12 / 34", useUnmergedTree = true).isTruncated())
    }

  @Test
  fun wideBar_keepsTheStepChipCentered() =
    runDesktopComposeUiTest(width = 412, height = 200) {
      showBar(width = 412.dp, backLabel = "Back", primaryLabel = "Review")

      val chip = onNodeWithText("12 / 34").getUnclippedBoundsInRoot()
      val chipCenter = (chip.left + chip.right) / 2
      assertTrue(chipCenter > 196.dp && chipCenter < 216.dp, "chip center at $chipCenter")
    }

  @Test
  fun narrowBarWithLongLabels_keepsThePrimaryLabelWhole_andShrinksBackToItsArrow() =
    runDesktopComposeUiTest(width = 320, height = 200) {
      var backs = 0
      // French labels on a small phone: the three don't fit next to each other in full.
      showBar(
        width = 320.dp,
        backLabel = "Précédent",
        primaryLabel = "Suivant",
        onBack = { backs++ },
      )

      assertFalse(onNodeWithText("Suivant", useUnmergedTree = true).isTruncated())
      assertFalse(onNodeWithText("12 / 34", useUnmergedTree = true).isTruncated())
      // Back keeps its action and its name for screen readers, without the visible label.
      onNodeWithText("Précédent").assertDoesNotExist()
      onNodeWithContentDescription("Précédent").performClick()
      assertEquals(1, backs)

      // Nothing overlaps or leaves the bar.
      val back = onNodeWithContentDescription("Précédent").getUnclippedBoundsInRoot()
      val chip = onNodeWithText("12 / 34").getUnclippedBoundsInRoot()
      val primary = onNodeWithText("Suivant").getUnclippedBoundsInRoot()
      assertTrue(back.left >= 0.dp && back.right <= chip.left, "back $back, chip $chip")
      assertTrue(chip.right <= primary.left, "chip $chip, primary $primary")
      assertTrue(primary.right <= 320.dp, "primary $primary")
    }

  @Test
  fun mediumBarWithLongLabels_keepsThePrimaryLabelWhole() =
    runDesktopComposeUiTest(width = 360, height = 200) {
      showBar(width = 360.dp, backLabel = "Précédent", primaryLabel = "Vérifier")

      assertFalse(onNodeWithText("Vérifier", useUnmergedTree = true).isTruncated())
    }

  @Test
  fun truncationCheck_detectsALabelThatDoesNotFit() =
    runDesktopComposeUiTest(width = 412, height = 200) {
      // Guards the checks above: a primary button squeezed into 80 dp does cut its label.
      setContent {
        AppTheme {
          Box(modifier = Modifier.width(80.dp)) {
            MobileFormPrimaryButton(label = "Suivant", onClick = {}, showArrow = true)
          }
        }
      }

      assertTrue(onNodeWithText("Suivant", useUnmergedTree = true).isTruncated())
    }

  @Test
  fun primaryAction_isClickable_andBackCanBeDisabled() =
    runDesktopComposeUiTest(width = 412, height = 200) {
      var primary = 0
      setContent {
        AppTheme {
          MobileFormBottomBar(
            backLabel = "Back",
            canGoBack = false,
            onBack = {},
            stepCounter = "1 / 3",
            stepCounterDescription = "3 steps",
            onOpenSteps = {},
          ) {
            MobileFormPrimaryButton(label = "Next", onClick = { primary++ }, showArrow = true)
          }
        }
      }

      onNodeWithText("Back").assertIsNotEnabled()
      onNodeWithText("Next").assertIsEnabled().performClick()
      assertEquals(1, primary)
    }
}
