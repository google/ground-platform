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
package org.openforis.collectone.app.domain.model

import kotlin.math.max
import kotlin.math.round
import kotlin.math.roundToInt
import org.openforis.collectone.core.geo.Wgs84
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.LatLng

/**
 * The size of a map feature's geometry, as stored on the feature (`EntityRecord.area_hectares` and
 * `perimeter_meters`).
 *
 * @property areaHectares the area polygons enclose, in hectares to 4 decimal places (1 m²); 0 for
 *   points and lines.
 * @property perimeterMeters the length of a polygon's boundary or of a line, in whole meters (the
 *   record stores a `double`, which is rounded to the nearest meter when read); 0 for points.
 */
data class GeometryMeasures(val areaHectares: Double, val perimeterMeters: Int) {
  companion object {
    /** The measures of a feature whose geometry wasn't recorded: both 0, which reads as unset. */
    val NONE = GeometryMeasures(areaHectares = 0.0, perimeterMeters = 0)
  }
}

/**
 * The measures of this geometry on the WGS 84 ellipsoid: the geodesic area of its polygons
 * ([Wgs84.ringAreaHa], exterior rings less their holes) and the length of its polygon rings or
 * lines, summed over the parts of a multi-part geometry. Geometries that cross the antimeridian
 * aren't supported.
 */
fun Geometry.measures(): GeometryMeasures =
  GeometryMeasures(
    areaHectares = round(areaHectares() * AREA_HECTARES_PRECISION) / AREA_HECTARES_PRECISION,
    perimeterMeters = lengthMeters().roundToInt(),
  )

/** Stored areas keep 4 decimal places of a hectare, which is 1 m². */
private const val AREA_HECTARES_PRECISION = 10_000.0

private fun Geometry.areaHectares(): Double =
  when (this) {
    is Geometry.Polygon ->
      max(0.0, ringAreaHectares(rings.first()) - rings.drop(1).sumOf(::ringAreaHectares))
    is Geometry.Point,
    is Geometry.LineString -> 0.0
    is Geometry.Multi<*> -> parts.sumOf { it.areaHectares() }
  }

private fun Geometry.lengthMeters(): Double =
  when (this) {
    is Geometry.Polygon -> rings.sumOf { ring -> pathLengthMeters(ring + ring.first()) }
    is Geometry.LineString -> pathLengthMeters(points)
    is Geometry.Point -> 0.0
    is Geometry.Multi<*> -> parts.sumOf { it.lengthMeters() }
  }

private fun ringAreaHectares(ring: List<LatLng>): Double =
  Wgs84.ringAreaHa(
    DoubleArray(ring.size) { ring[it].latitude },
    DoubleArray(ring.size) { ring[it].longitude },
  )

/** The length of the path through [points], each segment measured with [Wgs84.localDistanceM]. */
private fun pathLengthMeters(points: List<LatLng>): Double =
  points.zipWithNext().sumOf { (from, to) ->
    Wgs84.localDistanceM(from.latitude, from.longitude, to.latitude, to.longitude)
  }
