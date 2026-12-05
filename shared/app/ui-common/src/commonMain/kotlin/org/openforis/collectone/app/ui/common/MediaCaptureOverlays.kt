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

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.DialogProperties
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_cancel
import org.openforis.collectone.app.resources.app_continue
import org.openforis.collectone.app.resources.app_media_camera_blocked
import org.openforis.collectone.app.resources.app_media_camera_denied
import org.openforis.collectone.app.resources.app_media_camera_rationale_message
import org.openforis.collectone.app.resources.app_media_camera_rationale_title
import org.openforis.collectone.app.resources.app_media_capture_failed
import org.openforis.collectone.app.resources.app_media_capture_unavailable
import org.openforis.collectone.app.resources.app_media_microphone_blocked
import org.openforis.collectone.app.resources.app_media_microphone_denied
import org.openforis.collectone.app.resources.app_media_microphone_rationale_message
import org.openforis.collectone.app.resources.app_media_microphone_rationale_title
import org.openforis.collectone.app.resources.app_media_rationale_not_now
import org.openforis.collectone.app.resources.app_media_recording_failed
import org.openforis.collectone.app.resources.app_media_recording_stop
import org.openforis.collectone.app.resources.app_media_recording_title
import org.openforis.collectone.core.forms.ui.FormUiText
import org.openforis.collectone.core.forms.ui.controls.TextButton

/** A device permission that capturing media needs. */
enum class MediaCapturePermission {
  /** Photos and video. */
  CAMERA,

  /** Audio recordings. */
  MICROPHONE,
}

/**
 * The failures the Android and iOS capture bridges report, each with the English text for logs and
 * the localized one for the collector.
 */
internal object MediaCaptureFailures {
  /** The user declined [permission] when asked; the app may ask again. */
  fun denied(permission: MediaCapturePermission): PlatformPickResult.Failed =
    when (permission) {
      MediaCapturePermission.CAMERA ->
        failed("Camera permission denied.", FormUiText.Resource(Res.string.app_media_camera_denied))
      MediaCapturePermission.MICROPHONE ->
        failed(
          "Microphone permission denied.",
          FormUiText.Resource(Res.string.app_media_microphone_denied),
        )
    }

  /** [permission] is turned off for the app; only the device's settings can turn it back on. */
  fun blocked(permission: MediaCapturePermission): PlatformPickResult.Failed =
    when (permission) {
      MediaCapturePermission.CAMERA ->
        failed(
          "Camera permission is turned off in the device settings.",
          FormUiText.Resource(Res.string.app_media_camera_blocked),
        )
      MediaCapturePermission.MICROPHONE ->
        failed(
          "Microphone permission is turned off in the device settings.",
          FormUiText.Resource(Res.string.app_media_microphone_blocked),
        )
    }

  /** The device has no camera, camera app, or picker that can serve the request. */
  fun unavailable(detail: String = "No camera, recorder, or picker can serve this request.") =
    failed(detail, FormUiText.Resource(Res.string.app_media_capture_unavailable))

  /** The captured or picked file couldn't be read or processed. */
  fun unreadable(detail: String = "Couldn't read the captured media.") =
    failed(detail, FormUiText.Resource(Res.string.app_media_capture_failed))

  /** The microphone couldn't start recording. */
  fun recordingFailed() =
    failed("Couldn't start recording.", FormUiText.Resource(Res.string.app_media_recording_failed))

  private fun failed(message: String, localized: FormUiText) =
    PlatformPickResult.Failed(message, localized)
}

/**
 * Whether a permission request that came back denied means the permission is blocked (only the
 * device's settings can grant it) rather than declined this once.
 *
 * Android doesn't report this directly. A blocked permission no longer warrants a rationale
 * ([showRationaleAfter] is false) and either warranted one before the request, so this denial was
 * the final one, or was answered by the system without showing its dialog, i.e. faster than a
 * person could ([promptMillis]). A first request that the user dismisses also warrants no rationale
 * afterwards, but neither of the other two holds, so it isn't taken for a block.
 */
