/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.core.forms.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Material 3 Fixed color roles for a specific contrast mode of the design system. Standard `Light`
 * and `Dark` share [AppStandardFixedColors], whereas `Medium` and `High` contrast modes adjust
 * fixed container and on-fixed tones for elevated legibility.
 */
@Immutable
data class AppFixedColorScheme(
  val primaryFixed: Color,
  val primaryFixedDim: Color,
  val onPrimaryFixed: Color,
  val onPrimaryFixedVariant: Color,
  val secondaryFixed: Color,
  val secondaryFixedDim: Color,
  val onSecondaryFixed: Color,
  val onSecondaryFixedVariant: Color,
  val tertiaryFixed: Color,
  val tertiaryFixedDim: Color,
  val onTertiaryFixed: Color,
  val onTertiaryFixedVariant: Color,
)

/** Material 3 Fixed color roles for the `Light` and `Dark` standard-contrast modes. */
val AppStandardFixedColors =
  AppFixedColorScheme(
    primaryFixed = Color(0xFFB7F1B9),
    primaryFixedDim = Color(0xFF9CD49F),
    onPrimaryFixed = Color(0xFF002108),
    onPrimaryFixedVariant = Color(0xFF1D5128),
    secondaryFixed = Color(0xFFD4E8D1),
    secondaryFixedDim = Color(0xFFB8CCB5),
    onSecondaryFixed = Color(0xFF0F1F11),
    onSecondaryFixedVariant = Color(0xFF3A4B3A),
    tertiaryFixed = Color(0xFFBDEAF3),
    tertiaryFixedDim = Color(0xFFA1CED7),
    onTertiaryFixed = Color(0xFF001F24),
    onTertiaryFixedVariant = Color(0xFF1F4D54),
  )

/** Material 3 Fixed color roles for the `Light Medium Contrast` mode. */
val AppLightMediumContrastFixedColors =
  AppFixedColorScheme(
    primaryFixed = Color(0xFF45784B),
    primaryFixedDim = Color(0xFF2C5F35),
    onPrimaryFixed = Color(0xFFFFFFFF),
    onPrimaryFixedVariant = Color(0xFFFFFFFF),
    secondaryFixed = Color(0xFF5F725F),
    secondaryFixedDim = Color(0xFF485947),
    onSecondaryFixed = Color(0xFFFFFFFF),
    onSecondaryFixedVariant = Color(0xFFFFFFFF),
    tertiaryFixed = Color(0xFF48747B),
    tertiaryFixedDim = Color(0xFF2F5B63),
    onTertiaryFixed = Color(0xFFFFFFFF),
    onTertiaryFixedVariant = Color(0xFFFFFFFF),
  )

/** Material 3 Fixed color roles for the `Light High Contrast` mode. */
val AppLightHighContrastFixedColors =
  AppFixedColorScheme(
    primaryFixed = Color(0xFF20532A),
    primaryFixedDim = Color(0xFF033C16),
    onPrimaryFixed = Color(0xFFFFFFFF),
    onPrimaryFixedVariant = Color(0xFFFFFFFF),
    secondaryFixed = Color(0xFF3C4D3C),
    secondaryFixedDim = Color(0xFF263727),
    onSecondaryFixed = Color(0xFFFFFFFF),
    onSecondaryFixedVariant = Color(0xFFFFFFFF),
    tertiaryFixed = Color(0xFF224F57),
    tertiaryFixedDim = Color(0xFF03383F),
    onTertiaryFixed = Color(0xFFFFFFFF),
    onTertiaryFixedVariant = Color(0xFFFFFFFF),
  )

/** Material 3 Fixed color roles for the `Dark Medium Contrast` mode. */
val AppDarkMediumContrastFixedColors =
  AppFixedColorScheme(
    primaryFixed = Color(0xFFB7F1B9),
    primaryFixedDim = Color(0xFF9CD49F),
    onPrimaryFixed = Color(0xFF001504),
    onPrimaryFixedVariant = Color(0xFF073F19),
    secondaryFixed = Color(0xFFD4E8D1),
    secondaryFixedDim = Color(0xFFB8CCB5),
    onSecondaryFixed = Color(0xFF051407),
    onSecondaryFixedVariant = Color(0xFF293A2A),
    tertiaryFixed = Color(0xFFBDEAF3),
    tertiaryFixedDim = Color(0xFFA1CED7),
    onTertiaryFixed = Color(0xFF001417),
    onTertiaryFixedVariant = Color(0xFF083C43),
  )

