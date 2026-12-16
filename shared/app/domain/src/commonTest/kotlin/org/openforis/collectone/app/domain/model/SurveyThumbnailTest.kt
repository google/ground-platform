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

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.data.seed.SampleSurveysData
import org.openforis.collectone.app.data.seed.backend.BackendStaticTemplateSurveysData
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.LayerStyle
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.derivation.RuntimeEntityRows
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailGenerator
import org.openforis.collectone.app.domain.model.thumbnail.WebMercatorThumbnailProjection
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng

class SurveyThumbnailTest {
  @Test
  fun seededSurveys_frameDistinctSelectedAoisAndExcludeCrossContinentEntities() {
    val surveys =
      SampleSurveysData.defaultSampleSurveys().filterNot {
        BackendStaticTemplateSurveysData.isTemplateSurvey(it.id)
      }
    assertEquals(8, surveys.size)

    val expectedCentersById =
      mapOf(
        // Arusha, Tanzania
        "00000036-1a1c-5c51-997f-28b67d813aa3" to LatLng(-3.3800, 36.6800),
        // Pará, Brazil
        "00000034-c088-5ab9-8b98-e6bccb3dca71" to LatLng(-3.4600, -62.2100),
        // Ashanti Region, Ghana
        "00000031-ffc6-5c8e-934c-d14ec07533ad" to LatLng(6.6900, -1.6200),
        // Kakamega, Kenya
        "00000032-8d62-5717-8074-f4917e0cd76d" to LatLng(0.2800, 34.7500),
        // Nyeri County, Kenya
        "00000033-6b50-51cd-ac94-baea2ea06d65" to LatLng(-0.4190, 36.9500),
        // Geneva, Switzerland (All Question Types & Validation Showcase)
        "00000038-8f2a-5c1d-a4e0-7b9c3d5e6f01" to LatLng(46.2260, 6.1470),
        // Central Kalimantan, Indonesia (Google Earth sample-plot interpretation)
        "00000037-7e4a-5b2c-9d18-3f8a61c4e902" to LatLng(-2.2136, 113.9213),
        // Mekong Delta, Vietnam
        "00000035-caf4-571e-b907-f506f92666ab" to LatLng(9.8200, 106.3400),
      )

    for (survey in surveys) {
      val thumbnail = survey.thumbnail
      val expectedCenter = expectedCentersById.getValue(survey.id)
      assertTrue(thumbnail.hasContent, "Expected thumbnail content for ${survey.id}")
      assertTrue(thumbnail.areaName.isNotBlank(), "Expected areaName for ${survey.id}")
      assertEquals(1, thumbnail.areaParts.size, "Expected explicit AOI ring for ${survey.id}")
      assertEquals(4, thumbnail.areaParts.first().size)
      assertTrue(thumbnail.placeLabels.isNotEmpty(), "Expected place labels for ${survey.id}")
      assertTrue(
        abs(thumbnail.center.latitude - expectedCenter.latitude) < 0.01,
        "Expected ${survey.id} latitude near ${expectedCenter.latitude}, got ${thumbnail.center.latitude}",
      )
      assertTrue(
        abs(thumbnail.center.longitude - expectedCenter.longitude) < 0.01,
        "Expected ${survey.id} longitude near ${expectedCenter.longitude}, got ${thumbnail.center.longitude}",
      )
      // Bounds stay tightly around the AOI (< 0.25°), never spanning continents to fallback
      // Nyeri entities.
      assertTrue(thumbnail.bounds.east - thumbnail.bounds.west in 0.01..0.25)
      assertTrue(thumbnail.bounds.north - thumbnail.bounds.south in 0.01..0.25)
      assertTrue(thumbnail.features.all { f -> f.vertices.all { v -> v in thumbnail.bounds } })
    }

    val kenya = surveys.first { it.id == "00000033-6b50-51cd-ac94-baea2ea06d65" }
    assertEquals("Othaya Sub-County, Nyeri", kenya.thumbnail.areaName)
    assertTrue(kenya.thumbnail.placeLabels.any { it.name.contains("Othaya", ignoreCase = true) })
    assertEquals(5, kenya.thumbnail.features.size)
    assertTrue(kenya.thumbnail.features.any { it.type == GeometryType.POLYGON })
    assertTrue(kenya.thumbnail.features.any { it.type == GeometryType.LINE_STRING })
    assertTrue(kenya.thumbnail.features.any { it.type == GeometryType.POINT })

    // Every sample survey's entities sit inside its AOI and are framed tightly on its thumbnail.
    val para = surveys.first { it.id == "00000034-c088-5ab9-8b98-e6bccb3dca71" }
    assertEquals("Forest sample plots, Pará", para.thumbnail.areaName)
    assertEquals(5, para.thumbnail.features.size)

    val arusha = surveys.first { it.id == "00000036-1a1c-5c51-997f-28b67d813aa3" }
    assertEquals(3, arusha.thumbnail.features.size)

    val ashanti = surveys.first { it.id == "00000031-ffc6-5c8e-934c-d14ec07533ad" }
    assertEquals(3, ashanti.thumbnail.features.size)

    val kakamega = surveys.first { it.id == "00000032-8d62-5717-8074-f4917e0cd76d" }
    assertEquals(6, kakamega.thumbnail.features.size)

    val kalimantan = surveys.first { it.id == "00000037-7e4a-5b2c-9d18-3f8a61c4e902" }
    assertEquals("Sebangau Peat Dome, Central Kalimantan", kalimantan.thumbnail.areaName)
    assertEquals(5, kalimantan.thumbnail.features.size)
    assertTrue(kalimantan.thumbnail.features.all { it.type == GeometryType.POLYGON })

    // Mekong Delta has 5 in-area mangrove plots/transects/stations, framed tightly around those
    // features with smart feature framing rather than the outer regional AOI rectangle.
    val mekong = surveys.first { it.id == "00000035-caf4-571e-b907-f506f92666ab" }
    assertEquals(5, mekong.thumbnail.features.size)
    assertTrue(mekong.thumbnail.features.any { it.type == GeometryType.POLYGON })
    assertTrue(mekong.thumbnail.features.any { it.type == GeometryType.LINE_STRING })
    assertTrue(mekong.thumbnail.features.any { it.type == GeometryType.POINT })
    val mekongLngSpan = mekong.thumbnail.bounds.east - mekong.thumbnail.bounds.west
    val mekongLatSpan = mekong.thumbnail.bounds.north - mekong.thumbnail.bounds.south
    assertTrue(
      mekongLngSpan in 0.012..0.04 && mekongLatSpan in 0.012..0.04,
      "Expected smart neighborhood framing for Mekong Delta features ($mekongLngSpan × $mekongLatSpan)",
    )
    assertTrue(mekong.thumbnail.zoom >= 13.0)
  }

