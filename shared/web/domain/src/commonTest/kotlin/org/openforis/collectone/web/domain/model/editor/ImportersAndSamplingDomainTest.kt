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
package org.openforis.collectone.web.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.geo.GeoCoord
import org.openforis.collectone.core.geo.io.GeoFeature
import org.openforis.collectone.core.geo.io.GeoGeometry
import org.openforis.collectone.core.geo.io.GeoReadResult
import org.openforis.collectone.core.model.EntityPropertyKeys
import org.openforis.collectone.map.GeometryType

class ImportersAndSamplingDomainTest {
  @Test
  fun mapLayerImporter_selectsMostSpecificGeometrySanitizesNamesAndCountsSkippedFeatures() {
    assertNull(MapLayerImporter.plan("empty.geojson", GeoReadResult(emptyList())))

    val pt = GeoFeature(GeoGeometry.Point(GeoCoord(36.0, -1.0)), mapOf("id" to "P1"))
    val line =
      GeoFeature(
        GeoGeometry.LineString(listOf(GeoCoord(36.0, -1.0), GeoCoord(36.1, -1.1))),
        mapOf("id" to "L1"),
      )
    val poly1 =
      GeoFeature(
        GeoGeometry.Polygon(
          listOf(GeoCoord(36.0, -1.0), GeoCoord(36.1, -1.0), GeoCoord(36.0, -1.1))
        ),
        mapOf("123 Code" to "A", "geometry" to "g1", "name" to "Parcel A"),
      )
    val poly2 =
      GeoFeature(
        GeoGeometry.Polygon(
          listOf(GeoCoord(36.2, -1.0), GeoCoord(36.3, -1.0), GeoCoord(36.2, -1.1))
        ),
        mapOf("123 Code" to "B", "geometry" to "g2", "name" to "Parcel B"),
      )

    val plan =
      assertNotNull(
        MapLayerImporter.plan("parcels.geojson", GeoReadResult(listOf(pt, line, poly1, poly2)))
      )
    assertEquals("parcels", plan.name)
    assertEquals(GeometryType.POLYGON, plan.geometryType)
    assertEquals(2, plan.skippedFeatures)
    assertEquals("feature_id", plan.keyProperty)
    assertEquals("name", plan.labelProperty)
    assertTrue(plan.properties.any { it.name == "p_123_code" })
    assertTrue(plan.properties.any { it.name == "geometry_" })
    assertEquals("F-0001", plan.rows.first().first["feature_id"])

    val geoJson =
      """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{"id":"U1"},"geometry":{"type":"Point","coordinates":[36.8,-1.2]}}]}"""
    val preview = MapLayerImportPreview.of("points.geojson", geoJson)
    val previewPlan = assertNotNull(preview.plan)
    assertEquals(GeometryType.POINT, previewPlan.geometryType)
    assertEquals("id", previewPlan.keyProperty)
  }

  @Test
  fun mapLayerImporter_propertyNamesAreKeysTheServerAccepts() {
    val attributes =
      listOf("Farmer / Owner", "Größe (ha)", "面积", "123 Code", "geometry", "meta", "", "land_use")

    val names = attributes.map(MapLayerImporter::propertyName)

    assertEquals(
      listOf(
        "farmer___owner",
        "gr__e__ha_",
        "p___",
        "p_123_code",
        "geometry_",
        "meta_",
        "p_",
        "land_use",
      ),
      names,
    )
    assertTrue(names.all(EntityPropertyKeys::isValid))
  }
}
