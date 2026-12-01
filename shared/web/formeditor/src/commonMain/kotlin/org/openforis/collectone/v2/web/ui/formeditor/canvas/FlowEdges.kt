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
package org.openforis.collectone.v2.web.ui.formeditor.canvas

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import org.openforis.collectone.v2.app.domain.model.editor.FlowEdge
import org.openforis.collectone.v2.app.domain.model.editor.FlowEdgeKind

internal fun DrawScope.drawFlowEdge(
  edge: FlowEdge,
  layout: FlowLayout,
  color: Color,
  strokeWidthDp: Dp,
) {
  val strokeWidth = strokeWidthDp.toPx()
  val dash =
    if (edge.kind == FlowEdgeKind.NEXT) null else PathEffect.dashPathEffect(floatArrayOf(12f, 8f))

  val fromRow = layout.slotRow(edge.from)
  val toRow = layout.slotRow(edge.to)

  if (fromRow != toRow) {
    // Cross-row branching connector: smooth cubic bezier S-curve
    val startX = (layout.slotX(edge.from) + layout.width(edge.from)).toPx()
    val startY = (layout.slotY(edge.from) + layout.height(edge.from) / 2).toPx()
    val endX = (layout.slotX(edge.to) - 2.dp).toPx()
    val endY = (layout.slotY(edge.to) + layout.height(edge.to) / 2).toPx()
    val dx = (endX - startX).coerceAtLeast(40f)
    val c1 = Offset(startX + dx * 0.5f, startY)
    val c2 = Offset(endX - dx * 0.5f, endY)
    val path =
      Path().apply {
        moveTo(startX, startY)
        cubicTo(c1.x, c1.y, c2.x, c2.y, endX, endY)
      }
    drawPath(path, color, style = Stroke(width = strokeWidth, pathEffect = dash))
    drawArrowHead(tip = Offset(endX, endY), from = Offset(endX - 10f, endY), color = color)
  } else if (edge.span == 1) {
    val startY = (layout.slotY(edge.from) + layout.height(edge.from) / 2).toPx()
    val endY = (layout.slotY(edge.to) + layout.height(edge.to) / 2).toPx()
    val start = Offset((layout.slotX(edge.from) + layout.width(edge.from)).toPx(), startY)
    val end = Offset((layout.slotX(edge.to) - 2.dp).toPx(), endY)
    if (layout.includeGhostSlot && edge.to == layout.endSlot) {
      val ghostLeft = Offset((layout.ghostX - 2.dp).toPx(), (layout.ghostY + CardHeight / 2).toPx())
      val ghostRight =
        Offset((layout.ghostX + CardWidth + 2.dp).toPx(), (layout.ghostY + CardHeight / 2).toPx())
      drawLine(color, start, ghostLeft, strokeWidth = strokeWidth, pathEffect = dash)
      drawLine(color, ghostRight, end, strokeWidth = strokeWidth, pathEffect = dash)
      drawArrowHead(tip = end, from = ghostRight, color = color)
    } else {
      drawLine(color, start, end, strokeWidth = strokeWidth, pathEffect = dash)
      drawArrowHead(tip = end, from = start, color = color)
    }
  } else {
    val sx = (layout.slotX(edge.from) + layout.width(edge.from) - ArcInset).toPx()
    val sy = layout.slotY(edge.from).toPx()
    val ex = (layout.slotX(edge.to) + ArcInset).toPx()
    val ey = (layout.slotY(edge.to) - 2.dp).toPx()
    val apexY = (layout.slotY(edge.from) - arcRise(edge.span)).toPx()
    val path =
      Path().apply {
        moveTo(sx, sy)
        cubicTo(sx, apexY, ex, apexY, ex, ey)
      }
    drawPath(path, color, style = Stroke(width = strokeWidth, pathEffect = dash))
    drawArrowHead(tip = Offset(ex, ey), from = Offset(ex, apexY), color = color)
  }
}

private fun DrawScope.drawArrowHead(tip: Offset, from: Offset, color: Color) {
  val angle = atan2(tip.y - from.y, tip.x - from.x)
  val length = 10.dp.toPx()
  val spread = 0.45f
  val path =
    Path().apply {
      moveTo(tip.x, tip.y)
      lineTo(tip.x - length * cos(angle - spread), tip.y - length * sin(angle - spread))
      lineTo(tip.x - length * cos(angle + spread), tip.y - length * sin(angle + spread))
      close()
    }
  drawPath(path, color)
}
