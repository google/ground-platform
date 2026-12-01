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

import org.openforis.collectone.v2.app.domain.model.roundTo
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * Clamps [raw] into Mapbox Static Images bounds (`[-180, 180]` × `[-85, 85]`) and guarantees `west
 * < east` and `south < north` with at least [SurveyThumbnailGenerator.MIN_BOUNDS_SPAN_DEG].
 */
fun sanitizeThumbnailBounds(raw: LngLatBounds): LngLatBounds {
  val minSpan = SurveyThumbnailGenerator.MIN_BOUNDS_SPAN_DEG
  val maxLat = SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT
  val (west, east) =
    sanitizeAxisRange(raw.west, raw.east, minVal = -180.0, maxVal = 180.0, minSpan = minSpan)
  val (south, north) =
    sanitizeAxisRange(raw.south, raw.north, minVal = -maxLat, maxVal = maxLat, minSpan = minSpan)
  return LngLatBounds(
    west = west.roundTo(6),
    south = south.roundTo(6),
    east = east.roundTo(6),
    north = north.roundTo(6),
  )
}

private fun sanitizeAxisRange(
  rawLo: Double,
  rawHi: Double,
  minVal: Double,
  maxVal: Double,
  minSpan: Double,
): Pair<Double, Double> {
  val finiteLo = if (rawLo.isFinite()) rawLo else 0.0
  val finiteHi = if (rawHi.isFinite()) rawHi else 0.0
  val clampedLo = finiteLo.coerceIn(minVal, maxVal)
  val clampedHi = finiteHi.coerceIn(minVal, maxVal)
  var lo = if (clampedLo <= clampedHi) clampedLo else clampedHi
  var hi = if (clampedLo <= clampedHi) clampedHi else clampedLo
  if (hi - lo < minSpan) {
    val mid = (lo + hi) / 2.0
    lo = mid - minSpan / 2.0
    hi = mid + minSpan / 2.0
    if (lo < minVal) {
      lo = minVal
      hi = (minVal + minSpan).coerceAtMost(maxVal)
    } else if (hi > maxVal) {
      hi = maxVal
      lo = (maxVal - minSpan).coerceAtLeast(minVal)
    }
  }
  return lo to hi
}
