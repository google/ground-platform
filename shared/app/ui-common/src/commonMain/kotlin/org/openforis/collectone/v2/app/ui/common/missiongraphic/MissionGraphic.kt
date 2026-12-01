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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Naturalistic vector landscape illustration shared by the mobile and web sign-in screens.
 *
 * Depicts a sunlit watershed valley with misty highland ridges, terraced agroforestry slopes, a
 * meandering river, organic savanna acacia and broadleaf trees, a winding field footpath, and
 * understated survey parcel markers nestled into the terrain.
 */
@Composable
fun MissionGraphic(modifier: Modifier = Modifier) {
  Box(
    modifier =
      modifier
        .clip(MaterialTheme.shapes.medium)
        .border(
          width = 1.dp,
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
          shape = MaterialTheme.shapes.medium,
        )
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      val s = h / 156f

      // 1. Warm golden-hour morning sky gradient
      drawRect(
        brush =
          Brush.verticalGradient(
            0.0f to Color(0xFFEAF3E2),
            0.42f to Color(0xFFF9ECC7),
            0.78f to Color(0xFFF6D38E),
            1.0f to Color(0xFFE8B86B),
          )
      )

      // 2. Soft morning sun & atmospheric glow low over the valley pass
      val sunCenter = Offset(w * 0.60f, h * 0.30f)
      val sunRadius = h * 0.19f
      drawCircle(
        color = Color(0xFFFDF2B8).copy(alpha = 0.45f),
        radius = sunRadius * 2.1f,
        center = sunCenter,
      )
      drawCircle(
        color = Color(0xFFFCE38A).copy(alpha = 0.65f),
        radius = sunRadius * 1.4f,
        center = sunCenter,
      )
      drawCircle(color = Color(0xFFFFF7CC), radius = sunRadius, center = sunCenter)

      // Soft organic clouds drifting across the upper sky
      drawSoftCloud(
        center = Offset(w * 0.22f, h * 0.17f),
        scale = s * 0.95f,
        color = Color(0xFFFFFDF5).copy(alpha = 0.78f),
      )
      drawSoftCloud(
        center = Offset(w * 0.80f, h * 0.15f),
        scale = s * 0.80f,
        color = Color(0xFFFFFDF5).copy(alpha = 0.72f),
      )

      // Distant soaring birds in the valley sky
      drawBirdSilhouette(center = Offset(w * 0.43f, h * 0.18f), scale = s * 0.9f)
      drawBirdSilhouette(center = Offset(w * 0.47f, h * 0.15f), scale = s * 0.68f)

      // 3. Distant misty mountain ranges (atmospheric perspective)
      val farRange =
        Path().apply {
          moveTo(0f, h * 0.46f)
          cubicTo(w * 0.12f, h * 0.32f, w * 0.24f, h * 0.29f, w * 0.38f, h * 0.39f)
          cubicTo(w * 0.48f, h * 0.45f, w * 0.58f, h * 0.43f, w * 0.70f, h * 0.33f)
          cubicTo(w * 0.82f, h * 0.24f, w * 0.92f, h * 0.29f, w, h * 0.36f)
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
      drawPath(path = farRange, color = Color(0xFF8AAFA0))

      val midMountainRidge =
        Path().apply {
          moveTo(0f, h * 0.50f)
          cubicTo(w * 0.16f, h * 0.39f, w * 0.32f, h * 0.43f, w * 0.50f, h * 0.47f)
          cubicTo(w * 0.66f, h * 0.50f, w * 0.82f, h * 0.36f, w, h * 0.43f)
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
      drawPath(path = midMountainRidge, color = Color(0xFF679380))

      // 4. Sunlit mid-ground agroforestry & savanna hills
      val leftHill =
        Path().apply {
          moveTo(0f, h * 0.53f)
          cubicTo(w * 0.22f, h * 0.45f, w * 0.44f, h * 0.54f, w * 0.64f, h * 0.68f)
          lineTo(w * 0.64f, h)
          lineTo(0f, h)
          close()
        }
      drawPath(
        path = leftHill,
        brush =
          Brush.verticalGradient(
            colors = listOf(Color(0xFF6B9E62), Color(0xFF477A4E)),
            startY = h * 0.45f,
            endY = h * 0.85f,
          ),
      )

      // Natural cultivated terrace bands on the left hillside
      val terrace1 =
        Path().apply {
          moveTo(0f, h * 0.60f)
          cubicTo(w * 0.18f, h * 0.53f, w * 0.34f, h * 0.59f, w * 0.50f, h * 0.67f)
        }
      val terrace2 =
        Path().apply {
          moveTo(0f, h * 0.67f)
          cubicTo(w * 0.16f, h * 0.60f, w * 0.32f, h * 0.66f, w * 0.46f, h * 0.74f)
        }
      drawPath(
        path = terrace1,
        color = Color(0xFF88B874).copy(alpha = 0.55f),
        style = Stroke(width = 2.2f * s, cap = StrokeCap.Round),
      )
      drawPath(
        path = terrace2,
        color = Color(0xFF88B874).copy(alpha = 0.45f),
        style = Stroke(width = 2.0f * s, cap = StrokeCap.Round),
      )

      // Right forested hillside catching warm morning light
      val rightHill =
        Path().apply {
          moveTo(w * 0.34f, h * 0.72f)
          cubicTo(w * 0.54f, h * 0.54f, w * 0.76f, h * 0.46f, w, h * 0.54f)
          lineTo(w, h)
          lineTo(w * 0.34f, h)
          close()
        }
      drawPath(
        path = rightHill,
        brush =
          Brush.verticalGradient(
            colors = listOf(Color(0xFF5A8F59), Color(0xFF356442)),
            startY = h * 0.46f,
            endY = h * 0.90f,
          ),
      )

      // 5. Meandering valley river with natural sandy banks and sunlit water ripples
      val riverPath =
        Path().apply {
          moveTo(w * 0.51f, h * 0.47f)
          cubicTo(w * 0.45f, h * 0.57f, w * 0.57f, h * 0.69f, w * 0.45f, h * 0.83f)
          cubicTo(w * 0.39f, h * 0.90f, w * 0.31f, h * 0.96f, w * 0.24f, h * 1.02f)
        }
      // Sandy riverbank
      drawPath(
        path = riverPath,
        color = Color(0xFFD7C293),
        style = Stroke(width = 14f * s, cap = StrokeCap.Round),
      )
      // Deep river water
      drawPath(
        path = riverPath,
        color = Color(0xFF3B8598),
        style = Stroke(width = 9.5f * s, cap = StrokeCap.Round),
      )
      // Sunlit water reflection shimmer
      drawPath(
        path = riverPath,
        color = Color(0xFFA8DFEC).copy(alpha = 0.70f),
        style = Stroke(width = 3.0f * s, cap = StrokeCap.Round),
      )

      // 6. Subtle, harmonious field survey parcel & footpath on the hillsides
      val parcelPts =
        listOf(
          Offset(w * 0.14f, h * 0.61f),
          Offset(w * 0.31f, h * 0.55f),
          Offset(w * 0.38f, h * 0.65f),
          Offset(w * 0.24f, h * 0.73f),
          Offset(w * 0.11f, h * 0.69f),
        )
      val parcelPath =
        Path().apply {
          parcelPts.forEachIndexed { idx, pt ->
            if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
          }
          close()
        }
      drawPath(path = parcelPath, color = Color(0xFFA7F3D0).copy(alpha = 0.22f))
      drawPath(
        path = parcelPath,
        color = Color(0xFFECFDF5).copy(alpha = 0.85f),
        style =
          Stroke(
            width = 1.8f * s,
            join = StrokeJoin.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * s, 3.5f * s), 0f),
          ),
      )
      parcelPts.forEach { pt ->
        drawCircle(color = Color(0xFFECFDF5), radius = 2.6f * s, center = pt)
      }

      // Natural earthen footpath winding across the right slope
      val footpath =
        Path().apply {
          moveTo(w * 0.55f, h * 0.86f)
          cubicTo(w * 0.62f, h * 0.77f, w * 0.67f, h * 0.73f, w * 0.74f, h * 0.66f)
        }
      drawPath(
        path = footpath,
        color = Color(0xFFE6CE9A).copy(alpha = 0.75f),
        style =
          Stroke(
            width = 2.2f * s,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * s, 4f * s), 0f),
          ),
      )

      // 7. Foreground rolling meadow & shadowed botanical hills
      val foreLeft =
        Path().apply {
          moveTo(0f, h * 0.77f)
          cubicTo(w * 0.18f, h * 0.71f, w * 0.34f, h * 0.79f, w * 0.48f, h)
          lineTo(0f, h)
          close()
        }
      drawPath(path = foreLeft, color = Color(0xFF285538))

      val foreRight =
        Path().apply {
          moveTo(w * 0.42f, h)
          cubicTo(w * 0.60f, h * 0.77f, w * 0.82f, h * 0.72f, w, h * 0.79f)
          lineTo(w, h)
          close()
        }
      drawPath(path = foreRight, color = Color(0xFF1F462D))

      // 8. Naturalistic trees: Savanna Acacia on the left knoll + broadleaf groves
      drawNaturalAcaciaTree(
        base = Offset(w * 0.11f, h * 0.76f),
        scale = s * 1.12f,
      )
      drawBroadleafTree(
        base = Offset(w * 0.36f, h * 0.54f),
        scale = s * 0.76f,
        shadowColor = Color(0xFF275336),
        midColor = Color(0xFF3E7548),
        highlightColor = Color(0xFF74A968),
      )
      drawBroadleafTree(
        base = Offset(w * 0.62f, h * 0.59f),
        scale = s * 0.82f,
        shadowColor = Color(0xFF234B30),
        midColor = Color(0xFF386D44),
        highlightColor = Color(0xFF6B9F62),
      )
      drawBroadleafTree(
        base = Offset(w * 0.86f, h * 0.60f),
        scale = s * 1.05f,
        shadowColor = Color(0xFF1E422A),
        midColor = Color(0xFF31633D),
        highlightColor = Color(0xFF649A5C),
      )
      drawBroadleafTree(
        base = Offset(w * 0.92f, h * 0.64f),
        scale = s * 0.85f,
        shadowColor = Color(0xFF193823),
        midColor = Color(0xFF2B5736),
        highlightColor = Color(0xFF568B50),
      )

      // Foreground botanical grass & shrub tufts framing the lower corners
      drawGrassTuft(base = Offset(w * 0.06f, h * 0.92f), scale = s, color = Color(0xFF163522))
      drawGrassTuft(
        base = Offset(w * 0.16f, h * 0.95f),
        scale = s * 0.85f,
        color = Color(0xFF163522),
      )
      drawGrassTuft(
        base = Offset(w * 0.82f, h * 0.93f),
        scale = s * 0.9f,
        color = Color(0xFF132E1D),
      )
      drawGrassTuft(base = Offset(w * 0.93f, h * 0.90f), scale = s, color = Color(0xFF132E1D))

      // 9. Understated app map pins anchored naturally to the field plots
      val pinScale = s.coerceIn(0.82f, 1.15f)
      drawSquirclePin(
        tip = Offset(w * 0.25f, h * 0.64f),
        fillColor = Color(0xFF2E7D32),
        scale = pinScale * 0.92f,
        glyph = PinGlyph.CHECK,
      )
      drawSquirclePin(
        tip = Offset(w * 0.74f, h * 0.66f),
        fillColor = Color(0xFFD97706),
        scale = pinScale * 0.92f,
        glyph = PinGlyph.POINT,
      )
    }
  }
}

