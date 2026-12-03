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

import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnail
import org.openforis.collectone.app.domain.model.thumbnail.sanitizeThumbnailBounds

/**
 * Builds Mapbox Static Images API URLs (`mapbox/satellite-streets-v12`) for survey thumbnails: the
 * satellite image of a thumbnail's framed bounds with its map features drawn on top.
 */
object MapboxStaticImages {
  /** Mapbox Satellite Streets Static Images endpoint (satellite imagery + native place labels). */
  const val STYLE_BASE_URL: String =
    "https://api.mapbox.com/styles/v1/mapbox/satellite-streets-v12/static"

  const val MAX_IMAGE_PX: Int = 1280
  const val MAX_FEATURE_VERTICES: Int = 24

  /** Conservative ceiling below Mapbox's 8,192-character Static Images URL limit. */
  const val MAX_URL_LENGTH: Int = 7500

  /**
   * Deterministic Mapbox Static Images API URL (`mapbox/satellite-streets-v12`) for [thumbnail].
   *
   * Always frames the viewport using explicit `[west,south,east,north]` bounds (`6` decimals) and
   * never emits the survey area boundary ([SurveyThumbnail.areaParts]) in the GeoJSON overlay. When
   * [SurveyThumbnail.features] has valid map features, greedily encodes an RFC 7946
   * `FeatureCollection` (`Polygon`, `LineString`, and `Point` simplestyle features) while keeping
   * the full URL at or below [MAX_URL_LENGTH]. Omits `geojson(...)` when [SurveyThumbnail.features]
   * has no valid geometries.
   */
  fun url(
    thumbnail: SurveyThumbnail,
    accessToken: String,
    widthPx: Int = SurveyThumbnail.DEFAULT_STATIC_WIDTH_PX,
    heightPx: Int = SurveyThumbnail.DEFAULT_STATIC_HEIGHT_PX,
    highDpi: Boolean = true,
    includeFeatureOverlay: Boolean = true,
  ): String {
    val width = widthPx.coerceIn(1, MAX_IMAGE_PX)
    val height = heightPx.coerceIn(1, MAX_IMAGE_PX)
    val retina = if (highDpi) "@2x" else ""
    val encodedToken = MapboxStaticUrlEncoder.encodeComponent(accessToken.trim())
    val query = "attribution=false&logo=false&access_token=$encodedToken"

    val safeBounds = sanitizeThumbnailBounds(thumbnail.bounds)
    val west = MapboxStaticGeoJson.formatCoord(safeBounds.west, decimals = 6)
    val south = MapboxStaticGeoJson.formatCoord(safeBounds.south, decimals = 6)
    val east = MapboxStaticGeoJson.formatCoord(safeBounds.east, decimals = 6)
    val north = MapboxStaticGeoJson.formatCoord(safeBounds.north, decimals = 6)
    val viewportSuffix = "[$west,$south,$east,$north]/${width}x${height}$retina?$query"

    if (includeFeatureOverlay && thumbnail.features.isNotEmpty()) {
      val geoJsonUrl =
        MapboxStaticUrlEncoder.buildGreedyFeatureCollectionUrl(
          baseUrl = STYLE_BASE_URL,
          viewportSuffix = viewportSuffix,
          features = thumbnail.features,
          bounds = safeBounds,
          maxUrlLength = MAX_URL_LENGTH,
        )
      if (geoJsonUrl != null) {
        return geoJsonUrl
      }
    }

    return "$STYLE_BASE_URL/$viewportSuffix"
  }
}
