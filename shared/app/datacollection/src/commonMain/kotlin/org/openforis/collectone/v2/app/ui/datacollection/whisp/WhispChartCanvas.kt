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
package org.openforis.collectone.v2.app.ui.datacollection.whisp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.max
import org.openforis.collectone.v2.app.domain.model.whisp.WhispYearlySeries

@Composable
internal fun WhispChartCanvas(
  visibleSeries: List<WhispYearlySeries>,
  seriesColors: Map<String, Color>,
  minYear: Int,
  maxYear: Int,
  yMax: Double,
  gridColor: Color,
  cutoffColor: Color,
  modifier: Modifier = Modifier,
) {
  val yearSpan = max(1, maxYear - minYear)
  Canvas(modifier = modifier) {
    val padTop = 6.dp.toPx()
    val padBottom = 6.dp.toPx()
    val padH = 4.dp.toPx()
    val plotW = (size.width - padH * 2f).coerceAtLeast(1f)
    val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)

    fun xForYear(year: Int): Float = padH + ((year - minYear).toFloat() / yearSpan) * plotW
    fun yForVal(value: Double): Float =
      padTop + plotH * (1f - (value / yMax).toFloat().coerceIn(0f, 1f))

    drawYearlyChartGrid(plotW, plotH, padH, padTop, gridColor)

    if (2020 in minYear..maxYear) {
      val cutoffX = xForYear(2020)
      drawLine(
        color = cutoffColor,
        start = Offset(cutoffX, padTop),
        end = Offset(cutoffX, padTop + plotH),
        strokeWidth = 1.25.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
      )
    }

    val baseY = padTop + plotH
    visibleSeries.forEach { series ->
      val color = seriesColors[series.key] ?: WhispChartPalette.first()
      drawYearlySeries(series, color, baseY, ::xForYear, ::yForVal)
    }
  }
}

private fun DrawScope.drawYearlyChartGrid(
  plotW: Float,
  plotH: Float,
  padH: Float,
  padTop: Float,
  gridColor: Color,
) {
  listOf(0f, 0.5f, 1f).forEach { frac ->
    val gy = padTop + plotH * frac
    drawLine(
      color = gridColor,
      start = Offset(padH, gy),
      end = Offset(padH + plotW, gy),
      strokeWidth = 1.dp.toPx(),
    )
  }
}

private fun DrawScope.drawYearlySeries(
  series: WhispYearlySeries,
  color: Color,
  baseY: Float,
  xForYear: (Int) -> Float,
  yForVal: (Double) -> Float,
) {
  if (series.points.isEmpty()) return
  val strokePath = Path()
  val fillPath = Path()
  series.points.forEachIndexed { idx, (year, value) ->
    val px = xForYear(year)
    val py = yForVal(value)
    if (idx == 0) {
      strokePath.moveTo(px, py)
      fillPath.moveTo(px, baseY)
      fillPath.lineTo(px, py)
    } else {
      strokePath.lineTo(px, py)
      fillPath.lineTo(px, py)
    }
    if (idx == series.points.lastIndex) {
      fillPath.lineTo(px, baseY)
      fillPath.close()
    }
  }
  drawPath(path = fillPath, color = color.copy(alpha = 0.12f))
  drawPath(
    path = strokePath,
    color = color,
    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
  series.points.forEach { (year, value) ->
    if (value > 0.0) {
      drawCircle(
        color = color,
        radius = 3.dp.toPx(),
        center = Offset(xForYear(year), yForVal(value)),
      )
    }
  }
}
