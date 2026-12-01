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

/** Draws a soft, organic multi-lobe cloud with a flat base. */
internal fun DrawScope.drawSoftCloud(center: Offset, scale: Float, color: Color) {
  val w = 48f * scale
  val h = 12f * scale
  drawRoundRect(
    color = color,
    topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
    size = Size(w, h),
    cornerRadius = CornerRadius(h / 2f, h / 2f),
  )
  drawCircle(
    color = color,
    radius = 9f * scale,
    center = Offset(center.x - 9f * scale, center.y - 3f * scale),
  )
  drawCircle(
    color = color,
    radius = 11.5f * scale,
    center = Offset(center.x + 3f * scale, center.y - 5f * scale),
  )
  drawCircle(
    color = color,
    radius = 7.5f * scale,
    center = Offset(center.x + 14f * scale, center.y - 2f * scale),
  )
}

/** Draws a delicate distant bird silhouette in flight. */
internal fun DrawScope.drawBirdSilhouette(center: Offset, scale: Float) {
  val bird =
    Path().apply {
      moveTo(center.x - 5.5f * scale, center.y + 1.2f * scale)
      cubicTo(
        center.x - 3f * scale,
        center.y - 2.2f * scale,
        center.x - 1f * scale,
        center.y - 1.5f * scale,
        center.x,
        center.y + 0.5f * scale,
      )
      cubicTo(
        center.x + 1f * scale,
        center.y - 1.5f * scale,
        center.x + 3f * scale,
        center.y - 2.2f * scale,
        center.x + 5.5f * scale,
        center.y + 1.2f * scale,
      )
    }
  drawPath(
    path = bird,
    color = Color(0xFF567D6E).copy(alpha = 0.75f),
    style = Stroke(width = 1.3f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}
