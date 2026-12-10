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
package org.openforis.collectone.mobile.ui.feedback

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.openforis.collectone.app.domain.model.CapturedScreenshot
import org.openforis.collectone.app.domain.repository.ScreenCaptureClient

@Composable
actual fun rememberScreenCaptureClient(): ScreenCaptureClient =
  LocalScreenCaptureClient.current ?: ScreenCaptureClient { null }

actual fun decodeScreenshotBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
  Image.makeFromEncoded(bytes).toComposeImageBitmap()
}
  .getOrNull()

actual fun encodeScreenshotBitmap(bitmap: ImageBitmap): CapturedScreenshot? = runCatching {
  val image = Image.makeFromBitmap(bitmap.asSkiaBitmap())
  val data =
    image.encodeToData(EncodedImageFormat.JPEG, SCREENSHOT_JPEG_QUALITY)
      ?: image.encodeToData(EncodedImageFormat.PNG)
      ?: return@runCatching null
  val bytes = data.bytes
  if (bytes.isEmpty()) return@runCatching null
  val mimeType =
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) {
      "image/jpeg"
    } else {
      "image/png"
    }
  CapturedScreenshot(
    bytes = bytes,
    mimeType = mimeType,
    widthPx = bitmap.width,
    heightPx = bitmap.height,
  )
}
  .getOrNull()
