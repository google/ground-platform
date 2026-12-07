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
package org.openforis.collectone.web.ui.surveyeditor.layermap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.ui.map.contentColorOnArgb
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.MapCameraState

private const val LABEL_MIN_ZOOM = 13.0

private fun polyline(pts: List<Offset>, closed: Boolean) =
  Path().apply {
    moveTo(pts.first().x, pts.first().y)
    pts.drop(1).forEach { lineTo(it.x, it.y) }
    if (closed) close()
  }

/**
 * The editing chrome drawn over the map: the selected feature's vertex and midpoint handles, the
 * feature labels, and the feature being drawn. Draw-only (no pointer input), so gestures reach the
 * map below.
 */
@Composable
internal fun LayerMapEditingChrome(
  cameraState: MapCameraState,
  dataset: EntityDataset,
  selectedRow: String?,
  geometryEditable: Boolean,
  showLabels: Boolean,
  layerColor: Color,
  tool: MapTool,
  draft: List<LatLng>,
  hover: ScreenPoint?,
  isExamplePreview: Boolean = false,
) {
  val colors = MaterialTheme.colorScheme
  val textMeasurer = rememberTextMeasurer()
  val labelStyle =
    MaterialTheme.typography.labelSmall.copy(
      color = colors.onSurface,
      fontWeight = if (isExamplePreview) FontWeight.Medium else FontWeight.Bold,
      fontStyle = if (isExamplePreview) FontStyle.Italic else FontStyle.Normal,
    )

  Canvas(modifier = Modifier.fillMaxSize()) {
    val zoom = cameraState.position.zoom // Redraw on every camera change.

    val selected = dataset.rows.firstOrNull { it.key == selectedRow }
    with(LayerMapDrawScope(this, cameraState)) {
      if (geometryEditable && selected != null && dataset.geometryType != GeometryType.POINT) {
        drawSelectedFeatureHandles(selected, dataset, layerColor, colors)
      }

      // Feature labels on pills of the layer color (or ghosted dashed pills for example features,
      // which stay visible at every zoom level so they are never mistaken for real saved data).
      if (showLabels && (isExamplePreview || zoom >= LABEL_MIN_ZOOM)) {
        drawFeatureLabels(
          dataset = dataset,
          layerColor = layerColor,
          colors = colors,
          textMeasurer = textMeasurer,
          labelStyle = labelStyle,
          isExamplePreview = isExamplePreview,
        )
      }

      // In-progress drawing.
      if (tool == MapTool.DRAW) {
        drawFeatureBeingDrawn(draft, hover, dataset, layerColor)
      }
    }
  }
}

/** A draw scope that knows where the map's positions are on the canvas. */
private class LayerMapDrawScope(drawScope: DrawScope, private val cameraState: MapCameraState) :
  DrawScope by drawScope {
  fun project(p: LatLng): ScreenPoint = cameraState.project(p).toScreenPoint()

  fun proj(p: LatLng): Offset =
    project(p).let { Offset((it.x * density).toFloat(), (it.y * density).toFloat()) }

  fun ScreenPoint.toOffset() = Offset((x * density).toFloat(), (y * density).toFloat())
}

/** The vertex and midpoint handles of the selected feature. */
private fun LayerMapDrawScope.drawSelectedFeatureHandles(
  selected: EntityRow,
  dataset: EntityDataset,
  layerColor: Color,
  colors: ColorScheme,
) {
  val screen = selected.geometry.map(::project)
  midpoints(screen, closed = dataset.geometryType == GeometryType.POLYGON).forEach {
    val m = it.toOffset()
    drawCircle(Color.White.copy(alpha = 0.75f), radius = 4.5.dp.toPx(), center = m)
    drawCircle(layerColor, radius = 4.5.dp.toPx(), center = m, style = Stroke(1.5f))
  }
  screen.forEach {
    val v = it.toOffset()
    drawCircle(Color.White, radius = 6.dp.toPx(), center = v)
    drawCircle(colors.primary, radius = 6.dp.toPx(), center = v, style = Stroke(2.5f))
  }
}

