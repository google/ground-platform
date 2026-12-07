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
package org.openforis.collectone.core.forms.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Shared static accent palette for map overlays, geometry drawing, land-cover choices, status
 * badges, and data-series charts that intentionally remain invariant across light/dark Material 3
 * themes.
 *
 * None of these values duplicate a Material 3 role in [AppLightColorScheme] / [AppDarkColorScheme],
 * [AppFixedColors], or [AppStaticColors]; for the six core Figma categorical colors (`Orange`,
 * `Red`, `Purple`, `Blue`, `Green`, `Yellow`), use [AppStaticColors] directly.
 */
object AppAccentColors {
  // Built-in dark geo map canvas & placeholder basemap surfaces
  val MapCanvasBackground = Color(0xFF10261C)
  val MapParcelLight = Color(0xFF173828)
  val MapParcelLighter = Color(0xFF1C422F)
  val MapParcelDark = Color(0xFF153324)
  val MapStreamCyan = Color(0xFF4FC3F7)
  val MapBorder = Color(0xFF2D5944)
  val MapOverlaySurface = Color(0xFF0A1F16)
  val MapShadow = Color(0xFF091812)

  // Map reticle, saved markers, GPS indicators, and geometry editing accents
  val MapMint = Color(0xFF8BD6B1)
  val MapEmerald = Color(0xFF00E676)
  val MapSavedGreen = Color(0xFF00C853)
  val MapPannedGold = Color(0xFFFFD54F)
  val MapPannedAmber = Color(0xFFFFB300)
  val MapSunAmber = Color(0xFFFFE082)
  val MapGpsHaloBlue = Color(0xFF42A5F5)
  val MapGpsRingBlue = Color(0xFF64B5F6)
  val MapGpsDotBlue = Color(0xFF1E88E5)
  val MapTraceBlue = Color(0xFF29B6F6)
  val MapPolygonGreen = Color(0xFF4CAF50)
  val MapPolygonOutlineGreen = Color(0xFF81C784)
  val MapLastVertexOrange = Color(0xFFFF9100)
  val SkyBlue = Color(0xFF0288D1)

  // Categorical land-cover, risk/status, and data-series accents
  val DeepForestGreen = Color(0xFF1B5E20)
  val ForestGreen = Color(0xFF2E7D32)
  val CanopyGreen = Color(0xFF388E3C)
  val AgroforestryGreen = Color(0xFF689F38)
  val PastureGreen = Color(0xFFAED581)
  val Teal = Color(0xFF00897B)
  val DeepWaterBlue = Color(0xFF0277BD)
  val CobaltBlue = Color(0xFF1565C0)
  val SoftIndigo = Color(0xFF5C6BC0)
  val DeepPurple = Color(0xFF7B1FA2)
  val CroplandYellow = Color(0xFFFBC02D)
  val AmberYellow = Color(0xFFF9A825)
  val HoneyAmber = Color(0xFFFFA000)
  val DegradationOrange = Color(0xFFEF6C00)
  val SettlementOrange = Color(0xFFE64A19)
  val FireOrange = Color(0xFFD84315)
  val CrimsonRed = Color(0xFFC62828)
  val TimberBrown = Color(0xFF8D6E63)

  private const val RGB_MASK = 0xFFFFFF
  private const val HEX_RADIX = 16
  private const val HEX_LENGTH = 6

  /** Formats an opaque [Color] as an uppercase `#RRGGBB` string. */
  fun toHexRgb(color: Color): String =
    "#" + (color.toArgb() and RGB_MASK).toString(HEX_RADIX).uppercase().padStart(HEX_LENGTH, '0')
}
