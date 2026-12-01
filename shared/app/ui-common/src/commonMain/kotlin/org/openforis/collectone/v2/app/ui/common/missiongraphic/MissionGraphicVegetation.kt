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
package org.openforis.collectone.v2.app.ui.common.missiongraphic

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * Draws a naturalistic savanna acacia tree with an organic tapered trunk, spreading limbs, and
 * sunlit layered foliage pads.
 */
internal fun DrawScope.drawNaturalAcaciaTree(base: Offset, scale: Float) {
  val barkColor = Color(0xFF4A3222)
  // Tapered curved trunk & forked branches
  val trunk =
    Path().apply {
      moveTo(base.x - 3.5f * scale, base.y)
      cubicTo(
        base.x - 2.0f * scale,
        base.y - 8f * scale,
        base.x - 1.5f * scale,
        base.y - 14f * scale,
        base.x - 2.2f * scale,
        base.y - 20f * scale,
      )
      lineTo(base.x - 13f * scale, base.y - 28f * scale)
      lineTo(base.x - 10.5f * scale, base.y - 29f * scale)
      lineTo(base.x - 1.0f * scale, base.y - 22f * scale)
      lineTo(base.x + 1.5f * scale, base.y - 31f * scale)
      lineTo(base.x + 3.5f * scale, base.y - 31f * scale)
      lineTo(base.x + 1.5f * scale, base.y - 21f * scale)
      lineTo(base.x + 12f * scale, base.y - 27f * scale)
      lineTo(base.x + 14f * scale, base.y - 26f * scale)
      lineTo(base.x + 2.0f * scale, base.y - 18f * scale)
      cubicTo(
        base.x + 1.8f * scale,
        base.y - 12f * scale,
        base.x + 2.2f * scale,
        base.y - 6f * scale,
        base.x + 4.0f * scale,
        base.y,
      )
      close()
    }
  drawPath(path = trunk, color = barkColor)

  // Shadowed lower canopy pads
  drawCanopyPad(
    center = Offset(base.x - 11f * scale, base.y - 29f * scale),
    width = 24f * scale,
    height = 7.5f * scale,
    color = Color(0xFF1D462B),
  )
  drawCanopyPad(
    center = Offset(base.x + 11f * scale, base.y - 27f * scale),
    width = 24f * scale,
    height = 7.5f * scale,
    color = Color(0xFF1D462B),
  )
  drawCanopyPad(
    center = Offset(base.x + 1f * scale, base.y - 33f * scale),
    width = 32f * scale,
    height = 8.5f * scale,
    color = Color(0xFF265936),
  )

  // Sunlit upper canopy highlights
  drawCanopyPad(
    center = Offset(base.x - 10f * scale, base.y - 30.8f * scale),
    width = 20f * scale,
    height = 5.0f * scale,
    color = Color(0xFF437D4C),
  )
  drawCanopyPad(
    center = Offset(base.x + 12f * scale, base.y - 28.8f * scale),
    width = 20f * scale,
    height = 5.0f * scale,
    color = Color(0xFF4E8953),
  )
  drawCanopyPad(
    center = Offset(base.x + 2f * scale, base.y - 35.2f * scale),
    width = 26f * scale,
    height = 5.5f * scale,
    color = Color(0xFF68A262),
  )
}

private fun DrawScope.drawCanopyPad(center: Offset, width: Float, height: Float, color: Color) {
  drawRoundRect(
    color = color,
    topLeft = Offset(center.x - width / 2f, center.y - height / 2f),
    size = Size(width, height),
    cornerRadius = CornerRadius(height / 2f, height / 2f),
  )
}

/** Draws a lush broadleaf tree with a trunk and multi-tone sunlit foliage crown. */
internal fun DrawScope.drawBroadleafTree(
  base: Offset,
  scale: Float,
  shadowColor: Color,
  midColor: Color,
  highlightColor: Color,
) {
  // Trunk
  drawRoundRect(
    color = Color(0xFF4A3323),
    topLeft = Offset(base.x - 1.8f * scale, base.y - 12f * scale),
    size = Size(3.6f * scale, 12.5f * scale),
    cornerRadius = CornerRadius(1.2f * scale, 1.2f * scale),
  )
  // Shadow foliage base
  drawCircle(
    color = shadowColor,
    radius = 8.5f * scale,
    center = Offset(base.x - 5.5f * scale, base.y - 14f * scale),
  )
  drawCircle(
    color = shadowColor,
    radius = 8.0f * scale,
    center = Offset(base.x + 5.5f * scale, base.y - 13.5f * scale),
  )
  // Mid-tone crown
  drawCircle(
    color = midColor,
    radius = 10f * scale,
    center = Offset(base.x, base.y - 18.5f * scale),
  )
  drawCircle(
    color = midColor,
    radius = 7.2f * scale,
    center = Offset(base.x - 4.5f * scale, base.y - 16f * scale),
  )
  // Sunlit crown highlight
  drawCircle(
    color = highlightColor,
    radius = 6.8f * scale,
    center = Offset(base.x + 2.2f * scale, base.y - 20.5f * scale),
  )
}

/** Draws an organic foreground grass/botanical tuft. */
internal fun DrawScope.drawGrassTuft(base: Offset, scale: Float, color: Color) {
  val tuft =
    Path().apply {
      moveTo(base.x, base.y)
      quadraticTo(
        base.x - 4f * scale,
        base.y - 7f * scale,
        base.x - 9f * scale,
        base.y - 9f * scale,
      )
      quadraticTo(base.x - 2f * scale, base.y - 5f * scale, base.x, base.y)
      moveTo(base.x, base.y)
      quadraticTo(
        base.x - 1f * scale,
        base.y - 8f * scale,
        base.x - 2f * scale,
        base.y - 12f * scale,
      )
      quadraticTo(base.x + 1f * scale, base.y - 6f * scale, base.x, base.y)
      moveTo(base.x, base.y)
      quadraticTo(
        base.x + 4f * scale,
        base.y - 7f * scale,
        base.x + 8f * scale,
        base.y - 10f * scale,
      )
      quadraticTo(base.x + 2f * scale, base.y - 4f * scale, base.x, base.y)
    }
  drawPath(
    path = tuft,
    color = color,
    style = Stroke(width = 1.8f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}
