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
package org.openforis.collectone.app.client.places.staticimages

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnail
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailFeature
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailGenerator
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.LngLatBounds

class MapboxStaticImagesTest {
  @Test
  fun url_neverEmitsAoiBoundingBoxAndOmitsGeoJsonWhenFeaturesEmpty() {
    val secondRing =
      listOf(
        LatLng(-3.5100, -62.2600),
        LatLng(-3.5100, -62.2400),
        LatLng(-3.5300, -62.2400),
        LatLng(-3.5300, -62.2600),
      )
    val aoiOnlyThumb =
      SurveyThumbnailGenerator.fromRuntime(
        surveyId = "para-aoi-only",
        surveyArea = SurveyArea(name = "Pará Islands", parts = listOf(denseParaRing(), secondRing)),
        mapLayers = emptyList(),
        entities = emptyList(),
      )
    assertEquals(2, aoiOnlyThumb.areaParts.size)
    assertTrue(aoiOnlyThumb.features.isEmpty())

    val url =
      MapboxStaticImages.url(
        aoiOnlyThumb,
        accessToken = "pk.test_123",
        widthPx = 640,
        heightPx = 280,
        highDpi = true,
      )
    assertFalse(url.contains("/geojson("), "AOI rings must never be rendered in geojson(...)")
    assertFalse(url.contains("/auto/"), "Viewport must use explicit [west,south,east,north]")
    assertTrue(
      url.startsWith("https://api.mapbox.com/styles/v1/mapbox/satellite-streets-v12/static/[")
    )
    assertTrue(url.endsWith("]/640x280@2x?attribution=false&logo=false&access_token=pk.test_123"))
  }

  @Test
  fun url_encodesPolygonLineAndPointFeatureCollectionWithoutAoiOutline() {
    val thumb = buildParaFeatureThumbnail()
    val url =
      MapboxStaticImages.url(
        thumb,
        accessToken = "pk.test_123",
        widthPx = 640,
        heightPx = 280,
        highDpi = true,
      )
    assertTrue(
      url.startsWith(
        "https://api.mapbox.com/styles/v1/mapbox/satellite-streets-v12/static/geojson("
      )
    )
    assertFalse(url.contains("/auto/"))
    assertTrue(url.endsWith("/640x280@2x?attribution=false&logo=false&access_token=pk.test_123"))

    val encodedPayload = url.substringAfter("geojson(").substringBefore(")/[")
    for (rawChar in listOf('{', '}', '[', ']', '"', ':', ',', '#', ' ')) {
      assertFalse(encodedPayload.contains(rawChar), "Expected '$rawChar' to be percent-encoded")
    }
    val decodedJson = decodePercentEncoded(encodedPayload)
    assertTrue(decodedJson.startsWith("""{"type":"FeatureCollection","features":["""))
    assertFalse(decodedJson.contains("-62.3"), "AOI corner must never appear in GeoJSON overlay")
    assertTrue(
      decodedJson.contains(
        """"properties":{"stroke":"#2e7d32","stroke-width":2,"stroke-opacity":0.95,"fill":"#2e7d32","fill-opacity":0.32}"""
      )
    )
    assertTrue(
      decodedJson.contains(
        """"properties":{"stroke":"#0277bd","stroke-width":2.5,"stroke-opacity":0.95},"geometry":{"type":"LineString""""
      )
    )
    assertTrue(
      decodedJson.contains(
        """"properties":{"marker-size":"small","marker-color":"#ef6c00"},"geometry":{"type":"Point","coordinates":[-62.21568,-3.46012]}"""
      )
    )
    assertSimplifiedPolygonAndLinePrecision(decodedJson)
  }

  @Test
  fun url_omitsGeoJsonOverlayWhenIncludeFeatureOverlayIsFalse() {
    val thumb = buildParaFeatureThumbnail()
    val url =
      MapboxStaticImages.url(
        thumb,
        accessToken = "pk.test_123",
        widthPx = 640,
        heightPx = 280,
        highDpi = true,
        includeFeatureOverlay = false,
      )
    assertFalse(url.contains("/geojson("), "Basemap-only URL must omit geojson(...)")
    assertTrue(
      url.startsWith("https://api.mapbox.com/styles/v1/mapbox/satellite-streets-v12/static/[")
    )
    assertTrue(url.endsWith("]/640x280@2x?attribution=false&logo=false&access_token=pk.test_123"))
  }

