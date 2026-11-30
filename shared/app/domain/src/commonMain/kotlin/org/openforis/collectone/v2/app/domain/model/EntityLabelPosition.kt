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
package org.openforis.collectone.v2.app.domain.model

import kotlin.math.hypot
import org.openforis.collectone.v2.map.Geometry
import org.openforis.collectone.v2.map.LatLng

/**
 * Where the name of this geometry sits: halfway along a line, or at a point's or polygon's
 * representative point; for a multi-part geometry, on its first part.
 */
val Geometry.labelPosition: LatLng
  get() {
    val line = parts.first() as? Geometry.LineString ?: return representativePoint
    return halfwayAlong(line.points)
  }

/**
 * Where the name of this map feature sits ([Geometry.labelPosition]), or [fallback] for a record
 * without geometry.
 */
fun GeospatialEntityItem.labelPositionOr(fallback: LatLng): LatLng =
  geometry?.labelPosition ?: fallback

/** The point halfway along the length of [points], measured in degrees. */
private fun halfwayAlong(points: List<LatLng>): LatLng {
  val segments = points.zipWithNext()
  var remaining = segments.sumOf { (a, b) -> degreesBetween(a, b) } / 2
  for ((a, b) in segments) {
    val length = degreesBetween(a, b)
    if (remaining <= length && length > 0) {
      val t = remaining / length
      return LatLng(
        a.latitude + (b.latitude - a.latitude) * t,
        a.longitude + (b.longitude - a.longitude) * t,
      )
    }
    remaining -= length
  }
  return points.last()
}

private fun degreesBetween(a: LatLng, b: LatLng): Double =
  hypot(b.latitude - a.latitude, b.longitude - a.longitude)
