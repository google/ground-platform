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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_continue
import org.openforis.collectone.app.resources.app_media_camera_blocked
import org.openforis.collectone.app.resources.app_media_camera_denied
import org.openforis.collectone.app.resources.app_media_camera_rationale_message
import org.openforis.collectone.app.resources.app_media_camera_rationale_title
import org.openforis.collectone.app.resources.app_media_capture_failed
import org.openforis.collectone.app.resources.app_media_capture_unavailable
import org.openforis.collectone.app.resources.app_media_rationale_not_now
import org.openforis.collectone.ui.FormUiText
import org.openforis.collectone.ui.controls.TextButton

/**
 * The failures the Android capture bridge reports, each with the English text for logs and the
 * localized one for the collector.
 */
internal object MediaCaptureFailures {
  /** The user declined the camera permission when asked; the app may ask again. */
  fun cameraDenied(): PlatformPickResult.Failed =
    failed("Camera permission denied.", FormUiText.Resource(Res.string.app_media_camera_denied))

  /** The camera permission is turned off for the app; only the device's settings can change it. */
  fun cameraBlocked(): PlatformPickResult.Failed =
    failed(
      "Camera permission is turned off in the device settings.",
      FormUiText.Resource(Res.string.app_media_camera_blocked),
    )

  /** The device has no camera, camera app, or picker that can serve the request. */
  fun unavailable(detail: String = "No camera or picker can serve this request.") =
    failed(detail, FormUiText.Resource(Res.string.app_media_capture_unavailable))

  /** The captured or picked file couldn't be read or processed. */
  fun unreadable(detail: String = "Couldn't read the captured media.") =
    failed(detail, FormUiText.Resource(Res.string.app_media_capture_failed))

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

/** A dialog the Android capture bridge asks the screen to show; see [MediaCaptureUi]. */
internal sealed interface MediaCaptureOverlay {
  /**
   * Explains why the app needs the camera, before asking again a user who declined it. [onContinue]
   * asks with the system dialog; [onDismiss] doesn't.
   */
  class PermissionRationale(val onContinue: () -> Unit, val onDismiss: () -> Unit) :
    MediaCaptureOverlay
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
 * Shows the dialogs of native media capture (the permission rationale) over the screen that hosts
 * media questions. Place it once in a screen that provides a [PlatformMediaCaptureHandler]; it
 * shows nothing until a capture needs a dialog, and never on platforms whose capture has its own UI
 * (the web).
 */
@Composable
fun PlatformMediaCaptureOverlays() {
  when (val overlay = MediaCaptureUi.overlay) {
    null -> Unit
    is MediaCaptureOverlay.PermissionRationale -> PermissionRationaleDialog(overlay)
  }
}

@Composable
private fun PermissionRationaleDialog(overlay: MediaCaptureOverlay.PermissionRationale) {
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
    title = { Text(stringResource(Res.string.app_media_camera_rationale_title)) },
    text = { Text(stringResource(Res.string.app_media_camera_rationale_message)) },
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
