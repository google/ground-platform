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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.core.geo.GeoCoord
import org.openforis.collectone.core.geo.io.GeoFeature
import org.openforis.collectone.core.geo.io.GeoGeometry
import org.openforis.collectone.core.geo.io.GeoReadResult
import org.openforis.collectone.core.model.EntityPropertyKeys
import org.openforis.collectone.map.GeometryType

class ImportersAndSamplingDomainTest {
  @Test
  fun csvAndDataTableImporter_parseQuotesDelimitersTypesDatesAndKeys() {
    val emptyResult = DataTableImporter.plan("empty.csv", "  \n ")
    assertNull(emptyResult.plan)
    assertTrue(emptyResult.notes.isNotEmpty())

    val headerOnlyResult = DataTableImporter.plan("header.csv", "id,name\n")
    assertNull(headerOnlyResult.plan)
    assertTrue(headerOnlyResult.notes.isNotEmpty())

    val csvText =
      "\uFEFFid;name;code;count;area;active;planted_on\r\n" +
        "1;\"Plot \"\"Alpha\"\"\";007;12;3.5;true;03/04/2025\r\n" +
        "1;\"Plot\nBeta\";008;15;4.25;false;05/06/2025;extra_ragged_cell\r\n"

    val previewDayFirst =
      DataTableImportPreview.of("species.table.csv", csvText, DateOrder.DAY_FIRST)
    val plan = assertNotNull(previewDayFirst.plan)
    assertEquals("species.table", plan.name)
    assertEquals("row_id", plan.keyProperty)
    assertEquals("name", plan.labelProperty)
    assertEquals(listOf("planted_on"), plan.ambiguousDateColumns)
    assertTrue(previewDayFirst.notes.size >= 2)

    val propByName = plan.properties.associateBy { it.name }
    assertEquals(PropertyType.TEXT, propByName.getValue("code").type)
    assertEquals(PropertyType.INTEGER, propByName.getValue("count").type)
    assertEquals(PropertyType.DECIMAL, propByName.getValue("area").type)
    assertEquals(PropertyType.BOOLEAN, propByName.getValue("active").type)
    assertEquals(PropertyType.DATE, propByName.getValue("planted_on").type)
    assertEquals("2025-04-03", plan.rows.first()["planted_on"])
    assertEquals("R-0001", plan.rows.first()["row_id"])

    val previewMonthFirst = previewDayFirst.withDateOrder(DateOrder.MONTH_FIRST)
    assertEquals("2025-03-04", assertNotNull(previewMonthFirst.plan).rows.first()["planted_on"])

    val uniqueIdPlan =
      assertNotNull(DataTableImporter.plan("plots.csv", "id,label\nP1,North\nP2,South").plan)
    assertEquals("id", uniqueIdPlan.keyProperty)
    assertEquals("id", uniqueIdPlan.labelProperty)
  }

  @Test
  fun importDates_supportsIsoSlashDashMonthNamesOrdinalsAndLeapYears() {
    assertEquals(DateOrder.MONTH_FIRST, DateOrder.forRegion("us"))
    assertEquals(DateOrder.MONTH_FIRST, DateOrder.forRegion("PH"))
    assertEquals(DateOrder.DAY_FIRST, DateOrder.forRegion("KE"))
    assertEquals(DateOrder.DAY_FIRST, DateOrder.forRegion(null))

    val unambiguous =
      assertNotNull(
        ImportDates.column(
          listOf(
            "2025-04-03",
            "25/12/2025",
            "3 Sept 2025",
            "April 3rd, 2024",
            "03/04/25",
            "03/04/99",
          ),
          DateOrder.MONTH_FIRST,
        )
      )
    assertFalse(unambiguous.ambiguous)
    assertEquals(
      listOf(
        "2025-04-03",
        "2025-12-25",
        "2025-09-03",
        "2024-04-03",
        "2025-04-03",
        "1999-04-03",
      ),
      unambiguous.isoValues,
    )

    val monthFirst =
      assertNotNull(ImportDates.column(listOf("12/25/2025", "01/02/2025"), DateOrder.DAY_FIRST))
    assertFalse(monthFirst.ambiguous)
    assertEquals(listOf("2025-12-25", "2025-01-02"), monthFirst.isoValues)

    assertNotNull(ImportDates.column(listOf("2024-02-29"), DateOrder.DAY_FIRST))
    assertNull(ImportDates.column(listOf("2025-02-29"), DateOrder.DAY_FIRST))
    assertNull(ImportDates.column(listOf("1.2.25"), DateOrder.DAY_FIRST))
    assertNull(ImportDates.column(listOf("   "), DateOrder.DAY_FIRST))
  }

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