  private fun buildParaFeatureThumbnail(): SurveyThumbnail {
    val aoiRing =
      listOf(
        LatLng(-3.4000, -62.3000),
        LatLng(-3.4000, -62.1000),
        LatLng(-3.5500, -62.1000),
        LatLng(-3.5500, -62.3000),
      )
    val lineVertices =
      (0 until 32).map { index ->
        LatLng(
          latitude = -3.462000 + index * 0.00025,
          longitude = -62.218000 + index * 0.00031,
        )
      }
    return SurveyThumbnailGenerator.fromOverviewFeatures(
      surveyId = "para-features",
      surveyArea = SurveyArea(name = "Pará Reserve", parts = listOf(aoiRing)),
      features =
        listOf(
          SurveyThumbnailFeature(
            id = "poly-1",
            type = GeometryType.POLYGON,
            vertices = denseParaRing(),
            colorHex = 0xFF2E7D32L,
          ),
          SurveyThumbnailFeature(
            id = "line-1",
            type = GeometryType.LINE_STRING,
            vertices = lineVertices,
            colorHex = 0xFF0277BDL,
          ),
          SurveyThumbnailFeature(
            id = "pt-1",
            type = GeometryType.POINT,
            vertices = listOf(LatLng(-3.46012345, -62.21567891)),
            colorHex = 0xFFEF6C00L,
          ),
        ),
    )
  }

  private fun assertSimplifiedPolygonAndLinePrecision(decodedJson: String) {
    val polyCoordsBlock =
      decodedJson.substringAfter(""""type":"Polygon","coordinates":[[""").substringBefore("]]}")
    val polyPairs = polyCoordsBlock.split("],[").map { it.removePrefix("[").removeSuffix("]") }
    assertTrue(
      polyPairs.size in 4..25,
      "Expected simplified closed polygon <= 25 pairs, got ${polyPairs.size}",
    )
    assertEquals(polyPairs.first(), polyPairs.last(), "Polygon ring must be closed (first == last)")
    for (pair in polyPairs) {
      val parts = pair.split(',')
      assertEquals(2, parts.size)
      for (coord in parts) {
        val decimals = coord.substringAfter('.', missingDelimiterValue = "").length
        assertTrue(decimals <= 5, "Expected <= 5 decimals in '$coord'")
      }
    }

    val lineCoordsBlock =
      decodedJson.substringAfter(""""type":"LineString","coordinates":[""").substringBefore("]}")
    val linePairs = lineCoordsBlock.split("],[").map { it.removePrefix("[").removeSuffix("]") }
    assertTrue(
      linePairs.size in 2..24,
      "Expected simplified line <= 24 vertices, got ${linePairs.size}",
    )
  }

  private fun denseParaRing(): List<LatLng> =
    (0 until 90).map { i ->
      val angle = 2.0 * PI * i / 90.0
      LatLng(
        latitude = -3.46123456 + 0.008 * sin(angle),
        longitude = -62.21456789 + 0.011 * cos(angle),
      )
    }

