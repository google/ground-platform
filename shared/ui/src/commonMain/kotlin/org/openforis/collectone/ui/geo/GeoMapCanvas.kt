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
package org.openforis.collectone.ui.geo

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.ui.LocalImmersiveQuestionLayout
import org.openforis.collectone.ui.horizontalBleed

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

/** Test tag of a geo question's map ([GeoMapFrame]). */
const val GEO_MAP_FRAME_TAG = "geo-map-frame"

/**
 * Size of a geo question's column: as wide as the question, and under a
 * [LocalImmersiveQuestionLayout] also as tall, so its [GeoMapFrame] can take the height left over.
 */
@Composable
internal fun geoQuestionModifier(): Modifier =
  if (LocalImmersiveQuestionLayout.current != null) Modifier.fillMaxSize()
  else Modifier.fillMaxWidth()

/**
 * The frame that stacks a geo map's layers: rounded, bordered, and [height] tall in a scrolling
 * question. Under a [LocalImmersiveQuestionLayout] it instead takes all the height its column has
 * left and reaches both screen edges, without corners or a border.
 */
@Composable
internal fun ColumnScope.GeoMapFrame(height: Dp, content: @Composable BoxScope.() -> Unit) {
  val immersive = LocalImmersiveQuestionLayout.current
  Box(
    modifier =
      if (immersive != null) {
          Modifier.weight(1f)
            .fillMaxWidth()
            .horizontalBleed(immersive.horizontalBleed)
            .clipToBounds()
        } else {
          Modifier.fillMaxWidth()
            .height(height)
            .clip(MapShape)
            .border(1.dp, GeoMapColors.Border, MapShape)
        }
        .testTag(GEO_MAP_FRAME_TAG),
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

/**
 * Draws the crosshair reticle at the map center, in the panned accent when [isPanned]. [scale]
 * scales radii and strokes proportionally for miniature map previews.
 */
internal fun DrawScope.drawGeoReticle(isPanned: Boolean, scale: Float = 1f) {
  val reticleColor = if (isPanned) GeoMapColors.PannedAccent else GeoMapColors.Accent
  val ringRadius = (18f * scale).dp.toPx()
  val tickInner = (7f * scale).dp.toPx()
  val tickOuter = (25f * scale).dp.toPx()
  val strokeOuter = (3.5f * scale).dp.toPx()
  val strokeInner = (2f * scale).dp.toPx()

  drawCircle(
    color = GeoMapColors.Shadow.copy(alpha = 0.65f),
    radius = ringRadius,
    center = center,
    style = Stroke(width = strokeOuter),
  )
  drawCircle(
    color = reticleColor,
    radius = ringRadius,
    center = center,
    style = Stroke(width = strokeInner),
  )
  // Crosshair ticks: W, E, N, S.
  drawLine(
    color = reticleColor,
    start = Offset(center.x - tickOuter, center.y),
    end = Offset(center.x - tickInner, center.y),
    strokeWidth = strokeInner,
  )
  drawLine(
    color = reticleColor,
    start = Offset(center.x + tickInner, center.y),
    end = Offset(center.x + tickOuter, center.y),
    strokeWidth = strokeInner,
  )
  drawLine(
    color = reticleColor,
    start = Offset(center.x, center.y - tickOuter),
    end = Offset(center.x, center.y - tickInner),
    strokeWidth = strokeInner,
  )
  drawLine(
    color = reticleColor,
    start = Offset(center.x, center.y + tickInner),
    end = Offset(center.x, center.y + tickOuter),
    strokeWidth = strokeInner,
  )
  drawCircle(color = GeoMapColors.Shadow, radius = (4.5f * scale).dp.toPx(), center = center)
  drawCircle(
    color = if (isPanned) GeoMapColors.PannedCenterDot else GeoMapColors.CenterDot,
    radius = (3f * scale).dp.toPx(),
    center = center,
  )
}
