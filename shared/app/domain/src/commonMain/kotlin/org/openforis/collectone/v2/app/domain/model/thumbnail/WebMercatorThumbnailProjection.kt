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
package org.openforis.collectone.v2.app.domain.model.thumbnail

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * Pure Web Mercator (`EPSG:3857`) projection and XYZ slippy-map tile math used to project framed
 * bounds and vector AOI/feature overlays proportionally inside [SurveyMapThumbnail].
 */
object WebMercatorThumbnailProjection {
  private const val MAX_MERCATOR_LAT: Double = 85.05112878

  /** Maps longitude in `[-180, 180]` to normalized Web Mercator `x` in `[0, 1]`. */
  fun lngToNormX(lng: Double): Double = ((lng + 180.0) / 360.0).coerceIn(0.0, 1.0)

  /**
   * Maps latitude in degrees to normalized Web Mercator `y` in `[0, 1]` (`0` at north, `1` south).
   */
  fun latToNormY(lat: Double): Double {
    val clamped = lat.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
    val rad = clamped * PI / 180.0
    val mercN = ln(tan(rad) + 1.0 / cos(rad))
    return ((1.0 - mercN / PI) / 2.0).coerceIn(0.0, 1.0)
  }

  /** Continuous Web Mercator zoom that fits [bounds] inside a logical thumbnail viewport. */
  fun continuousZoomForBounds(bounds: LngLatBounds): Double {
    val dx = abs(lngToNormX(bounds.east) - lngToNormX(bounds.west))
    val dy = abs(latToNormY(bounds.south) - latToNormY(bounds.north))
    val spanNorm = max(max(dx, dy), 1e-6)
    val zoom = ln(160.0 / (256.0 * spanNorm)) / ln(2.0)
    return (zoom.coerceIn(2.0, 17.5) * 100.0).roundToInt() / 100.0
  }

  /**
   * Computes the covering XYZ raster tiles for [bounds] at an integer zoom chosen so the viewport
   * spans at most [maxTilesPerAxis] tiles along each axis.
   */
  fun coveringTiles(
    bounds: LngLatBounds,
    fallbackZoom: Double = SurveyThumbnail.DEFAULT_ZOOM,
    maxTilesPerAxis: Int = 3,
  ): List<SurveyThumbnailTileCoord> {
    val minNormX = min(lngToNormX(bounds.west), lngToNormX(bounds.east))
    val maxNormX = max(lngToNormX(bounds.west), lngToNormX(bounds.east))
    val minNormY = min(latToNormY(bounds.north), latToNormY(bounds.south))
    val maxNormY = max(latToNormY(bounds.north), latToNormY(bounds.south))

    val baseZoom =
      continuousZoomForBounds(bounds).takeIf { it.isFinite() }?.roundToInt()
        ?: fallbackZoom.roundToInt()
    var z = baseZoom.coerceIn(2, 17)

    while (z > 2) {
      val n = 1 shl z
      val minTx = floor(minNormX * n).toInt().coerceIn(0, n - 1)
      val maxTx = floor(maxNormX * n).toInt().coerceIn(0, n - 1)
      val minTy = floor(minNormY * n).toInt().coerceIn(0, n - 1)
      val maxTy = floor(maxNormY * n).toInt().coerceIn(0, n - 1)
      if ((maxTx - minTx + 1) <= maxTilesPerAxis && (maxTy - minTy + 1) <= maxTilesPerAxis) {
        break
      }
      z--
    }

    val n = 1 shl z
    val minTx = floor(minNormX * n).toInt().coerceIn(0, n - 1)
    val maxTx = floor(maxNormX * n).toInt().coerceIn(0, n - 1)
    val minTy = floor(minNormY * n).toInt().coerceIn(0, n - 1)
    val maxTy = floor(maxNormY * n).toInt().coerceIn(0, n - 1)

    val tiles = mutableListOf<SurveyThumbnailTileCoord>()
    val invN = 1.0 / n.toDouble()
    for (ty in minTy..maxTy) {
      for (tx in minTx..maxTx) {
        tiles.add(
          SurveyThumbnailTileCoord(
            z = z,
            x = tx,
            y = ty,
            normLeft = tx * invN,
            normTop = ty * invN,
            normRight = (tx + 1) * invN,
            normBottom = (ty + 1) * invN,
          )
        )
      }
    }
    return tiles
  }
}
