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
package org.openforis.collectone.ui

import org.openforis.collectone.core.forms.model.FieldState
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.GeoPoint

/**
 * Geometry a question can ask the collector to draw on the map, with the number of vertices needed
 * for a complete answer.
 */
enum class MapDrawingKind(val minVertices: Int) {
  POINT(1),
  LINE(2),
  POLYGON(3),
}

/** Returns the [MapDrawingKind] for [dataType], or `null` when it isn't a geometry type. */
fun mapDrawingKindOf(dataType: DataType): MapDrawingKind? =
  when (dataType) {
    DataType.DATA_TYPE_GEOPOINT -> MapDrawingKind.POINT
    DataType.DATA_TYPE_GEOTRACE -> MapDrawingKind.LINE
    DataType.DATA_TYPE_GEOSHAPE -> MapDrawingKind.POLYGON
    else -> null
  }

/** The vertices currently stored for a geometry question of [kind]. */
fun mapDrawingVertices(fieldState: FieldState, kind: MapDrawingKind): List<GeoPoint> {
  val scalar = fieldState.value?.scalar_value ?: return emptyList()
  return when (kind) {
    MapDrawingKind.POINT -> listOfNotNull(scalar.geopoint_value)
    MapDrawingKind.LINE -> scalar.geotrace_value?.points.orEmpty()
    MapDrawingKind.POLYGON -> scalar.geoshape_value?.points.orEmpty()
  }
}

/**
 * Whether a shape of [kind] drawn on the map is finished: it has enough distinct vertices
 * ([MapDrawingKind.minVertices]) and, for a polygon, its ring was closed back on the first vertex
 * ([isRingClosed]). An open polygon outline is never complete, however many vertices it has.
 */
fun isMapDrawingComplete(
  kind: MapDrawingKind,
  distinctVertexCount: Int,
  isRingClosed: Boolean,
): Boolean =
  distinctVertexCount >= kind.minVertices && (kind != MapDrawingKind.POLYGON || isRingClosed)