  @Test
  fun templateSurveys_eachHaveDistinctSelectedAoiAndPopulatedThumbnail() {
    val templateSurveys =
      SampleSurveysData.defaultSampleSurveys().filter {
        BackendStaticTemplateSurveysData.isTemplateSurvey(it.id)
      }
    assertTrue(templateSurveys.isNotEmpty(), "Expected seeded template surveys")

    val distinctCenters = mutableSetOf<LatLng>()
    for (survey in templateSurveys) {
      val area = checkNotNull(survey.surveyArea) { "Expected surveyArea for ${survey.title}" }
      val thumbnail = survey.thumbnail
      assertTrue(thumbnail.hasContent, "Expected thumbnail content for ${survey.title}")
      assertTrue(thumbnail.areaName.isNotBlank(), "Expected areaName for ${survey.title}")
      assertEquals(1, thumbnail.areaParts.size, "Expected explicit AOI ring for ${survey.title}")
      assertEquals(4, thumbnail.areaParts.first().size)
      assertTrue(thumbnail.placeLabels.isNotEmpty(), "Expected place labels for ${survey.title}")
      assertTrue(thumbnail.bounds.east - thumbnail.bounds.west in 0.01..0.25)
      assertTrue(thumbnail.bounds.north - thumbnail.bounds.south in 0.01..0.25)
      assertTrue(
        distinctCenters.add(area.center),
        "Expected distinct AOI center for ${survey.title}, duplicate ${area.center}",
      )
    }
  }

