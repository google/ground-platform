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
import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.core.forms.ui.geo.GeoMapColors

class AppAccentColorsTest {
  @Test
  fun toHexRgb_formatsUppercaseSixDigitHexWithLeadingZeros() {
    assertEquals("#00E676", AppAccentColors.toHexRgb(AppAccentColors.MapEmerald))
    assertEquals("#0288D1", AppAccentColors.toHexRgb(AppAccentColors.SkyBlue))
    assertEquals("#091812", AppAccentColors.toHexRgb(AppAccentColors.MapShadow))
    assertEquals("#3C8D40", AppAccentColors.toHexRgb(AppStaticColors.Green))
  }

  @Test
  fun geoMapColors_shareDeduplicatedAccentTokens() {
    assertEquals(AppAccentColors.MapEmerald, GeoMapColors.CenterDot)
    assertEquals(AppAccentColors.MapEmerald, GeoMapColors.SavedPointHalo)
    assertEquals(AppAccentColors.MapSavedGreen, GeoMapColors.SavedPoint)
    assertEquals(AppAccentColors.MapSavedGreen, GeoMapColors.FirstVertex)
    assertEquals(AppAccentColors.SkyBlue, GeoMapColors.Vertex)
    assertEquals(AppFixedColors.primaryFixed, GeoMapColors.StatusText)
  }

  @Test
  fun translucentOverlayAlphas_preserveExactArgbBytes() {
    assertEquals(
      0xEB071812.toInt(),
      AppAccentColors.MapNavigationDark.copy(alpha = 0xEB / 255f).toArgb(),
    )
    assertEquals(
      0xEBFFF3E0.toInt(),
      AppAccentColors.MapDraftCream.copy(alpha = 0xEB / 255f).toArgb(),
    )
    assertEquals(0xF50E2219.toInt(), AppAccentColors.MapInk.copy(alpha = 0xF5 / 255f).toArgb())
    assertEquals(0x1A0E2219.toInt(), AppAccentColors.MapInk.copy(alpha = 0x1A / 255f).toArgb())
    assertEquals(0x21FFFFFF, Color.White.copy(alpha = 0x21 / 255f).toArgb())
    assertEquals(0x4766BB6A, AppAccentColors.MapClusterGreen.copy(alpha = 0x47 / 255f).toArgb())
    assertEquals(
      0xD90A1912.toInt(),
      AppAccentColors.MapLabelHaloDark.copy(alpha = 0xD9 / 255f).toArgb(),
    )
    assertEquals(0xCC000000.toInt(), Color.Black.copy(alpha = 0.8f).toArgb())
  }
}
