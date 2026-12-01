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
package org.openforis.collectone.v2.app.domain.model.thumbnail

import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * A single map feature stored in a [SurveyThumbnail] for rendering on top of the offline fallback
 * canvas when a satellite snapshot is unavailable.
 */
data class SurveyThumbnailFeature(
  val id: String,
  val type: GeometryType,
  val vertices: List<LatLng>,
  val colorHex: Long,
)

/**
 * A geographic place label (`mapbox.places` gazetteer or survey area name) rendered on the offline
 * vector fallback map in [SurveyThumbnail].
 */
data class SurveyThumbnailPlaceLabel(val name: String, val position: LatLng)

/**
 * Client-side satellite map thumbnail specification stored alongside a [SurveyPreviewItem].
 *
 * Holds the simplified area of interest boundary rings ([areaParts]), in-bounds map features
 * ([features]), offline fallback place labels ([placeLabels]), and the framed rectangular
 * geographic [bounds], [center], and [zoom]. Online hosts render a satellite image of the framed
 * area (its URL comes from `SurveyMapThumbnailRepository.imageUrl`); offline hosts, and hosts
 * without an imagery provider, render the framed vector overlay inside [bounds].
 */
data class SurveyThumbnail(
  val areaName: String = "",
  val areaParts: List<List<LatLng>> = emptyList(),
  val features: List<SurveyThumbnailFeature> = emptyList(),
  val placeLabels: List<SurveyThumbnailPlaceLabel> = emptyList(),
  val center: LatLng = DEFAULT_CENTER,
  val bounds: LngLatBounds = DEFAULT_BOUNDS,
  val zoom: Double = DEFAULT_ZOOM,
  val tileUrlTemplate: String = DEFAULT_SATELLITE_TILE_URL,
) {
  /** Whether the thumbnail carries an explicit area of interest, area name, or map features. */
  val hasContent: Boolean
    get() = areaParts.isNotEmpty() || features.isNotEmpty() || areaName.isNotBlank()

  companion object {
    /**
     * Mapbox Satellite Streets raster tiles template retained for compatibility with custom tile
     * overrides.
     */
    const val DEFAULT_SATELLITE_TILE_URL: String =
      "https://api.mapbox.com/styles/v1/mapbox/satellite-streets-v12/tiles/256/{z}/{x}/{y}"

    const val DEFAULT_STATIC_WIDTH_PX: Int = 640
    const val DEFAULT_STATIC_HEIGHT_PX: Int = 280
    val DEFAULT_CENTER: LatLng = LatLng(-0.4198, 36.9512)
    val DEFAULT_BOUNDS: LngLatBounds =
      LngLatBounds(west = 36.9442, south = -0.4288, east = 36.9582, north = -0.4108)
    const val DEFAULT_ZOOM: Double = 14.5
  }
}

/** Coordinates of a single 256×256 Web Mercator XYZ raster tile and its normalized `[0, 1]` box. */
data class SurveyThumbnailTileCoord(
  val z: Int,
  val x: Int,
  val y: Int,
  val normLeft: Double,
  val normTop: Double,
  val normRight: Double,
  val normBottom: Double,
) {
  fun resolveUrl(template: String): String =
    template.replace("{z}", z.toString()).replace("{x}", x.toString()).replace("{y}", y.toString())
}