  @Test
  fun fromRuntime_withSurveyAreaWithoutParts_framesInAreaFeaturesOrCenterAtZoom() {
    val centerOnlyArea =
      SurveyArea(
        name = "Kumasi Urban Core",
        parts = emptyList(),
        center = LatLng(6.6900, -1.6200),
        zoom = 13.0,
      )
    val inBoundsEntity =
      GeospatialEntityItem(
        id = "in-bounds",
        label = "Plot A",
        datasetId = "plots",
        datasetName = "Plots",
        typeNoun = "Plot",
        layerId = "layer-plots",
        geoId = "P-1",
        geometry = Geometry.Point(LatLng(6.6910, -1.6190)),
        areaHectares = 0.1,
        perimeterMeters = 40,
        colorArgb = 0xFF2E7D32,
        properties = emptyMap(),
        submissions = emptyList(),
      )
    val outOfBoundsEntity =
      inBoundsEntity.copy(
        id = "out-of-bounds",
        geometry = Geometry.Point(LatLng(-0.4198, 36.9512)),
      )

    val thumbnail =
      SurveyThumbnailGenerator.fromRuntime(
        surveyArea = centerOnlyArea,
        mapLayers = emptyList(),
        entities = listOf(inBoundsEntity, outOfBoundsEntity),
      )

    assertTrue(thumbnail.areaParts.isEmpty())
    assertEquals("Kumasi Urban Core", thumbnail.areaName)
    assertTrue(thumbnail.hasContent)
    assertEquals(LatLng(6.691, -1.619), thumbnail.center)
    assertEquals(listOf("in-bounds"), thumbnail.features.map { it.id })
    val spanLng = thumbnail.bounds.east - thumbnail.bounds.west
    assertTrue(
      spanLng >= SurveyThumbnailGenerator.MIN_FEATURE_FRAME_SPAN_DEG,
      "Expected minimum feature span, got $spanLng",
    )

    val emptyAreaThumb =
      SurveyThumbnailGenerator.fromRuntime(
        surveyArea = centerOnlyArea,
        mapLayers = emptyList(),
        entities = listOf(outOfBoundsEntity),
      )
    assertEquals(LatLng(6.69, -1.62), emptyAreaThumb.center)
    assertEquals(13.0, emptyAreaThumb.zoom)
    assertTrue(emptyAreaThumb.features.isEmpty())
  }

  @Test
  fun fromRuntime_withoutSurveyArea_framesFeaturesOrAnchorFallback() {
    val customEntity =
      GeospatialEntityItem(
        id = "andean-1",
        label = "Watershed Gauge",
        datasetId = "gauges",
        datasetName = "Gauges",
        typeNoun = "Gauge",
        layerId = "layer-gauges",
        geoId = "G-1",
        geometry = Geometry.Point(LatLng(-13.5310, -71.9680)),
        areaHectares = 0.01,
        perimeterMeters = 10,
        colorArgb = 0xFF1565C0,
        properties = emptyMap(),
        submissions = emptyList(),
      )
    val featureFramed =
      SurveyThumbnailGenerator.fromRuntime(
        surveyArea = null,
        mapLayers = emptyList(),
        entities = listOf(customEntity),
      )
    assertTrue(featureFramed.areaParts.isEmpty())
    assertEquals(1, featureFramed.features.size)
    assertTrue(abs(featureFramed.center.latitude - (-13.531)) < 0.005)
    assertTrue(abs(featureFramed.center.longitude - (-71.968)) < 0.005)
    assertTrue(
      featureFramed.bounds.east - featureFramed.bounds.west >=
        SurveyThumbnailGenerator.MIN_FEATURE_FRAME_SPAN_DEG
    )

    val anchorFramed = SurveyThumbnailGenerator.forNewSurvey()
    assertTrue(anchorFramed.areaParts.isEmpty())
    assertTrue(anchorFramed.features.isEmpty())
    assertTrue(abs(anchorFramed.center.latitude - SurveyMapAnchor.DEFAULT.center.latitude) < 0.02)
    assertTrue(abs(anchorFramed.center.longitude - SurveyMapAnchor.DEFAULT.center.longitude) < 0.02)
  }

