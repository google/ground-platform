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
package org.openforis.collectone.app.data.mapper.survey

import org.openforis.collectone.app.data.mapper.ReservedFields
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.proto.common.Geometry
import org.openforis.collectone.proto.common.GeometryType as GeometryTypeProto
import org.openforis.collectone.proto.common.Position
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.survey.DataTableRow

/**
 * Maps the Survey editor's vertex lists (Map layer rows) to the canonical geometry of
 * `DataTableRow.geometry`, and back. Rows stored before that field (`repeated forms.GeoPoint` field
 * 3 of `DataTableRow`, reserved now) still decode (`docs/technical/model/data/05-geometry.md`,
 * "Migration").
 */
internal object SurveyGeometryMapper {
  /** Reserved field number of the legacy vertices of `DataTableRow`. */
  const val ROW_LEGACY_VERTICES = 3

  /**
   * The geometry of a Map layer row of [type] with [vertices], or `null` for a row without any. A
   * Point row with more than one vertex is a MultiPoint, so no vertex is lost.
   */
  fun rowGeometryToProto(type: GeometryType, vertices: List<LatLng>): Geometry? {
    if (vertices.isEmpty()) return null
    val positions = vertices.map(::position)
    return when (type) {
      GeometryType.POINT ->
        if (positions.size == 1) GeometryProtos.point(vertices[0].latitude, vertices[0].longitude)
        else GeometryProtos.multiPoint(positions)
      GeometryType.LINE_STRING -> GeometryProtos.lineString(positions)
      GeometryType.POLYGON -> GeometryProtos.polygon(listOf(positions))
    }
  }

  /** The vertices of [row]: those of its geometry, else the ones a legacy row stored. */
  fun rowVertices(row: DataTableRow): List<LatLng> =
    row.geometry?.let(::vertices)
      ?: ReservedFields.values(row.unknownFields, ROW_LEGACY_VERTICES, GeoPoint.ADAPTER).map {
        LatLng.coerced(it.latitude, it.longitude)
      }

  /** Every vertex of [geometry], without the closing vertex of polygon rings. */
  private fun vertices(geometry: Geometry): List<LatLng> =
    when (GeometryProtos.typeOf(geometry)) {
      GeometryTypeProto.GEOMETRY_TYPE_POINT -> listOfNotNull(geometry.point)
      GeometryTypeProto.GEOMETRY_TYPE_LINE_STRING -> geometry.line_string?.positions.orEmpty()
      GeometryTypeProto.GEOMETRY_TYPE_POLYGON ->
        GeometryProtos.open(geometry.polygon?.rings?.firstOrNull()?.positions.orEmpty())
      GeometryTypeProto.GEOMETRY_TYPE_MULTI_POINT -> geometry.multi_point?.positions.orEmpty()
      GeometryTypeProto.GEOMETRY_TYPE_MULTI_LINE_STRING ->
        geometry.multi_line_string?.lines.orEmpty().flatMap { it.positions }
      GeometryTypeProto.GEOMETRY_TYPE_MULTI_POLYGON ->
        geometry.multi_polygon?.polygons.orEmpty().flatMap {
          GeometryProtos.open(it.rings.firstOrNull()?.positions.orEmpty())
        }
      GeometryTypeProto.GEOMETRY_TYPE_UNSPECIFIED,
      null -> emptyList()
    }.map(::latLng)

  private fun position(point: LatLng): Position =
    GeometryProtos.position(point.latitude, point.longitude)

  private fun latLng(position: Position): LatLng =
    LatLng.coerced(position.latitude, position.longitude)
}