/**
 * The features' labels, on pills of the layer color below each feature (or ghosted dashed-outline
 * pills when [isExamplePreview] is true).
 */
private fun LayerMapDrawScope.drawFeatureLabels(
  dataset: EntityDataset,
  layerColor: Color,
  colors: ColorScheme,
  textMeasurer: TextMeasurer,
  labelStyle: TextStyle,
  isExamplePreview: Boolean,
) {
  val onLayerColor = Color(contentColorOnArgb(layerColor.toArgb().toLong() and 0xFFFFFFFFL))
  val pillColor = if (isExamplePreview) colors.surface.copy(alpha = 0.88f) else layerColor
  val textColor = if (isExamplePreview) colors.onSurfaceVariant else onLayerColor
  val dashedBorder =
    if (isExamplePreview) {
      Stroke(
        width = 1.25.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)),
      )
    } else {
      null
    }
  dataset.rows.forEach { row ->
    val pts = row.geometry.map(::proj)
    if (pts.isEmpty()) return@forEach
    val anchorX = pts.map { it.x }.average().toFloat()
    val anchorY = pts.maxOf { it.y } + 10.dp.toPx()
    // Skip off-screen features before the (comparatively costly) text measurement.
    if (anchorX !in -200f..size.width + 200f || anchorY !in -50f..size.height + 50f) {
      return@forEach
    }
    val label = dataset.labelOf(row)
    if (label.isBlank()) return@forEach
    val measured = textMeasurer.measure(label, labelStyle)
    val padX = 6.dp.toPx()
    val padY = 2.dp.toPx()
    val topLeft = Offset(anchorX - measured.size.width / 2f, anchorY)
    val pillTopLeft = Offset(topLeft.x - padX, topLeft.y - padY)
    val pillSize = Size(measured.size.width + 2 * padX, measured.size.height + 2 * padY)
    val cornerRadius = CornerRadius(8.dp.toPx())
    drawRoundRect(
      color = pillColor,
      topLeft = pillTopLeft,
      size = pillSize,
      cornerRadius = cornerRadius,
    )
    if (dashedBorder != null) {
      drawRoundRect(
        color = layerColor.copy(alpha = 0.75f),
        topLeft = pillTopLeft,
        size = pillSize,
        cornerRadius = cornerRadius,
        style = dashedBorder,
      )
    }
    drawText(measured, color = textColor, topLeft = topLeft)
  }
}

/** The feature being drawn: its outline so far, its vertices, and the pointer's position. */
private fun LayerMapDrawScope.drawFeatureBeingDrawn(
  draft: List<LatLng>,
  hover: ScreenPoint?,
  dataset: EntityDataset,
  layerColor: Color,
) {
  val casing = Color.Black.copy(alpha = 0.35f)
  val hoverOffset = hover?.toOffset()
  val pts = draft.map(::proj)
  if (pts.isNotEmpty()) {
    val preview = if (hoverOffset != null) pts + hoverOffset else pts
    val closed = dataset.geometryType == GeometryType.POLYGON && preview.size >= 3
    val path = polyline(preview, closed)
    if (closed) drawPath(path, layerColor.copy(alpha = 0.2f))
    drawPath(
      path,
      Color.White,
      style =
        Stroke(
          2.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
        ),
    )
    pts.forEachIndexed { i, p ->
      val r = if (i == 0 || i == pts.lastIndex) 7.dp.toPx() else 5.dp.toPx()
      drawCircle(Color.White, radius = r, center = p)
      drawCircle(layerColor, radius = r, center = p, style = Stroke(2.5f))
    }
  }
  if (hoverOffset != null) {
    drawCircle(
      Color.White,
      radius = 5.dp.toPx(),
      center = hoverOffset,
      style = Stroke(2f),
    )
    drawCircle(casing, radius = 7.dp.toPx(), center = hoverOffset, style = Stroke(1f))
  }
}