/** Material 3 Fixed color roles for the `Dark High Contrast` mode. */
val AppDarkHighContrastFixedColors =
  AppFixedColorScheme(
    primaryFixed = Color(0xFFB7F1B9),
    primaryFixedDim = Color(0xFF9CD49F),
    onPrimaryFixed = Color(0xFF000000),
    onPrimaryFixedVariant = Color(0xFF001504),
    secondaryFixed = Color(0xFFD4E8D1),
    secondaryFixedDim = Color(0xFFB8CCB5),
    onSecondaryFixed = Color(0xFF000000),
    onSecondaryFixedVariant = Color(0xFF051407),
    tertiaryFixed = Color(0xFFBDEAF3),
    tertiaryFixedDim = Color(0xFFA1CED7),
    onTertiaryFixed = Color(0xFF000000),
    onTertiaryFixedVariant = Color(0xFF001417),
  )

/**
 * Material 3 Fixed color roles from the design system specification. Direct properties expose the
 * standard-contrast fixed tokens (identical across `Light` and `Dark`); use [forScheme] or
 * [LocalAppFixedColors] when resolving contrast-adjusted fixed tokens.
 */
object AppFixedColors {
  val primaryFixed = AppStandardFixedColors.primaryFixed
  val primaryFixedDim = AppStandardFixedColors.primaryFixedDim
  val onPrimaryFixed = AppStandardFixedColors.onPrimaryFixed
  val onPrimaryFixedVariant = AppStandardFixedColors.onPrimaryFixedVariant

  val secondaryFixed = AppStandardFixedColors.secondaryFixed
  val secondaryFixedDim = AppStandardFixedColors.secondaryFixedDim
  val onSecondaryFixed = AppStandardFixedColors.onSecondaryFixed
  val onSecondaryFixedVariant = AppStandardFixedColors.onSecondaryFixedVariant

  val tertiaryFixed = AppStandardFixedColors.tertiaryFixed
  val tertiaryFixedDim = AppStandardFixedColors.tertiaryFixedDim
  val onTertiaryFixed = AppStandardFixedColors.onTertiaryFixed
  val onTertiaryFixedVariant = AppStandardFixedColors.onTertiaryFixedVariant

  fun forScheme(
    darkTheme: Boolean = false,
    contrast: AppContrast = AppContrast.STANDARD,
    palette: AppThemePalette = AppThemePalette.COLLECT_ONE,
  ): AppFixedColorScheme =
    when (palette) {
      AppThemePalette.COLLECT_ONE ->
        when (contrast) {
          AppContrast.STANDARD -> AppStandardFixedColors
          AppContrast.MEDIUM ->
            if (darkTheme) AppDarkMediumContrastFixedColors else AppLightMediumContrastFixedColors
          AppContrast.HIGH ->
            if (darkTheme) AppDarkHighContrastFixedColors else AppLightHighContrastFixedColors
        }
      AppThemePalette.GOOGLE_EARTH ->
        when (contrast) {
          AppContrast.STANDARD,
          AppContrast.MEDIUM -> EarthStandardFixedColors
          AppContrast.HIGH -> EarthHighContrastFixedColors
        }
    }
}

/** CompositionLocal providing the active [AppFixedColorScheme] for the current theme/contrast. */
val LocalAppFixedColors = staticCompositionLocalOf { AppStandardFixedColors }

/**
 * Static categorical/semantic accent colors from the design system specification (`Static Colors`),
 * used for map layer pins, choice badges, and status indicators.
 */
object AppStaticColors {
  val Orange = Color(0xFFF37C22)
  val Red = Color(0xFFD13135)
  val Purple = Color(0xFF7A279F)
  val Blue = Color(0xFF2278CF)
  val Green = Color(0xFF3C8D40)
  val Yellow = Color(0xFFF9BF40)

  val palette: List<Pair<String, String>> =
    listOf(
      "Orange" to "#F37C22",
      "Red" to "#D13135",
      "Purple" to "#7A279F",
      "Blue" to "#2278CF",
      "Green" to "#3C8D40",
      "Yellow" to "#F9BF40",
    )

  val hexList: List<String> = palette.map { it.second }
}
