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
package org.openforis.collectone.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.ui.controls.TextButton

@OptIn(ExperimentalTestApi::class)
class AppOverlaysTest {
  @Test
  fun localContainOverlaysInBounds_defaultsToFalse() =
    runDesktopComposeUiTest(width = 480, height = 640) {
      var defaultValue = true
      setContent { AppTheme { defaultValue = LocalContainOverlaysInBounds.current } }
      waitForIdle()
      assertFalse(defaultValue)
    }

  @Test
  fun alertDialogOverlay_defaultMode_usesMaterialDialogAndDismissesOnScrimClick() =
    runDesktopComposeUiTest(width = 600, height = 640) {
      var dismissCount = 0
      var confirmCount = 0

      setContent {
        AppTheme {
          AlertDialogOverlay(
            onDismissRequest = { dismissCount++ },
            title = { Text("Delete item?") },
            text = { Text("This action cannot be undone.") },
            dismissButton = { TextButton(onClick = { dismissCount++ }) { Text("Cancel") } },
            confirmButton = { TextButton(onClick = { confirmCount++ }) { Text("Delete") } },
          )
        }
      }
      waitForIdle()

      onNode(isDialog()).assertExists()
      onNodeWithText("Delete item?").assertExists()
      onNodeWithText("This action cannot be undone.").assertExists()

      onNodeWithText("Delete").performClick()
      waitForIdle()
      assertEquals(1, confirmCount)

      onAllNodes(isRoot()).onLast().performTouchInput { click(Offset(8f, 8f)) }
      waitForIdle()
      assertEquals(1, dismissCount)
    }

  @Test
  fun alertDialogOverlay_tallScrollableBody_keepsConfirmButtonVisibleAndHonorsMaxWidth() =
    runDesktopComposeUiTest(width = 800, height = 500) {
      var confirmCount = 0

      setContent {
        AppTheme {
          AlertDialogOverlay(
            onDismissRequest = {},
            maxWidth = 480.dp,
            title = { Text("Basemap") },
            text = {
              Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Box(modifier = Modifier.fillMaxWidth().height(900.dp).testTag("tall_body"))
              }
            },
            confirmButton = { TextButton(onClick = { confirmCount++ }) { Text("Done") } },
          )
        }
      }
      waitForIdle()

      val bodyBounds = onNodeWithTag("tall_body").getUnclippedBoundsInRoot()
      val bodyWidth = bodyBounds.right - bodyBounds.left
      assertTrue(
        bodyWidth > 340.dp,
        "wider maxWidth should give body more than default width, got $bodyWidth",
      )

