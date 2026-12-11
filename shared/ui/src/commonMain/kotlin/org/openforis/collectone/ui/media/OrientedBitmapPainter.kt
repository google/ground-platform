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
package org.openforis.collectone.ui.media

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Decodes [bytes] into an [OrientedBitmapPainter] that honors any EXIF orientation tag without
 * copying or rotating the underlying bitmap pixels. Returns `null` if [bytes] cannot be decoded.
 */
@OptIn(ExperimentalResourceApi::class)
public fun decodeOrientedBitmapPainter(bytes: ByteArray): Painter? = runCatching {
  OrientedBitmapPainter(
    bitmap = bytes.decodeToImageBitmap(),
    orientation = readExifOrientation(bytes),
  )
}
  .getOrNull()

/**
 * [Painter] that draws [bitmap] upright according to [orientation], reporting the upright
 * [intrinsicSize] so `ContentScale.Crop` / `ContentScale.Fit` measure and clip accurately.
 */
public class OrientedBitmapPainter(
  public val bitmap: ImageBitmap,
  public val orientation: ExifOrientation = ExifOrientation.NORMAL,
) : Painter() {

  override val intrinsicSize: Size =
    if (orientation.swapsDimensions) {
      Size(bitmap.height.toFloat(), bitmap.width.toFloat())
    } else {
      Size(bitmap.width.toFloat(), bitmap.height.toFloat())
    }

  override fun DrawScope.onDraw() {
    if (orientation == ExifOrientation.NORMAL) {
      drawImage(
        image = bitmap,
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
      )
      return
    }
    val drawWidth = if (orientation.swapsDimensions) size.height else size.width
    val drawHeight = if (orientation.swapsDimensions) size.width else size.height
    withTransform({
      translate(left = size.width / 2f, top = size.height / 2f)
      applyExifOrientation(orientation)
    }) {
      drawImage(
        image = bitmap,
        dstOffset = IntOffset((-drawWidth / 2f).roundToInt(), (-drawHeight / 2f).roundToInt()),
        dstSize = IntSize(drawWidth.roundToInt(), drawHeight.roundToInt()),
      )
    }
  }
}

private fun DrawTransform.applyExifOrientation(orientation: ExifOrientation) {
  when (orientation) {
    ExifOrientation.NORMAL -> Unit
    ExifOrientation.FLIP_HORIZONTAL -> scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
    ExifOrientation.ROTATE_180 -> rotate(degrees = HALF_TURN_DEGREES, pivot = Offset.Zero)
    ExifOrientation.FLIP_VERTICAL -> scale(scaleX = 1f, scaleY = -1f, pivot = Offset.Zero)
    ExifOrientation.TRANSPOSE -> {
      // DrawTransform post-multiplies, so scale * rotate(90) maps (x, y) -> (y, x).
      scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
      rotate(degrees = QUARTER_TURN_DEGREES, pivot = Offset.Zero)
    }
    ExifOrientation.ROTATE_90 -> rotate(degrees = QUARTER_TURN_DEGREES, pivot = Offset.Zero)
    ExifOrientation.TRANSVERSE -> {
      // scale * rotate(270) maps (x, y) -> (-y, -x).
      scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
      rotate(degrees = THREE_QUARTER_TURN_DEGREES, pivot = Offset.Zero)
    }
    ExifOrientation.ROTATE_270 -> rotate(degrees = THREE_QUARTER_TURN_DEGREES, pivot = Offset.Zero)
  }
}

private const val QUARTER_TURN_DEGREES = 90f
private const val HALF_TURN_DEGREES = 180f
private const val THREE_QUARTER_TURN_DEGREES = 270f
