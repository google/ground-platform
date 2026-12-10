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
package org.openforis.collectone.app.ui.common.device

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.DeviceFormFactor
import org.openforis.collectone.ui.AppTheme
import org.openforis.collectone.ui.LocalContainOverlaysInBounds

@OptIn(ExperimentalTestApi::class)
class DeviceFrameTest {
  @Test
  fun openApkAndIosBuildsChips_renderAndInvokeCallbacksIndependently() =
    runDesktopComposeUiTest(width = 900, height = 900) {
      var apkOpens = 0
      var iosOpens = 0
      setContent {
        AppTheme {
          DevicePreviewFrame(
            deviceTitle = "Collect One Mobile UI",
            isDarkTheme = false,
            onOpenApkBuilds = { apkOpens++ },
            onOpenIosBuilds = { iosOpens++ },
          ) {
            Text("Screen")
          }
        }
      }

      onNodeWithText("Android APK").assertExists()
      onNodeWithText("iOS IPA").assertExists()
      onNodeWithContentDescription("Open Android APK builds").assertExists()
      onNodeWithContentDescription("Open iOS Simulator IPA builds").assertExists()

      onNodeWithText("iOS IPA").performClick()
      assertEquals(0, apkOpens)
      assertEquals(1, iosOpens)

      onNodeWithText("Android APK").performClick()
      assertEquals(1, apkOpens)
      assertEquals(1, iosOpens)
    }

  @Test
  fun buildLinkChips_omittedWhenCallbacksAreNull() =
    runDesktopComposeUiTest(width = 900, height = 900) {
      setContent {
        AppTheme {
          DevicePreviewFrame(deviceTitle = "Form Preview", isDarkTheme = false) { Text("Screen") }
        }
      }

      onNodeWithText("Android APK").assertDoesNotExist()
      onNodeWithText("iOS IPA").assertDoesNotExist()
    }

  @Test
  fun devicePreviewFrame_wiresFormFactorAndSimulationCallbacks() =
    runDesktopComposeUiTest(width = 900, height = 900) {
      var selectedFactor: DeviceFormFactor? = null
      var rotations = 0
      var themeToggles = 0
      var airplaneToggles = 0
      var walkCloserClicks = 0

      setContent {
        AppTheme {
          DevicePreviewFrame(
            deviceTitle = "Collect One Mobile UI",
            isDarkTheme = false,
            onSelectFormFactor = { selectedFactor = it },
            onRotateDevice = { rotations++ },
            onToggleDarkTheme = { themeToggles++ },
            isAirplaneMode = false,
            onToggleAirplaneMode = { airplaneToggles++ },
            onWalkCloser = { walkCloserClicks++ },
          ) {
            Text("Screen")
          }
        }
      }

      onNodeWithText("Tablet").performClick()
      onNodeWithText("Rotate").performClick()
      onNodeWithText("Light").performClick()
      onNodeWithText("Airplane mode").performClick()
      onNodeWithText("Walk closer").performClick()

      assertEquals(DeviceFormFactor.TABLET, selectedFactor)
      assertEquals(1, rotations)
      assertEquals(1, themeToggles)
      assertEquals(1, airplaneToggles)
      assertEquals(1, walkCloserClicks)
    }

  @Test
  fun deviceFrame_providesContainedOverlaysInBounds() =
    runDesktopComposeUiTest(width = 900, height = 900) {
      var containOverlays = false
      setContent {
        AppTheme {
          DevicePreviewFrame(deviceTitle = "Form Preview", isDarkTheme = false) {
            containOverlays = LocalContainOverlaysInBounds.current
            Text("Screen")
          }
        }
      }
      waitForIdle()
      assertTrue(containOverlays)
    }
}
