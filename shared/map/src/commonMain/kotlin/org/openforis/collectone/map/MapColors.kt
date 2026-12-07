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
package org.openforis.collectone.map

import androidx.compose.ui.graphics.Color

/**
 * Static non-theme colors for map chrome, basemap fallback backdrops, and the user-location dot.
 *
 * These colors represent cartographic surfaces independent of the host app's Material 3 light/dark
 * color scheme and are shared across [AppMap], [Basemap], [PreviewMap], and [MapboxStyleSpec].
 */
object MapColors {
  /** Translucent backdrop behind basemap attribution text at the bottom edge of the map. */
  val AttributionBackground = Color.White.copy(alpha = 0.7f)

  /** Dark neutral ink for basemap attribution text on top of [AttributionBackground]. */
  val AttributionText = Color(0xFF333333)

  /** Neutral backdrop when no basemap imagery is active ([Basemap.None]). */
  val NoneBasemapBackground = Color(0xFFE6E6E6)

  /** Warm light backdrop shown while vector/raster street or outdoors tiles load. */
  val LightBasemapBackground = Color(0xFFF2EFE9)

  /** Soft sage backdrop shown while survey streets/outdoors tiles load. */
  val StreetsBasemapBackground = Color(0xFFE3EFE6)

  /** Deep forest backdrop shown while satellite imagery tiles load. */
  val SatelliteBasemapBackground = Color(0xFF142E21)

  /** Light warm sand stroke for terrain contour lines overlaid on satellite imagery. */
  val ContourLineSand = Color(0xFFFFE6C2)

  /** Fill color for the live user-location dot in [PreviewMap] and [MapboxStyleSpec]. */
  val UserLocationBlue = Color(0xFF1A73E8)

  /** Accent blue for the live user-location accuracy halo fill and stroke. */
  val UserLocationHaloBlue = Color(0xFF4285F4)

  /** Halo opacity applied to [UserLocationHaloBlue] in [MapboxStyleSpec.userLocationLayers]. */
  const val USER_LOCATION_HALO_ALPHA = 0.24

  /** White ring drawn around [UserLocationBlue] for contrast over imagery. */
  val UserLocationStroke = Color.White
}
