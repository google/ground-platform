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

import org.openforis.collectone.ui.MediaCaptureHandler
import org.openforis.collectone.ui.SimulatedMediaCaptureHandler

@JsFun("() => typeof window !== 'undefined' && !!window.AppMediaCaptureBridge")
private external fun jsHasMediaCaptureBridge(): Boolean

@JsFun(
  "() => typeof window !== 'undefined' && !!window.AppMediaCaptureBridge && " +
    "!!window.AppMediaCaptureBridge.isLiveCaptureSupported && " +
    "window.AppMediaCaptureBridge.isLiveCaptureSupported()"
)
private external fun jsIsLiveCaptureSupported(): Boolean

@JsFun(
  "() => typeof window !== 'undefined' && !!window.AppMediaCaptureBridge && " +
    "!!window.AppMediaCaptureBridge.prefersFileInputCapture && " +
    "window.AppMediaCaptureBridge.prefersFileInputCapture()"
)
private external fun jsPrefersFileInputCapture(): Boolean

@JsFun(
  "(accept, capture, maxPixels, callback) => " +
    "window.AppMediaCaptureBridge.open(accept, capture, maxPixels, callback)"
)
private external fun jsOpenMediaPicker(
  accept: String,
  capture: String,
  maxPixels: Int,
  callback: (String, String, String, Double, Double, String) -> Unit,
)

@JsFun(
  "(facing, maxPixels, callback) => " +
    "window.AppMediaCaptureBridge.openLive(facing, maxPixels, callback)"
)
private external fun jsOpenLiveCapture(
  facing: String,
  maxPixels: Int,
  callback: (String, String, String, Double, Double, String) -> Unit,
)

actual val isPlatformMediaPickerAvailable: Boolean
  get() = jsHasMediaCaptureBridge()

internal actual val isPlatformLiveCaptureAvailable: Boolean
  get() = jsIsLiveCaptureSupported()

internal actual val platformPrefersFileInputCapture: Boolean
  get() = jsPrefersFileInputCapture()

actual fun openPlatformMediaPicker(
  accept: String,
  capture: String,
  maxPixels: Int,
  onResult: (PlatformPickResult) -> Unit,
) {
  if (!jsHasMediaCaptureBridge()) {
    onResult(PlatformPickResult.Failed("Media capture bridge (media-capture-bridge.js) not loaded"))
    return
  }
  jsOpenMediaPicker(accept, capture, maxPixels) {
    fileName,
    mimeType,
    base64,
    widthPx,
    heightPx,
    error ->
    onResult(browserPickResult(fileName, mimeType, base64, widthPx, heightPx, error))
  }
}

internal actual fun openPlatformLiveCapture(
  facing: String,
  maxPixels: Int,
  onResult: (PlatformPickResult) -> Unit,
) {
  if (!jsHasMediaCaptureBridge()) {
    onResult(PlatformPickResult.Failed("Media capture bridge (media-capture-bridge.js) not loaded"))
    return
  }
  jsOpenLiveCapture(facing, maxPixels) { fileName, mimeType, base64, widthPx, heightPx, error ->
    onResult(browserPickResult(fileName, mimeType, base64, widthPx, heightPx, error))
  }
}

/** A page without the bridge script (a workbench) answers media questions with mock media. */
internal actual fun defaultMediaCaptureFallback(): MediaCaptureHandler? =
  SimulatedMediaCaptureHandler()
