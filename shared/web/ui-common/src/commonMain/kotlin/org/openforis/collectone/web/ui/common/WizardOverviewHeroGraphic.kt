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
package org.openforis.collectone.web.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp

/**
 * Panoramic hero illustration for Step 1 (`Overview`) of the Survey Creation Wizard and empty
 * survey states.
 *
 * Depicts the end-to-end Collect One workflow: a sunlit savanna and agroforestry valley with a
 * dashed survey area boundary, a statistical sample plot grid, field verification pins, and a
 * structured survey form card.
 *
 * Retained as a responsive Compose [Canvas] rather than a fixed-viewport vector drawable because
 * the background landscape stretches across container widths (460dp cards to full-width wizard
 * steps) while keeping the right-pinned form card, plot grid, trees, and pin proportionally scaled.
 */
@Composable
fun WizardOverviewHeroGraphic(modifier: Modifier = Modifier) {
  val shape = MaterialTheme.shapes.medium
  val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
  Canvas(
    modifier = modifier.fillMaxWidth().height(132.dp).clip(shape).border(1.dp, borderColor, shape)
  ) {
    val w = size.width
    val h = size.height
    val s = (h / 132f).coerceIn(0.75f, 1.5f)

    val clipRect =
      Path().apply {
        addRoundRect(
          RoundRect(
            rect = Rect(0f, 0f, w, h),
            cornerRadius = CornerRadius(12f * s, 12f * s),
          )
        )
      }

    clipPath(clipRect) {
      drawOverviewLandscape(w, h, s)
      drawOverviewSurveyOverlays(w, h, s)
      drawOverviewFormCard(w, h, s)
    }
  }
}

private fun DrawScope.drawOverviewLandscape(w: Float, h: Float, s: Float) {
  // 1. Warm morning sky gradient
  drawRect(
    brush =
      Brush.verticalGradient(
        colors = listOf(Color(0xFFD8EFE6), Color(0xFFF3F8EC), Color(0xFFFDF7E2)),
        startY = 0f,
        endY = h * 0.62f,
      )
  )

  // Soft sun glow on the upper-left horizon
  drawCircle(
    brush =
      Brush.radialGradient(
        colors = listOf(Color(0xFFFFE082).copy(alpha = 0.65f), Color.Transparent),
        center = Offset(w * 0.16f, h * 0.24f),
        radius = 68f * s,
      ),
    radius = 68f * s,
    center = Offset(w * 0.16f, h * 0.24f),
  )

  // Distant mountains
  val farMountains =
    Path().apply {
      moveTo(0f, h * 0.52f)
      cubicTo(w * 0.15f, h * 0.34f, w * 0.30f, h * 0.38f, w * 0.46f, h * 0.46f)
      cubicTo(w * 0.64f, h * 0.30f, w * 0.82f, h * 0.34f, w, h * 0.44f)
      lineTo(w, h)
      lineTo(0f, h)
      close()
    }
  drawPath(farMountains, color = Color(0xFF8AAFA0))

  // Mid-ground sunlit hills
  val leftHill =
    Path().apply {
      moveTo(0f, h * 0.56f)
      cubicTo(w * 0.25f, h * 0.46f, w * 0.48f, h * 0.58f, w * 0.72f, h * 0.74f)
      lineTo(w * 0.72f, h)
      lineTo(0f, h)
      close()
    }
  drawPath(
    path = leftHill,
    brush =
      Brush.verticalGradient(
        colors = listOf(Color(0xFF6B9E62), Color(0xFF3E6F46)),
        startY = h * 0.46f,
        endY = h,
      ),
  )

  val rightHill =
    Path().apply {
      moveTo(w * 0.32f, h * 0.78f)
      cubicTo(w * 0.54f, h * 0.54f, w * 0.78f, h * 0.48f, w, h * 0.58f)
      lineTo(w, h)
      lineTo(w * 0.32f, h)
      close()
    }
  drawPath(
    path = rightHill,
    brush =
      Brush.verticalGradient(
        colors = listOf(Color(0xFF568B56), Color(0xFF285538)),
        startY = h * 0.48f,
        endY = h,
      ),
  )

  // Meandering river
  val river =
    Path().apply {
      moveTo(w * 0.46f, h * 0.46f)
      cubicTo(w * 0.42f, h * 0.60f, w * 0.52f, h * 0.74f, w * 0.40f, h * 1.02f)
    }
  drawPath(
    river,
    color = Color(0xFFD7C293),
    style = Stroke(width = 11f * s, cap = StrokeCap.Round),
  )
  drawPath(
    river,
    color = Color(0xFF3B8598),
    style = Stroke(width = 7f * s, cap = StrokeCap.Round),
  )
}

