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

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.v2.map.Geometry
import org.openforis.collectone.v2.map.LatLng

/** Where a map feature's name sits. */
class EntityLabelPositionTest {
  private val a = LatLng(0.0, 0.0)
  private val b = LatLng(0.0, 2.0)
  private val c = LatLng(0.0, 4.0)

  private fun entity(geometry: Geometry?) =
    GeospatialEntityItem(
      id = "e",
      label = "e",
      datasetId = "d",
      datasetName = "d",
      layerId = "layer-d",
      geoId = "",
      geometry = geometry,
      areaHectares = 0.0,
      perimeterMeters = 0,
      colorHex = 0,
      properties = emptyMap(),
      submissions = emptyList(),
    )

  @Test
  fun labelPosition_isHalfwayAlongALine() {
    assertEquals(b, Geometry.LineString(listOf(a, b, c)).labelPosition)
    assertEquals(LatLng(0.0, 1.0), Geometry.LineString(listOf(a, b)).labelPosition)
  }

  @Test
  fun labelPosition_ofADegenerateLine_isItsEnd() {
    assertEquals(a, Geometry.LineString(listOf(a, a)).labelPosition)
  }

  @Test
  fun labelPosition_ofAPointOrPolygon_isItsRepresentativePoint() {
    val polygon = Geometry.Polygon(listOf(listOf(a, b, LatLng(2.0, 2.0), a)))

    assertEquals(a, Geometry.Point(a).labelPosition)
    assertEquals(polygon.representativePoint, polygon.labelPosition)
  }

  @Test
  fun labelPositionOr_usesTheGeometry_andTheFallbackWithoutOne() {
    val fallback = LatLng(9.0, 9.0)

    assertEquals(b, entity(Geometry.LineString(listOf(a, b, c))).labelPositionOr(fallback))
    assertEquals(fallback, entity(geometry = null).labelPositionOr(fallback))
  }
}
