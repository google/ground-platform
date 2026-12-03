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

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.LatLng

class GeometryMeasuresTest {
  /**
   * A rectangle with its south-west corner at [south], [west], given the degrees its sides span.
   */
  private fun rectangle(south: Double, west: Double, latSpan: Double, lngSpan: Double) =
    listOf(
      LatLng(south, west),
      LatLng(south, west + lngSpan),
      LatLng(south + latSpan, west + lngSpan),
      LatLng(south + latSpan, west),
    )

  /** A 100 m square at the equator: 1° is 110,574 m of latitude and 111,319 m of longitude. */
  private val equatorSquare =
    rectangle(south = 0.0, west = 36.0, latSpan = 100 / 110_574.0, lngSpan = 100 / 111_319.5)

  @Test
  fun point_hasNoAreaOrPerimeter() {
    assertEquals(GeometryMeasures.NONE, Geometry.Point(LatLng(1.5, 2.5)).measures())
  }

  @Test
  fun polygon_100mSquareAtTheEquator_isOneHectareWithA400mPerimeter() {
    val measures = Geometry.Polygon(listOf(equatorSquare)).measures()

    assertEquals(1.0, measures.areaHectares, 0.005)
    assertEquals(400, measures.perimeterMeters)
  }

  @Test
  fun polygon_areaIsRoundedToASquareMeter() {
    val area = Geometry.Polygon(listOf(equatorSquare)).measures().areaHectares

    assertEquals(area, kotlin.math.round(area * 10_000) / 10_000)
  }

  @Test
  fun polygon_ignoresTheDirectionOfItsRing() {
    assertEquals(
      Geometry.Polygon(listOf(equatorSquare)).measures(),
      Geometry.Polygon(listOf(equatorSquare.reversed())).measures(),
    )
  }

  @Test
  fun polygon_atHighLatitude_usesTheShorterDegreesOfLongitude() {
    // At 60°N, 1° is 111,412 m of latitude and 55,800 m of longitude.
    val square =
      rectangle(south = 60.0, west = 10.0, latSpan = 200 / 111_412.0, lngSpan = 50 / 55_800.0)

    val measures = Geometry.Polygon(listOf(square)).measures()

    assertEquals(1.0, measures.areaHectares, 0.005)
    assertEquals(500, measures.perimeterMeters)
  }

  @Test
  fun polygon_holesReduceTheAreaAndAddToThePerimeter() {
    // A 50 m square hole inside the 100 m square.
    val hole =
      rectangle(south = 0.0002, west = 36.0002, latSpan = 50 / 110_574.0, lngSpan = 50 / 111_319.5)

    val measures = Geometry.Polygon(listOf(equatorSquare, hole)).measures()

    assertEquals(0.75, measures.areaHectares, 0.005)
    assertEquals(600, measures.perimeterMeters)
  }

  @Test
  fun line_hasItsLengthAsPerimeterAndNoArea() {
    // 300 m east along the equator, then 400 m north.
    val line =
      Geometry.LineString(
        listOf(
          LatLng(0.0, 36.0),
          LatLng(0.0, 36.0 + 300 / 111_319.5),
          LatLng(400 / 110_574.0, 36.0 + 300 / 111_319.5),
        )
      )

    assertEquals(GeometryMeasures(areaHectares = 0.0, perimeterMeters = 700), line.measures())
  }

  @Test
  fun multiPartGeometries_sumTheirParts() {
    val square = Geometry.Polygon(listOf(equatorSquare))
    val other =
      Geometry.Polygon(listOf(equatorSquare.map { LatLng(it.latitude, it.longitude + 1) }))
    val line = Geometry.LineString(listOf(LatLng(0.0, 36.0), LatLng(0.0, 36.0 + 300 / 111_319.5)))

    val polygons = Geometry.MultiPolygon(listOf(square, other)).measures()
    assertEquals(2.0, polygons.areaHectares, 0.01)
    assertEquals(800, polygons.perimeterMeters)
    assertEquals(
      GeometryMeasures(areaHectares = 0.0, perimeterMeters = 600),
      Geometry.MultiLineString(listOf(line, line)).measures(),
    )
    assertEquals(
      GeometryMeasures.NONE,
      Geometry.MultiPoint(listOf(Geometry.Point(LatLng(0.0, 36.0)))).measures(),
    )
  }
}