      val doneBounds = onNodeWithText("Done").getUnclippedBoundsInRoot()
      assertTrue(
        doneBounds.bottom <= 500.dp,
        "confirm button ($doneBounds) should remain inside the 500.dp viewport",
      )
      onNodeWithText("Done").performClick()
      waitForIdle()
      assertEquals(1, confirmCount)
    }

  @Test
  fun alertDialogOverlay_containedMode_staysInParentBoundsAndDismissesOnScrimClick() =
    runDesktopComposeUiTest(width = 600, height = 640) {
      var dismissCount = 0
      var confirmCount = 0

      setContent {
        AppTheme {
          CompositionLocalProvider(LocalContainOverlaysInBounds provides true) {
            Box(modifier = Modifier.size(360.dp, 520.dp).testTag("device_host")) {
              AlertDialogOverlay(
                onDismissRequest = { dismissCount++ },
                title = { Text("Contained title") },
                text = { Text("Contained body") },
                confirmButton = { TextButton(onClick = { confirmCount++ }) { Text("OK") } },
              )
            }
          }
        }
      }
      waitForIdle()

      onNode(isDialog()).assertDoesNotExist()
      onNodeWithText("Contained title").assertExists()

      val hostBounds = onNodeWithTag("device_host").getUnclippedBoundsInRoot()
      val titleBounds = onNodeWithText("Contained title").getUnclippedBoundsInRoot()
      assertTrue(titleBounds.left >= hostBounds.left)
      assertTrue(titleBounds.right <= hostBounds.right)
      assertTrue(titleBounds.top >= hostBounds.top)
      assertTrue(titleBounds.bottom <= hostBounds.bottom)

      onNodeWithText("OK").performClick()
      waitForIdle()
      assertEquals(1, confirmCount)
      assertEquals(0, dismissCount)

      // Tap the scrim at the top-left corner of the host bounds to dismiss.
      onNodeWithTag("device_host").performTouchInput { click(Offset(8f, 8f)) }
      waitForIdle()
      assertEquals(1, dismissCount)
    }

  @Test
  fun modalBottomSheetOverlay_defaultMode_usesMaterialSheetRespectsMaxHeightAndDismissesOnScrimClick() =
    runDesktopComposeUiTest(width = 420, height = 720) {
      var dismissCount = 0
      val cappedHeight = 280.dp

      setContent {
        AppTheme {
          ModalBottomSheetOverlay(
            onDismissRequest = { dismissCount++ },
            showDragHandle = false,
            maxHeight = cappedHeight,
            sheetModifier = Modifier.testTag("native_sheet"),
          ) {
            Column(modifier = Modifier.fillMaxWidth().height(500.dp)) { Text("Native sheet") }
          }
        }
      }
      waitForIdle()

      onNode(isDialog()).assertExists()
      onNodeWithText("Native sheet").assertExists()

      val sheetBounds = onNodeWithTag("native_sheet").getUnclippedBoundsInRoot()
      val sheetHeight = sheetBounds.bottom - sheetBounds.top
      assertTrue(
        sheetHeight <= cappedHeight + 1.dp,
        "sheet height ($sheetHeight) should not exceed $cappedHeight",
      )
      assertTrue(
        sheetBounds.bottom >= 720.dp - 1.dp,
        "sheet ($sheetBounds) should be docked to the bottom of the 720.dp viewport",
      )
      assertTrue(
        sheetBounds.top >= 720.dp - cappedHeight - 1.dp,
        "sheet ($sheetBounds) should not be docked to the top of the viewport",
      )

      onNodeWithContentDescription("Close sheet").performClick()
      mainClock.advanceTimeBy(1_000L)
      waitForIdle()
      assertEquals(1, dismissCount)
    }

  @Test
  fun modalBottomSheetOverlay_containedMode_staysInParentBoundsAndDismissesOnScrimClick() =
    runDesktopComposeUiTest(width = 600, height = 640) {
      var dismissCount = 0
      val cappedHeight = 220.dp

      setContent {
        AppTheme {
          CompositionLocalProvider(LocalContainOverlaysInBounds provides true) {
            Box(modifier = Modifier.size(360.dp, 520.dp).testTag("sheet_host")) {
              ModalBottomSheetOverlay(
                onDismissRequest = { dismissCount++ },
                maxHeight = cappedHeight,
                sheetModifier = Modifier.testTag("contained_sheet"),
              ) {
                Column(modifier = Modifier.fillMaxWidth().height(400.dp)) {
                  Text("Contained sheet")
                }
              }
            }
          }
        }
      }
      waitForIdle()

      onNode(isDialog()).assertDoesNotExist()
      onNodeWithText("Contained sheet").assertExists()

      val hostBounds = onNodeWithTag("sheet_host").getUnclippedBoundsInRoot()
      val sheetBounds = onNodeWithTag("contained_sheet").getUnclippedBoundsInRoot()
      val sheetHeight = sheetBounds.bottom - sheetBounds.top
      assertTrue(
        sheetHeight <= cappedHeight + 1.dp,
        "sheet height ($sheetHeight) should not exceed $cappedHeight",
      )
      assertTrue(sheetBounds.bottom <= hostBounds.bottom + 1.dp)
      assertTrue(sheetBounds.right <= hostBounds.right + 1.dp)

      // Tap the scrim near the top of the host bounds to dismiss.
      onRoot().performTouchInput { click(Offset(8f, 8f)) }
      waitForIdle()
      assertEquals(1, dismissCount)
    }
}