  @Test
  fun url_greedilyIncludesFeaturesWithinMaxUrlLengthAndSanitizesBounds() {
    val manyFeatures =
      (0 until 40).map { index ->
        val baseLat = -2.0 - index * 0.01
        val baseLng = 35.0 + index * 0.01
        SurveyThumbnailFeature(
          id = "poly-$index",
          type = GeometryType.POLYGON,
          vertices =
            (0 until 30).map { v ->
              val angle = 2.0 * PI * v / 30.0
              LatLng(
                latitude = baseLat + 0.00345 * sin(angle),
                longitude = baseLng + 0.00456 * cos(angle),
              )
            },
          colorHex = 0xFF2E7D32L,
        )
      }
    val hugeThumbnail =
      SurveyThumbnail(
        areaName = "Archipelago",
        features = manyFeatures,
        bounds = LngLatBounds(west = 190.0, south = 89.0, east = -195.0, north = -89.0),
      )

    val greedyUrl = MapboxStaticImages.url(hugeThumbnail, accessToken = "pk.test_123")
    assertTrue(greedyUrl.contains("/geojson("))
    assertTrue(greedyUrl.contains(")/[-180,-85,180,85]/640x280@2x?"))
    assertTrue(
      greedyUrl.length <= MapboxStaticImages.MAX_URL_LENGTH,
      "Expected URL <= ${MapboxStaticImages.MAX_URL_LENGTH}, got ${greedyUrl.length}",
    )
    val decoded = decodePercentEncoded(greedyUrl.substringAfter("geojson(").substringBefore(")/["))
    val includedCount = decoded.split(""""type":"Feature"""").size - 1
    assertTrue(
      includedCount in 2 until manyFeatures.size,
      "Expected greedy subset, got $includedCount",
    )

    // Zero-span bounds with degenerate features omit geojson(...) and expand bounds safely.
    val degenerateBoundsThumb =
      SurveyThumbnail(
        areaParts = emptyList(),
        features =
          listOf(
            SurveyThumbnailFeature(
              id = "degenerate-poly",
              type = GeometryType.POLYGON,
              vertices = listOf(LatLng(-3.38, 36.68), LatLng(-3.38, 36.68)),
              colorHex = 0xFF2E7D32L,
            )
          ),
        bounds = LngLatBounds(west = 36.68, south = -3.38, east = 36.68, north = -3.38),
      )
    val degenerateUrl = MapboxStaticImages.url(degenerateBoundsThumb, accessToken = "pk.test_123")
    assertFalse(degenerateUrl.contains("/geojson("))
    val bboxSegment =
      degenerateUrl.substringAfter("/static/[").substringBefore("]/").split(',').map {
        it.toDouble()
      }
    assertEquals(4, bboxSegment.size)
    assertTrue(bboxSegment[0] < bboxSegment[2], "Expected west < east in $bboxSegment")
    assertTrue(bboxSegment[1] < bboxSegment[3], "Expected south < north in $bboxSegment")
  }

  @Test
  fun url_compactsDensePlotGridIntoMultiPolygonAndExpandsTinyPlots() {
    val gridPlots = buildList {
      for (r in 0 until 20) {
        for (c in 0 until 15) {
          val lat = 4.0 - r * 0.4
          val lng = 34.0 + c * 0.4
          val d = 0.00009 // ~20m x 20m plot
          add(
            SurveyThumbnailFeature(
              id = "plot-$r-$c",
              type = GeometryType.POLYGON,
              vertices =
                listOf(
                  LatLng(lat - d, lng - d),
                  LatLng(lat - d, lng + d),
                  LatLng(lat + d, lng + d),
                  LatLng(lat + d, lng - d),
                ),
              colorHex = 0xFFE65100L,
            )
          )
        }
      }
    }
    val thumbnail =
      SurveyThumbnailGenerator.fromOverviewFeatures(
        surveyId = "grid-survey",
        surveyArea = null,
        features = gridPlots,
      )

    // Even sampling preserves both the first (northernmost) and last (southernmost) grid plots.
    assertEquals(150, thumbnail.features.size)
    assertEquals("plot-0-0", thumbnail.features.first().id)
    assertEquals("plot-19-14", thumbnail.features.last().id)

    val url = MapboxStaticImages.url(thumbnail, accessToken = "pk.test_123")
    assertTrue(url.length <= MapboxStaticImages.MAX_URL_LENGTH)
    val decoded = decodePercentEncoded(url.substringAfter("geojson(").substringBefore(")/["))
    assertTrue(decoded.contains(""""type":"MultiPolygon""""), "Expected MultiPolygon in $decoded")
  }

  private fun decodePercentEncoded(encoded: String): String {
    val out = ArrayList<Byte>(encoded.length)
    var i = 0
    while (i < encoded.length) {
      if (encoded[i] == '%' && i + 2 < encoded.length) {
        out.add(encoded.substring(i + 1, i + 3).toInt(16).toByte())
        i += 3
      } else {
        out.add(encoded[i].code.toByte())
        i++
      }
    }
    return out.toByteArray().decodeToString()
  }
}
