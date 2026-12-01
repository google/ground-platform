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

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import openforis.collectone.v1.forms.GeoPoint

/*
 * Building blocks of the built-in geo question maps shared by [GeoPointInputWidget] and
 * [GeoGeometryDrawingWidget]: the rounded map frame, the drawn basemap, the crosshair reticle, the
 * floating status chip and zoom buttons, and the undo / redo / capture buttons under the map.
 */

/** Zoom level a geo map opens at. */
internal const val DEFAULT_GEO_MAP_ZOOM: Float = 17.5f

/**
 * Degrees of latitude / longitude spanned by a geo map's width or height at [zoomLevel]: 0.0016° at
 * [DEFAULT_GEO_MAP_ZOOM], shrinking as the map zooms in.
 */
internal fun geoMapSpanDegrees(zoomLevel: Float): Float =
  0.0016f * (DEFAULT_GEO_MAP_ZOOM / zoomLevel.coerceIn(13f, 20f))

private val MapShape = RoundedCornerShape(12.dp)

/** The rounded, bordered, [height]-tall frame that stacks a geo map's layers. */
@Composable
internal fun GeoMapFrame(height: Dp, content: @Composable BoxScope.() -> Unit) {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .height(height)
        .clip(MapShape)
        .border(1.dp, GeoMapColors.Border, MapShape),
    content = content,
  )
}

/**
 * Screen position of [point] on a map centered on ([centerLat], [centerLon]) at [zoomLevel], where
 * the map's width and height each span [geoMapSpanDegrees].
 */
internal fun DrawScope.geoMapOffset(
  point: GeoPoint,
  centerLat: Double,
  centerLon: Double,
  zoomLevel: Float,
): Offset {
  val spanDeg = geoMapSpanDegrees(zoomLevel)
  val dLon = (point.longitude - centerLon).toFloat()
  val dLat = (point.latitude - centerLat).toFloat()
  return Offset(
    x = center.x + (dLon / spanDeg) * size.width,
    y = center.y - (dLat / spanDeg) * size.height,
  )
}

/** Draws the crosshair reticle at the map center, in the panned accent when [isPanned]. */
internal fun DrawScope.drawGeoReticle(isPanned: Boolean) {
  val reticleColor = if (isPanned) GeoMapColors.PannedAccent else GeoMapColors.Accent
  val ringRadius = 18.dp.toPx()
  val tickInner = 7.dp.toPx()
  val tickOuter = 25.dp.toPx()

  drawCircle(
    color = GeoMapColors.Shadow.copy(alpha = 0.65f),
    radius = ringRadius,
    center = center,
    style = Stroke(width = 3.5.dp.toPx()),
  )
  drawCircle(
    color = reticleColor,
    radius = ringRadius,
    center = center,
    style = Stroke(width = 2.dp.toPx()),
  )
  // Crosshair ticks: W, E, N, S.
  drawLine(
    color = reticleColor,
    start = Offset(center.x - tickOuter, center.y),
    end = Offset(center.x - tickInner, center.y),
    strokeWidth = 2.dp.toPx(),
  )
  drawLine(
    color = reticleColor,
    start = Offset(center.x + tickInner, center.y),
    end = Offset(center.x + tickOuter, center.y),
    strokeWidth = 2.dp.toPx(),
  )
  drawLine(
    color = reticleColor,
    start = Offset(center.x, center.y - tickOuter),
    end = Offset(center.x, center.y - tickInner),
    strokeWidth = 2.dp.toPx(),
  )
  drawLine(
    color = reticleColor,
    start = Offset(center.x, center.y + tickInner),
    end = Offset(center.x, center.y + tickOuter),
    strokeWidth = 2.dp.toPx(),
  )
  drawCircle(color = GeoMapColors.Shadow, radius = 4.5.dp.toPx(), center = center)
  drawCircle(
    color = if (isPanned) GeoMapColors.PannedCenterDot else GeoMapColors.CenterDot,
    radius = 3.dp.toPx(),
    center = center,
  )
}
