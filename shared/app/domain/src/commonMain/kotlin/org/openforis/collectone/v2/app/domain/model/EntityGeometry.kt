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

import openforis.collectone.v1.data.Geometry as GeometryProto
import openforis.collectone.v1.data.Position
import org.openforis.collectone.v2.core.geo.GeometryProtos
import org.openforis.collectone.v2.core.geo.geoid.AgStackGeoId
import org.openforis.collectone.v2.map.Geometry
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.map.LatLng

/**
 * Type of [GeospatialEntityItem.geometry], shown as the leading icon of list rows and details
 * headers; `null` for a record without geometry, i.e. a row in a Data table.
 */
val GeospatialEntityItem.geometryType: GeometryType?
  get() = geometry?.type

/**
 * The vertices of [this] geometry's first part: a point's position, a line's points, or a polygon's
 * exterior ring (open), for uses that take a single outline, like a Survey editor row.
 */
val Geometry.outline: List<LatLng>
  get() =
    when (val part = parts.first()) {
      is Geometry.Point -> listOf(part.position)
      is Geometry.LineString -> part.points
      is Geometry.Polygon -> part.rings.first()
      else -> emptyList()
    }

/**
 * Where the feature is: its geometry's representative point ([Geometry.representativePoint]), or
 * `null` for a record without geometry.
 */
val GeospatialEntityItem.position: LatLng?
  get() = geometry?.representativePoint

/** True when the record has a geometry the map can pan and zoom to. */
val GeospatialEntityItem.hasGeometry: Boolean
  get() = geometry != null

/**
 * Maximum map camera zoom used when fitting a selected entity of this geometry type into view, so
 * small features (and points, which have no extent) aren't framed too close; 0 without geometry.
 */
val GeometryType?.maxFramingZoom: Float
  get() =
    when (this) {
      GeometryType.POINT -> 16f
      GeometryType.LINE_STRING,
      GeometryType.POLYGON -> 17f
      null -> 0f
    }

/** Converts this domain [Geometry] into the canonical [GeometryProto] representation. */
fun Geometry.toProtoGeometry(): GeometryProto =
  when (this) {
    is Geometry.Point -> GeometryProtos.point(position.latitude, position.longitude)
    is Geometry.LineString -> GeometryProtos.lineString(points.map { it.toProtoPosition() })
    is Geometry.Polygon ->
      GeometryProtos.polygon(rings.map { ring -> ring.map { it.toProtoPosition() } })
    is Geometry.MultiPoint -> GeometryProtos.multiPoint(parts.map { it.position.toProtoPosition() })
    is Geometry.MultiLineString ->
      GeometryProtos.multiLineString(parts.map { line -> line.points.map { it.toProtoPosition() } })
    is Geometry.MultiPolygon ->
      GeometryProtos.multiPolygon(
        parts.map { poly -> poly.rings.map { ring -> ring.map { it.toProtoPosition() } } }
      )
  }

/**
 * Computes the offline primary candidate AgStack GeoID ([AgStackGeoId.computeCandidate]) for this
 * geometry, or `""` when `this` is `null` or has no valid coordinates.
 */
fun Geometry?.computeAgStackGeoId(): String =
  this?.let { AgStackGeoId.computeCandidate(it.toProtoGeometry()) }.orEmpty()

/**
 * True when [geoId] is a valid 64-character hex AgStack GeoID matching either the level-13 primary
 * or level-20 fallback candidate of this geometry.
 */
fun Geometry?.matchesAgStackGeoId(geoId: String): Boolean =
  this != null && AgStackGeoId.matchesGeometry(geoId, toProtoGeometry())

private fun LatLng.toProtoPosition(): Position = GeometryProtos.position(latitude, longitude)