internal fun isPermissionBlocked(
  showRationaleBefore: Boolean,
  showRationaleAfter: Boolean,
  promptMillis: Long,
): Boolean =
  !showRationaleAfter && (showRationaleBefore || promptMillis < INSTANT_PERMISSION_ANSWER_MILLIS)

/** A permission answer faster than this came from the system, not from a person. */
private const val INSTANT_PERMISSION_ANSWER_MILLIS = 250L

/**
 * A microphone recording in progress, started and stopped by the recorder dialog of
 * [PlatformMediaCaptureOverlays]. Each recorder is used once.
 */
internal interface PlatformAudioRecorder {
  /** Starts recording. Returns false if the microphone couldn't be started. */
  fun start(): Boolean

  /** Stops recording and returns the recording, or `null` if nothing usable was recorded. */
  suspend fun stop(): PickedMediaFile?

  /** Stops recording and discards what was recorded. Safe to call at any point. */
  fun cancel()
}

/** A dialog the Android and iOS capture bridges ask the screen to show; see [MediaCaptureUi]. */
internal sealed interface MediaCaptureOverlay {
  /**
   * Explains why the app needs [permission], before asking again a user who declined it.
   * [onContinue] asks with the system dialog; [onDismiss] doesn't.
   */
  class PermissionRationale(
    val permission: MediaCapturePermission,
    val onContinue: () -> Unit,
    val onDismiss: () -> Unit,
  ) : MediaCaptureOverlay

  /**
   * Records audio with [recorder] until the user stops or cancels; [onResult] gets the outcome,
   * once. The recording's progress is kept here rather than in the dialog, so a recording carries
   * on when the dialog is recreated with its screen (see [MediaCaptureUi.isHostRecreating]).
   */
  class AudioRecording(
    val recorder: PlatformAudioRecorder,
    private val onResult: (PlatformPickResult) -> Unit,
  ) : MediaCaptureOverlay {
    /** When [recorder] started, or `null` before it has. */
    var startedAt: TimeMark? = null

    /** Whether the outcome was delivered. */
    var isFinished = false
      private set

    /** Delivers [result], unless an outcome was delivered already. */
    fun finish(result: PlatformPickResult) {
      if (isFinished) return
      isFinished = true
      onResult(result)
    }
  }
}

/**
 * The dialog a capture bridge wants on screen, if any. The bridges run outside composition (they're
 * called from button handlers and system callbacks), so they post dialogs here and
 * [PlatformMediaCaptureOverlays] shows them.
 */
internal object MediaCaptureUi {
  var overlay: MediaCaptureOverlay? by mutableStateOf(null)

  /**
   * Whether the screen is being torn down only to be rebuilt at once (an Android activity recreated
   * for a rotation or another configuration change). A dialog removed meanwhile is about to come
   * back, so it leaves its capture running instead of cancelling it.
   */
  var isHostRecreating = false
}

/**
 * Shows the dialogs of native media capture (the audio recorder, the permission rationale) over the
 * screen that hosts media questions. Place it once in a screen that provides a
 * [PlatformMediaCaptureHandler]; it shows nothing until a capture needs a dialog, and never on
 * platforms whose capture has its own UI (the web).
 */
@Composable
fun PlatformMediaCaptureOverlays() {
  when (val overlay = MediaCaptureUi.overlay) {
    null -> Unit
    is MediaCaptureOverlay.PermissionRationale -> PermissionRationaleDialog(overlay)
    is MediaCaptureOverlay.AudioRecording -> AudioRecorderDialog(overlay)
  }
}

