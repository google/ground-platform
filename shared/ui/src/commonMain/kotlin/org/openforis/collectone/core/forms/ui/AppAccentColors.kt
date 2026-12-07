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
  val MapInk = Color(0xFF0E2219)
  val MapNavigationDark = Color(0xFF071812)
  val MapLabelHaloDark = Color(0xFF0A1912)
  val MapLabelTextLight = Color(0xFFF5F7F6)

  // Map reticle, saved markers, GPS indicators, and geometry editing accents
  val MapMint = Color(0xFF8BD6B1)
  val MapEmerald = Color(0xFF00E676)
  val MapSavedGreen = Color(0xFF00C853)
  val MapClusterGreen = Color(0xFF66BB6A)
  val MapPannedGold = Color(0xFFFFD54F)
  val MapPannedAmber = Color(0xFFFFB300)
  val MapSunAmber = Color(0xFFFFE082)
  val MapDraftAmber = Color(0xFFFF8F00)
  val MapDraftCream = Color(0xFFFFF3E0)
  val MapDraftInkBrown = Color(0xFF4E2600)
  val MapNavigationCyan = Color(0xFF00E5FF)
  val MapNavigationTextCyan = Color(0xFFE0F7FA)
  val MapPlaceBorderCyan = Color(0xFF80DEEA)
  val MapPlaceCyan = Color(0xFF00ACC1)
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
  val OpticalBlue = Color(0xFF1976D2)
  val CobaltBlue = Color(0xFF1565C0)
  val Indigo = Color(0xFF3949AB)
  val SoftIndigo = Color(0xFF5C6BC0)
  val DeepPurple = Color(0xFF7B1FA2)
  val BlueSlate = Color(0xFF546E7A)
  val CroplandYellow = Color(0xFFFBC02D)
  val AmberYellow = Color(0xFFF9A825)
  val HoneyAmber = Color(0xFFFFA000)
  val WarningAmber = Color(0xFFD97706)
  val DegradationOrange = Color(0xFFEF6C00)
  val SettlementOrange = Color(0xFFE64A19)
  val FireOrange = Color(0xFFD84315)
  val AlertRed = Color(0xFFD32F2F)
  val CrimsonRed = Color(0xFFC62828)
  val TimberBrown = Color(0xFF8D6E63)

  // Lighter dark-theme counterparts for static data-series charts
  val SoftBlue = Color(0xFF90CAF9)
  val SoftTeal = Color(0xFF80CBC4)
  val SoftBlueSlate = Color(0xFFB0BEC5)
  val PeriwinkleIndigo = Color(0xFF9FA8DA)
  val SoftPurple = Color(0xFFCE93D8)

  // Neutral static chrome & contrast inks (QR code, device bezel, marker ink, storage chart)
  val CharcoalInk = Color(0xFF111827)
  val BezelSlate = Color(0xFF374151)
  val BezelNotchInk = Color(0xFF061B12)
  val MarkerDarkInk = Color(0xFF1F1F1F)
  val NeutralGray = Color(0xFF9E9E9E)
  val NeutralGrayLight = Color(0xFFE0E0E0)

  private const val RGB_MASK = 0xFFFFFF
  private const val HEX_RADIX = 16
  private const val HEX_LENGTH = 6

  /** Formats an opaque [Color] as an uppercase `#RRGGBB` string. */
  fun toHexRgb(color: Color): String =
    "#" + (color.toArgb() and RGB_MASK).toString(HEX_RADIX).uppercase().padStart(HEX_LENGTH, '0')
}
