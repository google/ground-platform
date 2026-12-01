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
package org.openforis.collectone.v2.core.forms.ui.geo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/*
 * Building blocks of the built-in geo question maps shared by [GeoPointInputWidget] and
 * [GeoGeometryDrawingWidget]: the rounded map frame, the drawn basemap, the crosshair reticle, the
 * floating status chip and zoom buttons, and the undo / redo / capture buttons under the map.
 */

/**
 * The drawn stand-in basemap: field parcels, a survey grid, an optional dashed stream
 * ([showStream]) and, with [hasLiveFix], the collector's GPS dot. Everything but the crosshair
 * moves with the pan offset. When [panAllowed], dragging reports pixel deltas and the map size to
 * [onPanDeltaPixels].
 */
@Composable
internal fun GeoMapBasemap(
  panOffsetLat: Double,
  panOffsetLon: Double,
  zoomLevel: Float,
  panAllowed: Boolean,
  hasLiveFix: Boolean,
  accuracyMeters: Double?,
  showStream: Boolean,
  gestureKey: Any?,
  onPanDeltaPixels: (dxPx: Float, dyPx: Float, widthPx: Float, heightPx: Float) -> Unit,
) {
  Canvas(
    modifier =
      Modifier.fillMaxSize().background(GeoMapColors.Background).pointerInput(
        gestureKey,
        panAllowed,
        zoomLevel,
      ) {
        if (panAllowed) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            onPanDeltaPixels(
              dragAmount.x,
              dragAmount.y,
              size.width.toFloat(),
              size.height.toFloat(),
            )
          }
        }
      }
  ) {
    val spanDeg = geoMapSpanDegrees(zoomLevel)
    val shiftX = (-panOffsetLon.toFloat() / spanDeg) * size.width
    val shiftY = (panOffsetLat.toFloat() / spanDeg) * size.height
    drawFieldParcels(shiftX, shiftY)
    drawSurveyGrid(shiftX, shiftY)
    if (showStream) drawStream(shiftX, shiftY)
    if (hasLiveFix) {
      drawLiveGpsDot(
        center = Offset(x = size.width / 2f + shiftX, y = size.height / 2f + shiftY),
        accuracyMeters = accuracyMeters,
      )
    }
  }
}

private fun DrawScope.drawFieldParcels(shiftX: Float, shiftY: Float) {
  drawRect(
    color = GeoMapColors.FieldParcelLight,
    topLeft = Offset(size.width * 0.08f + shiftX, size.height * 0.10f + shiftY),
    size = Size(size.width * 0.36f, size.height * 0.34f),
  )
  drawRect(
    color = GeoMapColors.FieldParcelLighter,
    topLeft = Offset(size.width * 0.52f + shiftX, size.height * 0.16f + shiftY),
    size = Size(size.width * 0.38f, size.height * 0.42f),
  )
  drawRect(
    color = GeoMapColors.FieldParcelDark,
    topLeft = Offset(size.width * 0.18f + shiftX, size.height * 0.56f + shiftY),
    size = Size(size.width * 0.44f, size.height * 0.32f),
  )
}

private fun DrawScope.drawSurveyGrid(shiftX: Float, shiftY: Float) {
  val gridStepX = size.width / 6f
  val gridStepY = size.height / 4f
  val offsetModX = ((shiftX % gridStepX) + gridStepX) % gridStepX
  val offsetModY = ((shiftY % gridStepY) + gridStepY) % gridStepY
  for (i in -1..6) {
    val x = i * gridStepX + offsetModX
    drawLine(
      color = Color.White.copy(alpha = 0.08f),
      start = Offset(x, 0f),
      end = Offset(x, size.height),
      strokeWidth = 1f,
    )
  }
  for (j in -1..4) {
    val y = j * gridStepY + offsetModY
    drawLine(
      color = Color.White.copy(alpha = 0.08f),
      start = Offset(0f, y),
      end = Offset(size.width, y),
      strokeWidth = 1f,
    )
  }
}

private fun DrawScope.drawStream(shiftX: Float, shiftY: Float) {
  val streamPath =
    Path().apply {
      moveTo(0f + shiftX * 0.5f, size.height * 0.78f + shiftY)
      cubicTo(
        size.width * 0.35f + shiftX,
        size.height * 0.62f + shiftY,
        size.width * 0.65f + shiftX,
        size.height * 0.40f + shiftY,
        size.width * 1.05f + shiftX * 0.5f,
        size.height * 0.18f + shiftY,
      )
    }
  drawPath(
    path = streamPath,
    color = GeoMapColors.Stream.copy(alpha = 0.28f),
    style =
      Stroke(width = 2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))),
  )
}

/** Draws the collector's live GPS position at [center] with a halo sized by [accuracyMeters]. */
internal fun DrawScope.drawLiveGpsDot(center: Offset, accuracyMeters: Double?) {
  val haloRadiusDp = ((accuracyMeters ?: 0.0).toFloat() * 3.2f).coerceIn(14f, 56f).dp
  drawCircle(
    color = GeoMapColors.GpsAccuracyHalo.copy(alpha = 0.22f),
    radius = haloRadiusDp.toPx(),
    center = center,
  )
  drawCircle(
    color = GeoMapColors.GpsAccuracyRing.copy(alpha = 0.55f),
    radius = haloRadiusDp.toPx(),
    center = center,
    style = Stroke(width = 1.2.dp.toPx()),
  )
  drawCircle(color = Color.White, radius = 7.dp.toPx(), center = center)
  drawCircle(color = GeoMapColors.GpsDot, radius = 5.dp.toPx(), center = center)
}