private enum class PinGlyph {
  CHECK,
  POINT,
}

/** Draws a stylized app squircle map pin anchored at [tip]. */
private fun DrawScope.drawSquirclePin(
  tip: Offset,
  fillColor: Color,
  scale: Float,
  glyph: PinGlyph,
) {
  val bodyW = 20f * scale
  val bodyH = 20f * scale
  val corner = 7f * scale
  val pointerH = 5f * scale
  val topLeft = Offset(tip.x - bodyW / 2f, tip.y - bodyH - pointerH)
  val center = Offset(tip.x, topLeft.y + bodyH / 2f)

  // Drop shadow at tip
  drawOval(
    color = Color.Black.copy(alpha = 0.24f),
    topLeft = Offset(tip.x - 6f * scale, tip.y - 2f * scale),
    size = Size(12f * scale, 4f * scale),
  )

  // White pointer triangle
  val pointerPath =
    Path().apply {
      moveTo(tip.x - 4.5f * scale, topLeft.y + bodyH - 1f)
      lineTo(tip.x, tip.y)
      lineTo(tip.x + 4.5f * scale, topLeft.y + bodyH - 1f)
      close()
    }
  drawPath(path = pointerPath, color = Color.White)

  // White outer squircle casing
  drawRoundRect(
    color = Color.White,
    topLeft = topLeft,
    size = Size(bodyW, bodyH),
    cornerRadius = CornerRadius(corner, corner),
  )

  // Colored inner squircle
  val inset = 1.8f * scale
  drawRoundRect(
    color = fillColor,
    topLeft = Offset(topLeft.x + inset, topLeft.y + inset),
    size = Size(bodyW - inset * 2f, bodyH - inset * 2f),
    cornerRadius = CornerRadius(corner - inset * 0.6f, corner - inset * 0.6f),
  )

  when (glyph) {
    PinGlyph.CHECK -> {
      val checkPath =
        Path().apply {
          moveTo(center.x - 4.2f * scale, center.y + 0.2f * scale)
          lineTo(center.x - 1.2f * scale, center.y + 3.2f * scale)
          lineTo(center.x + 4.5f * scale, center.y - 2.8f * scale)
        }
      drawPath(
        path = checkPath,
        color = Color.White,
        style =
          Stroke(
            width = 2.0f * scale,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
          ),
      )
    }
    PinGlyph.POINT -> {
      drawCircle(color = Color.White, radius = 3.0f * scale, center = center)
    }
  }
}
