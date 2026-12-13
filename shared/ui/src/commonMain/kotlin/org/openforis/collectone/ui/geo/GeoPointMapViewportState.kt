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
package org.openforis.collectone.ui.geo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import org.openforis.collectone.proto.forms.GeoPoint

/**
 * State passed to an optional host-provided map viewport ([LocalGeoPointMapViewport]) inside
 * [GeoPointInputWidget] so host apps (such as the mobile app and the web console) can render a live
 * Mapbox GL JS basemap synchronized with the question's pan/zoom and GPS state. The host map draws
 * [capturedPoint] too.
 */
data class GeoPointMapViewportState(
  val path: String,
  val panAllowed: Boolean,
  val isPanned: Boolean,
  /** The live GPS fix, or `null` while the device has no location. */
  val liveGpsLatitude: Double?,
  val liveGpsLongitude: Double?,
  val targetLatitude: Double,
  val targetLongitude: Double,
  /** Horizontal accuracy shown on the map, or `null` when unknown. */
  val accuracyMeters: Double?,
  val capturedPoint: GeoPoint?,
  val panOffsetLat: Double,
  val panOffsetLon: Double,
  /** Frozen anchor latitude captured when panning starts so GPS drift won't move the panned map. */
  val pannedAnchorLatitude: Double? = null,
  /**
   * Frozen anchor longitude captured when panning starts so GPS drift won't move the panned map.
   */
  val pannedAnchorLongitude: Double? = null,
  val zoomLevel: Float,
  val onPanDeltaPixels: (dxPx: Float, dyPx: Float, widthPx: Float, heightPx: Float) -> Unit,
  val onZoomDelta: (deltaZoom: Float) -> Unit,
  val onRecenterGps: () -> Unit,
)

/**
 * Optional composition local allowing a host application (such as the mobile app and the web
 * console) to render a live platform basemap inside [GeoPointInputWidget]'s map viewport. When
 * `null`, [GeoPointInputWidget] renders its built-in interactive satellite/topographic Compose
 * `Canvas` basemap.
 */
val LocalGeoPointMapViewport:
  ProvidableCompositionLocal<(@Composable (GeoPointMapViewportState) -> Unit)?> =
  compositionLocalOf {
    null
  }
