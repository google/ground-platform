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
package org.openforis.collectone.mobile.ui.drawer

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

internal fun DrawScope.drawHeaderCloud(center: Offset, scale: Float, color: Color) {
  val w = 44f * scale
  val h = 11f * scale
  drawRoundRect(
    color = color,
    topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
    size = Size(w, h),
    cornerRadius = CornerRadius(h / 2f, h / 2f),
  )
  drawCircle(
    color = color,
    radius = 8.2f * scale,
    center = Offset(center.x - 8.5f * scale, center.y - 2.8f * scale),
  )
  drawCircle(
    color = color,
    radius = 10.5f * scale,
    center = Offset(center.x + 2.8f * scale, center.y - 4.6f * scale),
  )
  drawCircle(
    color = color,
    radius = 7.0f * scale,
    center = Offset(center.x + 13f * scale, center.y - 1.8f * scale),
  )
}

internal fun DrawScope.drawHeaderBird(center: Offset, scale: Float, color: Color) {
  val bird =
    Path().apply {
      moveTo(center.x - 5.2f * scale, center.y + 1.1f * scale)
      cubicTo(
        center.x - 2.8f * scale,
        center.y - 2.1f * scale,
        center.x - 0.9f * scale,
        center.y - 1.4f * scale,
        center.x,
        center.y + 0.5f * scale,
      )
      cubicTo(
        center.x + 0.9f * scale,
        center.y - 1.4f * scale,
        center.x + 2.8f * scale,
        center.y - 2.1f * scale,
        center.x + 5.2f * scale,
        center.y + 1.1f * scale,
      )
    }
  drawPath(
    path = bird,
    color = color,
    style = Stroke(width = 1.25f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}

internal fun DrawScope.drawHeaderAcaciaTree(base: Offset, scale: Float, colors: AcaciaTreeColors) {
  val trunk =
    Path().apply {
      moveTo(base.x - 3.2f * scale, base.y)
      cubicTo(
        base.x - 1.8f * scale,
        base.y - 7.5f * scale,
        base.x - 1.4f * scale,
        base.y - 13f * scale,
        base.x - 2.0f * scale,
        base.y - 19f * scale,
      )
      lineTo(base.x - 12f * scale, base.y - 26.5f * scale)
      lineTo(base.x - 9.8f * scale, base.y - 27.5f * scale)
      lineTo(base.x - 0.9f * scale, base.y - 20.8f * scale)
      lineTo(base.x + 1.4f * scale, base.y - 29.5f * scale)
      lineTo(base.x + 3.2f * scale, base.y - 29.5f * scale)
      lineTo(base.x + 1.4f * scale, base.y - 20f * scale)
      lineTo(base.x + 11.2f * scale, base.y - 25.5f * scale)
      lineTo(base.x + 13f * scale, base.y - 24.5f * scale)
      lineTo(base.x + 1.8f * scale, base.y - 17f * scale)
      cubicTo(
        base.x + 1.6f * scale,
        base.y - 11f * scale,
        base.x + 2.0f * scale,
        base.y - 5.5f * scale,
        base.x + 3.6f * scale,
        base.y,
      )
      close()
    }
  drawPath(path = trunk, color = colors.bark)

  drawHeaderCanopyPad(
    center = Offset(base.x - 10.5f * scale, base.y - 27.5f * scale),
    width = 22f * scale,
    height = 7.0f * scale,
    color = colors.shadowCanopy,
  )
  drawHeaderCanopyPad(
    center = Offset(base.x + 10.5f * scale, base.y - 25.5f * scale),
    width = 22f * scale,
    height = 7.0f * scale,
    color = colors.shadowCanopy,
  )
  drawHeaderCanopyPad(
    center = Offset(base.x + 1f * scale, base.y - 31.2f * scale),
    width = 30f * scale,
    height = 8.0f * scale,
    color = colors.midCanopy,
  )
  drawHeaderCanopyPad(
    center = Offset(base.x - 9.5f * scale, base.y - 29.2f * scale),
    width = 18.5f * scale,
    height = 4.6f * scale,
    color = colors.lightCanopyLeft,
  )
  drawHeaderCanopyPad(
    center = Offset(base.x + 11.2f * scale, base.y - 27.2f * scale),
    width = 18.5f * scale,
    height = 4.6f * scale,
    color = colors.lightCanopyRight,
  )
  drawHeaderCanopyPad(
    center = Offset(base.x + 1.8f * scale, base.y - 33.2f * scale),
    width = 24f * scale,
    height = 5.2f * scale,
    color = colors.topCanopyHighlight,
  )
}

private fun DrawScope.drawHeaderCanopyPad(
  center: Offset,
  width: Float,
  height: Float,
  color: Color,
) {
  drawRoundRect(
    color = color,
    topLeft = Offset(center.x - width / 2f, center.y - height / 2f),
    size = Size(width, height),
    cornerRadius = CornerRadius(height / 2f, height / 2f),
  )
}

internal fun DrawScope.drawHeaderBroadleafTree(
  base: Offset,
  scale: Float,
  colors: BroadleafTreeColors,
) {
  drawRoundRect(
    color = colors.trunk,
    topLeft = Offset(base.x - 1.6f * scale, base.y - 11f * scale),
    size = Size(3.2f * scale, 11.5f * scale),
    cornerRadius = CornerRadius(1.1f * scale, 1.1f * scale),
  )
  drawCircle(
    color = colors.shadow,
    radius = 8.0f * scale,
    center = Offset(base.x - 5.0f * scale, base.y - 13f * scale),
  )
  drawCircle(
    color = colors.shadow,
    radius = 7.5f * scale,
    center = Offset(base.x + 5.0f * scale, base.y - 12.5f * scale),
  )
  drawCircle(
    color = colors.mid,
    radius = 9.4f * scale,
    center = Offset(base.x, base.y - 17.2f * scale),
  )
  drawCircle(
    color = colors.mid,
    radius = 6.8f * scale,
    center = Offset(base.x - 4.2f * scale, base.y - 14.8f * scale),
  )
  drawCircle(
    color = colors.highlight,
    radius = 6.2f * scale,
    center = Offset(base.x + 2.0f * scale, base.y - 19.0f * scale),
  )
}

internal fun DrawScope.drawHeaderGrassTuft(base: Offset, scale: Float, color: Color) {
  val tuft =
    Path().apply {
      moveTo(base.x, base.y)
      quadraticTo(
        base.x - 3.6f * scale,
        base.y - 6.2f * scale,
        base.x - 8.2f * scale,
        base.y - 8.2f * scale,
      )
      quadraticTo(base.x - 1.8f * scale, base.y - 4.5f * scale, base.x, base.y)
      moveTo(base.x, base.y)
      quadraticTo(
        base.x - 0.9f * scale,
        base.y - 7.2f * scale,
        base.x - 1.8f * scale,
        base.y - 10.8f * scale,
      )
      quadraticTo(base.x + 0.9f * scale, base.y - 5.4f * scale, base.x, base.y)
      moveTo(base.x, base.y)
      quadraticTo(
        base.x + 3.6f * scale,
        base.y - 6.2f * scale,
        base.x + 7.2f * scale,
        base.y - 9.0f * scale,
      )
      quadraticTo(base.x + 1.8f * scale, base.y - 3.6f * scale, base.x, base.y)
    }
  drawPath(
    path = tuft,
    color = color,
    style = Stroke(width = 1.6f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}
