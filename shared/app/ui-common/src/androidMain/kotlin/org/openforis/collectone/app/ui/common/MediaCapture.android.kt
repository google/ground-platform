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
package org.openforis.collectone.app.ui.common

import org.openforis.collectone.core.forms.media.MediaCaptureKind
import org.openforis.collectone.core.forms.ui.MediaCaptureHandler

/** Android captures and picks media once the app's activity attaches [AndroidMediaCaptureHost]. */
actual val isPlatformMediaPickerAvailable: Boolean
  get() = AndroidMediaCaptureHost.isAttached

/** Capture goes through the system camera and the in-app recorder, not an in-page overlay. */
internal actual val isPlatformLiveCaptureAvailable: Boolean = false

internal actual val platformPrefersFileInputCapture: Boolean = true

actual fun openPlatformMediaPicker(
  accept: String,
  capture: String,
  maxPixels: Int,
  onResult: (PlatformPickResult) -> Unit,
) {
  AndroidMediaCaptureHost.open(accept, capture, maxPixels, onResult)
}

internal actual fun openPlatformLiveCapture(
  kind: MediaCaptureKind,
  facing: String,
  maxPixels: Int,
  onResult: (PlatformPickResult) -> Unit,
) {
  onResult(MediaCaptureFailures.unavailable("Android captures through openPlatformMediaPicker."))
}

/** The app never attaches simulated media to a record; without a host, capture fails. */
internal actual fun defaultMediaCaptureFallback(): MediaCaptureHandler? = null
