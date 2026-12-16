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
package org.openforis.collectone.app.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng

/** Plain GeoJSON export and locale-independent formatting. */
class ExportSurveyDataUseCaseTest {
  private val useCase = ExportSurveyDataUseCase()

  private val plots =
    EntityDataset(
      key = "d1",
      kind = DatasetKind.MAP_LAYER,
      id = "plots",
      displayName = "Plots",
      geometryType = GeometryType.POLYGON,
      keyProperty = "id",
      labelProperty = "id",
      linkedFormKey = "f1",
      properties =
        listOf(
          EntityProperty("id", "ID"),
          EntityProperty("commodity", "Commodity"),
          EntityProperty("owner", "Owner"),
        ),
    )

  private fun entity(
    id: String,
    geoId: String = "",
    geometry: Geometry? =
      Geometry.Polygon(
        listOf(listOf(LatLng(-0.4190, 36.9500), LatLng(-0.4190, 36.9520), LatLng(-0.4205, 36.9520)))
      ),
    area: Double = 1.5,
    properties: Map<String, String> = mapOf("commodity" to "cafe", "Owner" to "Josephat Kamau"),
  ) =
    GeospatialEntityItem(
      id = id,
      label = id,
      datasetId = "plots",
      datasetName = "Plots",
      layerId = "plots",
      geoId = geoId,
      geometry = geometry,
      areaHectares = area,
      perimeterMeters = 0,
      colorArgb = 0xFF000000,
      properties = properties,
      submissions = emptyList(),
    )

  @Test
  fun geoJson_includesEveryPropertyButPresentationKeys() {
    val file =
      useCase.geoJson(
        plots,
        listOf(entity("p1", properties = mapOf("Owner" to "A \"B\"", "marker-color" to "#fff"))),
      )
    assertEquals("Plots.geojson", file.fileName)
    assertTrue("\"Owner\":\"A \\\"B\\\"\"" in file.content, file.content)
    assertTrue("marker-color" !in file.content)
  }

  @Test
  fun formatting_isLocaleIndependent() {
    assertEquals("36.950000", ExportSurveyDataUseCase.formatDecimal(36.95, 6))
    assertEquals("-0.415012", ExportSurveyDataUseCase.formatDecimal(-0.4150123, 6))
    assertEquals("0.000000", ExportSurveyDataUseCase.formatDecimal(-0.0000001, 6))
    assertEquals("\"a\\nb\\u0001\"", ExportSurveyDataUseCase.jsonString("a\nb\u0001"))
    assertEquals("a_b.csv", ExportSurveyDataUseCase.fileName("a/b", "csv"))
  }
}