@Composable
private fun PermissionRationaleDialog(overlay: MediaCaptureOverlay.PermissionRationale) {
  val (title, message) =
    when (overlay.permission) {
      MediaCapturePermission.CAMERA ->
        Res.string.app_media_camera_rationale_title to Res.string.app_media_camera_rationale_message
      MediaCapturePermission.MICROPHONE ->
        Res.string.app_media_microphone_rationale_title to
          Res.string.app_media_microphone_rationale_message
    }
  // Leaving the screen with the question unanswered declines, so the capture doesn't stay pending.
  DisposableEffect(overlay) {
    onDispose {
      if (MediaCaptureUi.overlay === overlay && !MediaCaptureUi.isHostRecreating) {
        overlay.onDismiss()
      }
    }
  }
  AlertDialog(
    onDismissRequest = overlay.onDismiss,
    title = { Text(stringResource(title)) },
    text = { Text(stringResource(message)) },
    confirmButton = {
      TextButton(onClick = overlay.onContinue) { Text(stringResource(Res.string.app_continue)) }
    },
    dismissButton = {
      TextButton(onClick = overlay.onDismiss) {
        Text(stringResource(Res.string.app_media_rationale_not_now))
      }
    },
  )
}

/**
 * Records from the microphone while it's on screen, showing the elapsed time. Stop keeps the
 * recording and Cancel (or Back) discards it; a tap outside does neither, so a recording isn't lost
 * by accident. Leaving the screen discards the recording, unless the screen is only being recreated
 * ([MediaCaptureUi.isHostRecreating]): then the recording carries on in the dialog that replaces
 * this one.
 */
@Composable
private fun AudioRecorderDialog(overlay: MediaCaptureOverlay.AudioRecording) {
  val scope = rememberCoroutineScope()
  var elapsedMillis by
    remember(overlay) {
      mutableLongStateOf(overlay.startedAt?.elapsedNow()?.inWholeMilliseconds ?: 0L)
    }
  var isStopping by remember(overlay) { mutableStateOf(false) }

  LaunchedEffect(overlay) {
    var startedAt = overlay.startedAt
    if (startedAt == null) {
      if (!overlay.recorder.start()) {
        overlay.finish(MediaCaptureFailures.recordingFailed())
        return@LaunchedEffect
      }
      startedAt = TimeSource.Monotonic.markNow()
      overlay.startedAt = startedAt
    }
    while (true) {
      elapsedMillis = startedAt.elapsedNow().inWholeMilliseconds
      delay(RECORDING_CLOCK_TICK_MILLIS)
    }
  }
  DisposableEffect(overlay) {
    onDispose {
      if (!overlay.isFinished && !isStopping && !MediaCaptureUi.isHostRecreating) {
        overlay.recorder.cancel()
        overlay.finish(PlatformPickResult.Cancelled)
      }
    }
  }

  val cancel = {
    if (!isStopping) {
      overlay.recorder.cancel()
      overlay.finish(PlatformPickResult.Cancelled)
    }
  }
  AlertDialog(
    onDismissRequest = cancel,
    properties = DialogProperties(dismissOnClickOutside = false),
    title = { Text(stringResource(Res.string.app_media_recording_title)) },
    text = {
      Text(formatRecordingTime(elapsedMillis), style = MaterialTheme.typography.displaySmall)
    },
    confirmButton = {
      TextButton(
        enabled = !isStopping,
        onClick = {
          isStopping = true
          scope.launch {
            val result =
              try {
                overlay.recorder.stop()?.let { PlatformPickResult.Picked(it) }
                  ?: MediaCaptureFailures.unreadable()
              } catch (_: CancellationException) {
                // The screen closed while the recording was being read back.
                overlay.recorder.cancel()
                PlatformPickResult.Cancelled
              }
            overlay.finish(result)
          }
        },
      ) {
        Text(stringResource(Res.string.app_media_recording_stop))
      }
    },
    dismissButton = {
      TextButton(enabled = !isStopping, onClick = cancel) {
        Text(stringResource(Res.string.app_cancel))
      }
    },
  )
}

/** Formats a recording's elapsed time as `m:ss`. */
internal fun formatRecordingTime(millis: Long): String {
  val totalSeconds = millis.coerceAtLeast(0) / 1000
  return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

private const val RECORDING_CLOCK_TICK_MILLIS = 200L
