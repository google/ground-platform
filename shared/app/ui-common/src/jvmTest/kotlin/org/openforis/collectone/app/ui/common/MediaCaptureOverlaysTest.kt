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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_media_recording_failed
import org.openforis.collectone.core.forms.media.InMemoryMediaContent
import org.openforis.collectone.core.forms.ui.FormUiText

/** The dialogs of native media capture ([PlatformMediaCaptureOverlays]). */
@OptIn(ExperimentalTestApi::class)
class MediaCaptureOverlaysTest {
  private val results = mutableListOf<PlatformPickResult>()

  @AfterTest
  fun clearOverlay() {
    MediaCaptureUi.overlay = null
    MediaCaptureUi.isHostRecreating = false
  }

  @Test
  fun showsNothingUntilACaptureNeedsADialog() = runDesktopComposeUiTest {
    setContent { MaterialTheme { PlatformMediaCaptureOverlays() } }

    onNodeWithText("Recording audio").assertDoesNotExist()
    onNodeWithText("Allow camera access").assertDoesNotExist()
  }

  @Test
  fun audioRecorder_recordsWhileShownAndStopKeepsTheRecording() = runDesktopComposeUiTest {
    val recorder = FakeRecorder()
    record(recorder)
    setContent { MaterialTheme { PlatformMediaCaptureOverlays() } }

    onNodeWithText("Recording audio").assertExists()
    assertEquals(listOf("start"), recorder.calls)
    assertTrue(results.isEmpty())

    onNodeWithText("Stop").performClick()
    waitForIdle()

    assertEquals(listOf("start", "stop"), recorder.calls)
    val picked = assertIs<PlatformPickResult.Picked>(results.single())
    assertEquals("audio/mp4", picked.file.mimeType)
    onNodeWithText("Recording audio").assertDoesNotExist()
  }

  @Test
  fun audioRecorder_cancelDiscardsTheRecording() = runDesktopComposeUiTest {
    val recorder = FakeRecorder()
    record(recorder)
    setContent { MaterialTheme { PlatformMediaCaptureOverlays() } }

    onNodeWithText("Cancel").performClick()
    waitForIdle()

    assertEquals(listOf("start", "cancel"), recorder.calls)
    assertEquals(listOf<PlatformPickResult>(PlatformPickResult.Cancelled), results)
  }

  @Test
  fun audioRecorder_reportsAMicrophoneThatCantStart() = runDesktopComposeUiTest {
    record(FakeRecorder(starts = false))
    setContent { MaterialTheme { PlatformMediaCaptureOverlays() } }
    waitForIdle()

    val failed = assertIs<PlatformPickResult.Failed>(results.single())
    assertEquals(
      FormUiText.Resource(Res.string.app_media_recording_failed),
      failed.localizedMessage,
    )
  }

  @Test
  fun audioRecorder_reportsAnEmptyRecordingAsUnreadable() = runDesktopComposeUiTest {
    record(FakeRecorder(recording = null))
    setContent { MaterialTheme { PlatformMediaCaptureOverlays() } }

    onNodeWithText("Stop").performClick()
    waitForIdle()

    assertIs<PlatformPickResult.Failed>(results.single())
  }

  @Test
  fun audioRecorder_leavingTheScreenDiscardsTheRecordingAndEndsTheCapture() =
    runDesktopComposeUiTest {
      val recorder = FakeRecorder()
      record(recorder)
      var isScreenShown by mutableStateOf(true)
      setContent { MaterialTheme { if (isScreenShown) PlatformMediaCaptureOverlays() } }
      waitForIdle()

      isScreenShown = false
      waitForIdle()

      assertEquals(listOf("start", "cancel"), recorder.calls)
      assertEquals(listOf<PlatformPickResult>(PlatformPickResult.Cancelled), results)
    }

  @Test
  fun audioRecorder_carriesOnWhenItsScreenIsRecreated() = runDesktopComposeUiTest {
    val recorder = FakeRecorder()
    record(recorder)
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

    assertEquals(listOf("start"), recorder.calls)
    assertTrue(results.isEmpty())
    onNodeWithText("Stop").performClick()
    waitForIdle()
    assertEquals(listOf("start", "stop"), recorder.calls)
    assertIs<PlatformPickResult.Picked>(results.single())
  }

  @Test
  fun permissionRationale_leavingTheScreenDeclines() = runDesktopComposeUiTest {
    val choices = mutableListOf<String>()
    MediaCaptureUi.overlay =
      MediaCaptureOverlay.PermissionRationale(
        permission = MediaCapturePermission.CAMERA,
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
  fun permissionRationale_explainsThePermissionAndOffersToContinueOrNot() =
    runDesktopComposeUiTest {
      val choices = mutableListOf<String>()
      fun show(permission: MediaCapturePermission) {
        MediaCaptureUi.overlay =
          MediaCaptureOverlay.PermissionRationale(
            permission = permission,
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
      show(MediaCapturePermission.CAMERA)
      setContent { MaterialTheme { PlatformMediaCaptureOverlays() } }

      onNodeWithText("Allow camera access").assertExists()
      onNodeWithText("Continue").performClick()
      waitForIdle()
      onNodeWithText("Allow camera access").assertDoesNotExist()

      show(MediaCapturePermission.MICROPHONE)
      waitForIdle()
      onNodeWithText("Allow microphone access").assertExists()
      onNodeWithText("Not now").performClick()
      waitForIdle()

      assertEquals(listOf("continue", "not now"), choices)
      assertNull(MediaCaptureUi.overlay)
    }

  /** Shows the recorder dialog over [recorder], as a capture bridge does. */
  private fun record(recorder: PlatformAudioRecorder) {
    MediaCaptureUi.overlay =
      MediaCaptureOverlay.AudioRecording(recorder) { result ->
        MediaCaptureUi.overlay = null
        results += result
      }
  }

  private class FakeRecorder(
    private val starts: Boolean = true,
    private val recording: PickedMediaFile? =
      PickedMediaFile(
        "recording.m4a",
        "audio/mp4",
        InMemoryMediaContent("aac".encodeUtf8()),
        1_500L,
        null,
        null,
      ),
  ) : PlatformAudioRecorder {
    val calls = mutableListOf<String>()

    override fun start(): Boolean {
      calls += "start"
      return starts
    }

    override suspend fun stop(): PickedMediaFile? {
      calls += "stop"
      return recording
    }

    override fun cancel() {
      calls += "cancel"
    }
  }
}