  @Test
  fun saveDraft_regeneratesAndStoresSurveyThumbnailWithUpdatedAreaAndFeatures() {
    val store = seededStore()
    val surveyRepo = SurveyRepositoryImpl(store)
    val editorRepo = SurveyEditorRepositoryImpl(store)
    val surveyId = "00000033-6b50-51cd-ac94-baea2ea06d65"

    val draft = runNow { editorRepo.getDraft(surveyId) }
    val customArea =
      SurveyArea(
        name = "Custom Conservation Block",
        center = LatLng(-0.4200, 36.9500),
        zoom = 14.0,
        parts =
          listOf(
            listOf(
              LatLng(-0.4150, 36.9450),
              LatLng(-0.4150, 36.9550),
              LatLng(-0.4250, 36.9550),
              LatLng(-0.4250, 36.9450),
            )
          ),
      )
    val mapDataset = draft.datasets.first { it.kind == DatasetKind.MAP_LAYER }
    val newPointLayer = draft.datasets.first { it.id == "washing_stations" }
    val newRow =
      EntityRow(
        key = "station-new",
        values =
          mapOf(
            newPointLayer.keyProperty to "station-new",
            newPointLayer.labelProperty to "New Mill",
          ),
        geometry = listOf(LatLng(-0.4180, 36.9480)),
      )
    val updatedDraft =
      draft.copy(
        details = draft.details.copy(surveyArea = customArea),
        datasets =
          draft.datasets.map { d ->
            if (d.key == newPointLayer.key) {
              d.copy(rows = d.rows + newRow)
            } else {
              d
            }
          },
      )

    runNow { editorRepo.saveDraft(surveyId, updatedDraft) }

    val expectedNewFeatureId = RuntimeEntityRows.entityIdOf(newPointLayer, newRow, surveyId)
    val updatedSurvey = runNow { surveyRepo.getSurveys() }.first { it.id == surveyId }
    assertEquals("Custom Conservation Block", updatedSurvey.thumbnail.areaName)
    assertEquals(1, updatedSurvey.thumbnail.areaParts.size)
    assertEquals(4, updatedSurvey.thumbnail.areaParts.first().size)
    assertTrue(
      updatedSurvey.thumbnail.features.any {
        it.id == expectedNewFeatureId && it.type == GeometryType.POINT
      }
    )
    assertTrue(updatedSurvey.thumbnail.features.any { it.id == mapDataset.rows.first().key })
    assertTrue(
      updatedSurvey.thumbnail.features.all { f ->
        f.vertices.all { v -> v in updatedSurvey.thumbnail.bounds }
      }
    )
  }

  @Test
  fun coveringTiles_computesValidWebMercatorTileGridAndUrls() {
    val kenya =
      SampleSurveysData.defaultSampleSurveys().first {
        it.id == "00000033-6b50-51cd-ac94-baea2ea06d65"
      }
    val tiles =
      WebMercatorThumbnailProjection.coveringTiles(
        bounds = kenya.thumbnail.bounds,
        fallbackZoom = kenya.thumbnail.zoom,
      )
    assertTrue(tiles.isNotEmpty())
    assertTrue(tiles.size <= 9, "Thumbnail should only need a compact tile grid")
    val firstUrl = tiles.first().resolveUrl(kenya.thumbnail.tileUrlTemplate)
    assertTrue(
      firstUrl.startsWith("https://api.mapbox.com/styles/v1/mapbox/satellite-streets-v12/")
    )
    assertTrue(!firstUrl.contains("{z}") && !firstUrl.contains("{x}") && !firstUrl.contains("{y}"))
  }

  @Test
  fun fromDraftAndRuntime_fallsBackToDraftDatasetsWhenRuntimeEntitiesAreEmpty() {
    val plotVertices =
      listOf(
        LatLng(-0.4180, 36.9480),
        LatLng(-0.4180, 36.9490),
        LatLng(-0.4190, 36.9490),
        LatLng(-0.4190, 36.9480),
      )
    val dataset =
      EntityDataset(
        key = "d-plots",
        kind = DatasetKind.MAP_LAYER,
        id = "sample_plots",
        displayName = "Sample plots",
        geometryType = GeometryType.POLYGON,
        keyProperty = "id",
        labelProperty = "label",
        properties = emptyList(),
        style = LayerStyle(colorHex = "#E65100", visibleByDefault = true),
        rows = listOf(EntityRow(key = "plot-1", values = emptyMap(), geometry = plotVertices)),
      )
    val draft =
      SurveyEditorDraft(
        details =
          SurveyDetails(
            surveyId = "draft-survey-1",
            title = "Draft with plots",
            description = "",
            surveyArea =
              SurveyArea(
                name = "Nyeri Block",
                center = LatLng(-0.4185, 36.9485),
                zoom = 14.0,
                parts =
                  listOf(
                    listOf(
                      LatLng(-0.4100, 36.9400),
                      LatLng(-0.4100, 36.9600),
                      LatLng(-0.4300, 36.9600),
                      LatLng(-0.4300, 36.9400),
                    )
                  ),
              ),
          ),
        datasets = listOf(dataset),
        sharing = SharingSettings(ownerEmail = "owner@example.org"),
      )
    val mapLayer =
      MapLayerItem(
        id = "layer-sample_plots",
        label = "Sample plots",
        geometryType = GeometryType.POLYGON,
        isVisible = true,
        colorArgb = 0xFFE65100L,
      )

    val thumbnail =
      SurveyThumbnailGenerator.fromDraftAndRuntime(
        surveyId = "draft-survey-1",
        draft = draft,
        mapLayers = listOf(mapLayer),
        entities = emptyList(),
      )

    assertEquals(1, thumbnail.features.size)
    assertEquals(GeometryType.POLYGON, thumbnail.features.single().type)
  }
}
