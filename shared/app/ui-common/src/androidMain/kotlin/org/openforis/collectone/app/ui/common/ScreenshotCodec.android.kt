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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import org.openforis.collectone.app.domain.model.CapturedScreenshot

actual fun decodeScreenshotBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
  BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}
  .getOrNull()

actual fun encodeScreenshotBitmap(bitmap: ImageBitmap): CapturedScreenshot? = runCatching {
  val raw = bitmap.asAndroidBitmap()
  val scaled = scaleDownScreenshot(raw)
  try {
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, SCREENSHOT_JPEG_QUALITY, out)
    CapturedScreenshot(
      bytes = out.toByteArray(),
      mimeType = "image/jpeg",
      widthPx = scaled.width,
      heightPx = scaled.height,
    )
  } finally {
    if (scaled !== raw) scaled.recycle()
  }
}
  .getOrNull()

private fun scaleDownScreenshot(bitmap: Bitmap): Bitmap {
  val maxDim = max(bitmap.width, bitmap.height)
  if (maxDim <= MAX_SCREENSHOT_DIMENSION_PX) return bitmap
  val scale = MAX_SCREENSHOT_DIMENSION_PX.toFloat() / maxDim.toFloat()
  val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
  val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
  return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
}
