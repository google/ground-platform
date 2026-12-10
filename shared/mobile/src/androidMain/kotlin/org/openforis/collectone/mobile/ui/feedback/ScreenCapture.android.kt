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

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.openforis.collectone.app.domain.model.CapturedScreenshot
import org.openforis.collectone.app.domain.repository.ScreenCaptureClient

@Composable
actual fun rememberScreenCaptureClient(): ScreenCaptureClient {
  val override = LocalScreenCaptureClient.current
  if (override != null) return override
  val view = LocalView.current
  return remember(view) { ScreenCaptureClient { captureAndroidView(view) } }
}

actual fun decodeScreenshotBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
  BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}
  .getOrNull()

actual fun encodeScreenshotBitmap(bitmap: ImageBitmap): CapturedScreenshot? = runCatching {
  val raw = bitmap.asAndroidBitmap()
  val scaled = scaleDown(raw)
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

private suspend fun captureAndroidView(view: View): CapturedScreenshot? {
  val width = view.width
  val height = view.height
  if (width <= 0 || height <= 0) return null

  val rawBitmap =
    withContext(Dispatchers.Main) {
      val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      val window = view.context.findActivity()?.window
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && window != null) {
        val copied =
          suspendCancellableCoroutine<Boolean> { cont ->
            PixelCopy.request(
              window,
              bitmap,
              { result -> cont.resume(result == PixelCopy.SUCCESS) },
              Handler(Looper.getMainLooper()),
            )
          }
        if (copied) bitmap else drawFallback(view, bitmap)
      } else {
        drawFallback(view, bitmap)
      }
    }

  return withContext(Dispatchers.Default) {
    try {
      val scaled = scaleDown(rawBitmap)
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
        if (scaled !== rawBitmap) scaled.recycle()
      }
    } finally {
      rawBitmap.recycle()
    }
  }
}

private fun drawFallback(view: View, bitmap: Bitmap): Bitmap {
  view.draw(Canvas(bitmap))
  return bitmap
}

private fun scaleDown(bitmap: Bitmap): Bitmap {
  val maxDim = max(bitmap.width, bitmap.height)
  if (maxDim <= MAX_SCREENSHOT_DIMENSION_PX) return bitmap
  val scale = MAX_SCREENSHOT_DIMENSION_PX.toFloat() / maxDim.toFloat()
  val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
  val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
  return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
