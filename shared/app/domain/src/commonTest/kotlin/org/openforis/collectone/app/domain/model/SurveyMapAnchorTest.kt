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
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.LatLng

class SurveyMapAnchorTest {
  private val anchor =
    SurveyMapAnchor(center = LatLng(-0.4198, 36.9512), zoom = 15.3, label = "Test Survey")

  @Test
  fun toLatLng_centerOfSurveyIsAnchor() {
    assertEquals(anchor.center, anchor.toLatLng(0.5, 0.5))
  }

  @Test
  fun toLatLng_yGrowsSouthward() {
    assertEquals(true, anchor.toLatLng(0.5, 1.0).latitude < anchor.center.latitude)
    assertEquals(true, anchor.toLatLng(1.0, 0.5).longitude > anchor.center.longitude)
  }

  @Test
  fun toNormalized_roundTripsToLatLng() {
    val point = LatLng(-0.4150, 36.9480)

    val (nx, ny) = anchor.toNormalized(point)
    val back = anchor.toLatLng(nx, ny)

    assertEquals(point.latitude, back.latitude, 1e-9)
    assertEquals(point.longitude, back.longitude, 1e-9)
  }

  @Test
  fun fromSurvey_prefersSurveyAreaOverEntities() {
    val area =
      SurveyArea(
        name = "Test Valley",
        center = LatLng(10.0, 20.0),
        zoom = 14.0,
        parts = emptyList(),
      )
    val survey =
      SurveyPreviewItem(
        id = "s-1",
        title = "T",
        description = "",
        location = "",
        isDownloaded = true,
        thumbnailTheme = MapThumbnailTheme.SAVANNA,
        entityCount = 1,
        surveyArea = area,
      )
    val entity = testEntity("e-1", LatLng(1.0, 2.0))

    val derived = SurveyMapAnchor.fromSurvey(survey, listOf(entity))

    assertEquals(LatLng(10.0, 20.0), derived.center)
    assertEquals(SurveyMapAnchor.DEFAULT_ZOOM, derived.zoom)
    assertEquals("Test Valley", derived.label)
  }

  @Test
  fun fromSurvey_fallsBackToEntityCentroidWhenAreaMissing() {
    val entities = listOf(testEntity("e-1", LatLng(2.0, 4.0)), testEntity("e-2", LatLng(4.0, 8.0)))

    val derived = SurveyMapAnchor.fromSurvey(survey = null, entities = entities)

    assertEquals(LatLng(3.0, 6.0), derived.center)
    assertEquals(SurveyMapAnchor.DEFAULT_ZOOM, derived.zoom)
  }

  @Test
  fun fromSurvey_fallsBackToDefaultWhenEmpty() {
    assertEquals(SurveyMapAnchor.DEFAULT, SurveyMapAnchor.fromSurvey(survey = null))
  }

  private fun testEntity(id: String, position: LatLng): GeospatialEntityItem =
    GeospatialEntityItem(
      id = id,
      label = id,
      datasetId = "ds-1",
      datasetName = "Dataset",
      layerId = "layer-1",
      geoId = id,
      geometry = Geometry.Point(position),
      areaHectares = 0.0,
      perimeterMeters = 0,
      colorArgb = 0xFF000000L,
      properties = emptyMap(),
      submissions = emptyList(),
    )
}
