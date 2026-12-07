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
package org.openforis.collectone.core.forms.ui.geo

import org.openforis.collectone.core.forms.ui.AppAccentColors
import org.openforis.collectone.core.forms.ui.AppFixedColors

/**
 * Fixed dark palette for the built-in geo question maps ([GeoPointInputWidget] and
 * [GeoGeometryDrawingWidget]). The map is always dark, whatever the app theme, so these colors
 * alias static tokens from [AppAccentColors] and [AppFixedColors] rather than the Material color
 * scheme.
 */
internal object GeoMapColors {
  /** Map canvas background. */
  val Background = AppAccentColors.MapCanvasBackground
  /** Field parcels painted on the placeholder basemap. */
  val FieldParcelLight = AppAccentColors.MapParcelLight
  val FieldParcelLighter = AppAccentColors.MapParcelLighter
  val FieldParcelDark = AppAccentColors.MapParcelDark
  /** Stream drawn across the placeholder basemap. */
  val Stream = AppAccentColors.MapStreamCyan

  /** Map frame and overlay chip borders. */
  val Border = AppAccentColors.MapBorder
  /** Background of the status and zoom chips drawn over the map. */
  val OverlaySurface = AppAccentColors.MapOverlaySurface
  /** Reticle while the map follows GPS. */
  val Accent = AppAccentColors.MapMint
  /** Reticle and pending segment while the map is panned away from GPS. */
  val PannedAccent = AppAccentColors.MapPannedGold
  /** Dark outline under the reticle and vertices. */
  val Shadow = AppAccentColors.MapShadow
  /** Reticle center dot while the map follows GPS. */
  val CenterDot = AppAccentColors.MapEmerald
  /** Reticle center dot while the map is panned away from GPS. */
  val PannedCenterDot = AppAccentColors.MapPannedAmber
  /** Status chip text while the map follows GPS. */
  val StatusText = AppFixedColors.primaryFixed
  /** Status chip text while panned or walking. */
  val ActiveStatusText = AppAccentColors.MapSunAmber

  /** Saved geopoint marker and its halo. */
  val SavedPoint = AppAccentColors.MapSavedGreen
  val SavedPointHalo = AppAccentColors.MapEmerald

  /** Collector's live GPS position: accuracy halo, ring and dot. */
  val GpsAccuracyHalo = AppAccentColors.MapGpsHaloBlue
  val GpsAccuracyRing = AppAccentColors.MapGpsRingBlue
  val GpsDot = AppAccentColors.MapGpsDotBlue

  /** Geotrace line and geoshape polygon. */
  val TraceLine = AppAccentColors.MapTraceBlue
  val PolygonFill = AppAccentColors.MapPolygonGreen
  val PolygonOutline = AppAccentColors.MapPolygonOutlineGreen
  /** Vertex markers: the first, the last, and every one in between. */
  val FirstVertex = AppAccentColors.MapSavedGreen
  val LastVertex = AppAccentColors.MapLastVertexOrange
  val Vertex = AppAccentColors.SkyBlue
}