private fun DrawScope.drawOverviewSurveyOverlays(w: Float, h: Float, s: Float) {
  // Dashed survey area (AOI) polygon on the left hill
  val aoiPts =
    listOf(
      Offset(w * 0.14f, h * 0.62f),
      Offset(w * 0.27f, h * 0.54f),
      Offset(w * 0.35f, h * 0.66f),
      Offset(w * 0.23f, h * 0.78f),
      Offset(w * 0.12f, h * 0.73f),
    )
  val aoiPath =
    Path().apply {
      aoiPts.forEachIndexed { i, pt -> if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
      close()
    }
  drawPath(aoiPath, color = Color(0xFFA7F3D0).copy(alpha = 0.24f))
  drawPath(
    path = aoiPath,
    color = Color(0xFFECFDF5),
    style =
      Stroke(
        width = 1.8f * s,
        join = StrokeJoin.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * s, 3.5f * s), 0f),
      ),
  )
  aoiPts.forEach { pt -> drawCircle(color = Color(0xFFECFDF5), radius = 2.5f * s, center = pt) }

  // Sample plot square on the right slope
  val plotTopLeft = Offset(w * 0.55f, h * 0.58f)
  val plotSize = 26f * s
  drawRoundRect(
    color = Color(0xFFF9A825).copy(alpha = 0.22f),
    topLeft = plotTopLeft,
    size = Size(plotSize, plotSize),
    cornerRadius = CornerRadius(3f * s, 3f * s),
  )
  drawRoundRect(
    color = Color(0xFFFFE082),
    topLeft = plotTopLeft,
    size = Size(plotSize, plotSize),
    cornerRadius = CornerRadius(3f * s, 3f * s),
    style = Stroke(width = 1.7f * s),
  )
  for (r in 0..2) {
    for (c in 0..2) {
      val dotCenter =
        Offset(
          plotTopLeft.x + (c + 0.5f) * (plotSize / 3f),
          plotTopLeft.y + (r + 0.5f) * (plotSize / 3f),
        )
      drawCircle(
        color = if ((r + c) % 2 == 0) Color(0xFF66BB6A) else Color(0xFFFFCA28),
        radius = 2.0f * s,
        center = dotCenter,
      )
    }
  }

  // Savanna acacia & broadleaf trees
  drawMiniAcacia(base = Offset(w * 0.07f, h * 0.84f), scale = s * 0.95f)
  drawMiniBroadleaf(base = Offset(w * 0.68f, h * 0.64f), scale = s * 0.85f)

  // App squircle pin inside the AOI
  drawMiniCheckedAppPin(
    tip = Offset(w * 0.24f, h * 0.67f),
    fillColor = Color(0xFF2E7D32),
    scale = s * 0.9f,
  )
}

private fun DrawScope.drawOverviewFormCard(w: Float, h: Float, s: Float) {
  // Floating Form / Schema card on the right
  val cardW = 112f * s
  val cardH = 74f * s
  val cardLeft = w - cardW - 22f * s
  val cardTop = (h - cardH) / 2f
  drawRoundRect(
    color = Color.Black.copy(alpha = 0.14f),
    topLeft = Offset(cardLeft + 2f * s, cardTop + 3f * s),
    size = Size(cardW, cardH),
    cornerRadius = CornerRadius(8f * s, 8f * s),
  )
  drawRoundRect(
    color = Color(0xFFFFFDF9),
    topLeft = Offset(cardLeft, cardTop),
    size = Size(cardW, cardH),
    cornerRadius = CornerRadius(8f * s, 8f * s),
  )
  // Card header bar
  drawRoundRect(
    color = Color(0xFF2E7D32),
    topLeft = Offset(cardLeft + 8f * s, cardTop + 8f * s),
    size = Size(cardW - 16f * s, 10f * s),
    cornerRadius = CornerRadius(3f * s, 3f * s),
  )
  // Simulated form rows with check badges
  for (row in 0..2) {
    val rowY = cardTop + 26f * s + row * 15f * s
    drawCircle(
      color = if (row < 2) Color(0xFF2E7D32) else Color(0xFFF9A825),
      radius = 4f * s,
      center = Offset(cardLeft + 14f * s, rowY),
    )
    drawRoundRect(
      color = Color(0xFFCBD5E1),
      topLeft = Offset(cardLeft + 24f * s, rowY - 3f * s),
      size = Size(cardW - 36f * s - (row * 10f * s), 6f * s),
      cornerRadius = CornerRadius(3f * s, 3f * s),
    )
  }
}

