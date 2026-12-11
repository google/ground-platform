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

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Pixel-level verification of [OrientedBitmapPainter] across all 8 EXIF orientations.
 *
 * Uses a 4×2 asymmetric source bitmap with 4 distinct corner colors:
 * - TL (0,0) = Red
 * - TR (3,0) = Green
 * - BL (0,1) = Blue
 * - BR (3,1) = Yellow
 */
class OrientedBitmapPainterTest {

  private val red = Color.Red
  private val green = Color.Green
  private val blue = Color.Blue
  private val yellow = Color.Yellow

  private fun asymmetricSourceBitmap(): ImageBitmap {
    val bmp = ImageBitmap(4, 2)
    val scope = CanvasDrawScope()
    scope.draw(
      density = Density(1f),
      layoutDirection = LayoutDirection.Ltr,
      canvas = Canvas(bmp),
      size = Size(4f, 2f),
    ) {
      drawRect(red, topLeft = androidx.compose.ui.geometry.Offset(0f, 0f), size = Size(2f, 1f))
      drawRect(green, topLeft = androidx.compose.ui.geometry.Offset(2f, 0f), size = Size(2f, 1f))
      drawRect(blue, topLeft = androidx.compose.ui.geometry.Offset(0f, 1f), size = Size(2f, 1f))
      drawRect(yellow, topLeft = androidx.compose.ui.geometry.Offset(2f, 1f), size = Size(2f, 1f))
    }
    return bmp
  }

  private fun renderCorners(orientation: ExifOrientation): Quad {
    val src = asymmetricSourceBitmap()
    val painter = OrientedBitmapPainter(src, orientation)
    val outW = painter.intrinsicSize.width.toInt()
    val outH = painter.intrinsicSize.height.toInt()
    val dst = ImageBitmap(outW, outH)
    CanvasDrawScope().draw(
      density = Density(1f),
      layoutDirection = LayoutDirection.Ltr,
      canvas = Canvas(dst),
      size = Size(outW.toFloat(), outH.toFloat()),
    ) {
      with(painter) { draw(size) }
    }
    val pixels = dst.toPixelMap()
    return Quad(
      tl = pixels[0, 0],
      tr = pixels[outW - 1, 0],
      bl = pixels[0, outH - 1],
      br = pixels[outW - 1, outH - 1],
      width = outW,
      height = outH,
    )
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun allEightOrientations_mapCornersAndDimensionsCorrectly() = runComposeUiTest {
    assertEquals(Quad(red, green, blue, yellow, 4, 2), renderCorners(ExifOrientation.NORMAL))
    assertEquals(
      Quad(green, red, yellow, blue, 4, 2),
      renderCorners(ExifOrientation.FLIP_HORIZONTAL),
    )
    assertEquals(Quad(yellow, blue, green, red, 4, 2), renderCorners(ExifOrientation.ROTATE_180))
    assertEquals(
      Quad(blue, yellow, red, green, 4, 2),
      renderCorners(ExifOrientation.FLIP_VERTICAL),
    )
    assertEquals(Quad(red, blue, green, yellow, 2, 4), renderCorners(ExifOrientation.TRANSPOSE))
    assertEquals(Quad(blue, red, yellow, green, 2, 4), renderCorners(ExifOrientation.ROTATE_90))
    assertEquals(Quad(yellow, green, blue, red, 2, 4), renderCorners(ExifOrientation.TRANSVERSE))
    assertEquals(Quad(green, yellow, red, blue, 2, 4), renderCorners(ExifOrientation.ROTATE_270))
  }

  private data class Quad(
    val tl: Color,
    val tr: Color,
    val bl: Color,
    val br: Color,
    val width: Int,
    val height: Int,
  )
}
