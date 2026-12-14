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
package org.openforis.collectone.app.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The dialogs of native media capture ([PlatformMediaCaptureOverlays]). */
@OptIn(ExperimentalTestApi::class)
class MediaCaptureOverlaysTest {

  @AfterTest
  fun clearOverlay() {
    MediaCaptureUi.overlay = null
    MediaCaptureUi.isHostRecreating = false
  }

  @Test
  fun showsNothingUntilACaptureNeedsADialog() = runDesktopComposeUiTest {
    setContent { MaterialTheme { PlatformMediaCaptureOverlays() } }

    onNodeWithText("Allow camera access").assertDoesNotExist()
  }

  @Test
  fun permissionRationale_leavingTheScreenDeclines() = runDesktopComposeUiTest {
    val choices = mutableListOf<String>()
    MediaCaptureUi.overlay =
      MediaCaptureOverlay.PermissionRationale(
        onContinue = { choices += "continue" },
        onDismiss = {
          choices += "not now"
          MediaCaptureUi.overlay = null
        },
      )
    var isScreenShown by mutableStateOf(true)
    setContent { MaterialTheme { if (isScreenShown) PlatformMediaCaptureOverlays() } }
    waitForIdle()

    isScreenShown = false
    waitForIdle()

    assertEquals(listOf("not now"), choices)
  }

  @Test
  fun permissionRationale_staysWhenItsScreenIsRecreated() = runDesktopComposeUiTest {
    val choices = mutableListOf<String>()
    MediaCaptureUi.overlay =
      MediaCaptureOverlay.PermissionRationale(
        onContinue = {
          choices += "continue"
          MediaCaptureUi.overlay = null
        },
        onDismiss = { choices += "not now" },
      )
    var isScreenShown by mutableStateOf(true)
    setContent { MaterialTheme { if (isScreenShown) PlatformMediaCaptureOverlays() } }
    waitForIdle()

    // What a rotation does on Android: the old screen goes, a new one replaces it.
    MediaCaptureUi.isHostRecreating = true
    isScreenShown = false
    waitForIdle()
    MediaCaptureUi.isHostRecreating = false
    isScreenShown = true
    waitForIdle()

    assertTrue(choices.isEmpty())
    onNodeWithText("Continue").performClick()
    waitForIdle()
    assertEquals(listOf("continue"), choices)
  }

  @Test
  fun permissionRationale_explainsThePermissionAndOffersToContinueOrNot() =
    runDesktopComposeUiTest {
      val choices = mutableListOf<String>()
      fun show() {
        MediaCaptureUi.overlay =
          MediaCaptureOverlay.PermissionRationale(
            onContinue = {
              choices += "continue"
              MediaCaptureUi.overlay = null
            },
            onDismiss = {
              choices += "not now"
              MediaCaptureUi.overlay = null
            },
          )
      }
      show()
      setContent { MaterialTheme { PlatformMediaCaptureOverlays() } }

      onNodeWithText("Allow camera access").assertExists()
      onNodeWithText("Continue").performClick()
      waitForIdle()
      onNodeWithText("Allow camera access").assertDoesNotExist()

      show()
      waitForIdle()
      onNodeWithText("Allow camera access").assertExists()
      onNodeWithText("Not now").performClick()
      waitForIdle()

      assertEquals(listOf("continue", "not now"), choices)
      assertNull(MediaCaptureUi.overlay)
    }
}