private fun DrawScope.drawMiniAcacia(base: Offset, scale: Float) {
  drawRoundRect(
    color = Color(0xFF4A3222),
    topLeft = Offset(base.x - 1.5f * scale, base.y - 16f * scale),
    size = Size(3f * scale, 16f * scale),
    cornerRadius = CornerRadius(1f * scale, 1f * scale),
  )
  drawRoundRect(
    color = Color(0xFF1D462B),
    topLeft = Offset(base.x - 14f * scale, base.y - 20f * scale),
    size = Size(28f * scale, 6f * scale),
    cornerRadius = CornerRadius(3f * scale, 3f * scale),
  )
  drawRoundRect(
    color = Color(0xFF4E8953),
    topLeft = Offset(base.x - 11f * scale, base.y - 22.5f * scale),
    size = Size(22f * scale, 4.5f * scale),
    cornerRadius = CornerRadius(2.5f * scale, 2.5f * scale),
  )
}

private fun DrawScope.drawMiniBroadleaf(base: Offset, scale: Float) {
  drawRoundRect(
    color = Color(0xFF4A3323),
    topLeft = Offset(base.x - 1.5f * scale, base.y - 10f * scale),
    size = Size(3f * scale, 10f * scale),
    cornerRadius = CornerRadius(1f * scale, 1f * scale),
  )
  drawCircle(
    color = Color(0xFF234B30),
    radius = 7.5f * scale,
    center = Offset(base.x - 3f * scale, base.y - 12f * scale),
  )
  drawCircle(
    color = Color(0xFF386D44),
    radius = 8.5f * scale,
    center = Offset(base.x + 1f * scale, base.y - 15f * scale),
  )
  drawCircle(
    color = Color(0xFF6B9F62),
    radius = 5.5f * scale,
    center = Offset(base.x + 2f * scale, base.y - 16.5f * scale),
  )
}

private fun DrawScope.drawMiniCheckedAppPin(tip: Offset, fillColor: Color, scale: Float) {
  val bodyW = 18f * scale
  val bodyH = 18f * scale
  val corner = 6f * scale
  val pointerH = 4.5f * scale
  val topLeft = Offset(tip.x - bodyW / 2f, tip.y - bodyH - pointerH)
  val center = Offset(tip.x, topLeft.y + bodyH / 2f)

  drawOval(
    color = Color.Black.copy(alpha = 0.22f),
    topLeft = Offset(tip.x - 5f * scale, tip.y - 1.8f * scale),
    size = Size(10f * scale, 3.5f * scale),
  )
  val pointer =
    Path().apply {
      moveTo(tip.x - 4f * scale, topLeft.y + bodyH - 1f)
      lineTo(tip.x, tip.y)
      lineTo(tip.x + 4f * scale, topLeft.y + bodyH - 1f)
      close()
    }
  drawPath(pointer, color = Color.White)
  drawRoundRect(
    color = Color.White,
    topLeft = topLeft,
    size = Size(bodyW, bodyH),
    cornerRadius = CornerRadius(corner, corner),
  )
  val inset = 1.6f * scale
  drawRoundRect(
    color = fillColor,
    topLeft = Offset(topLeft.x + inset, topLeft.y + inset),
    size = Size(bodyW - inset * 2f, bodyH - inset * 2f),
    cornerRadius = CornerRadius(corner - inset * 0.5f, corner - inset * 0.5f),
  )
  val check =
    Path().apply {
      moveTo(center.x - 3.6f * scale, center.y + 0.2f * scale)
      lineTo(center.x - 1.0f * scale, center.y + 2.8f * scale)
      lineTo(center.x + 3.8f * scale, center.y - 2.4f * scale)
    }
  drawPath(
    path = check,
    color = Color.White,
    style = Stroke(width = 1.8f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}
