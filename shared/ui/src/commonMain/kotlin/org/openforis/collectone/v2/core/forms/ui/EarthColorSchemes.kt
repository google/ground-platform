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

import androidx.compose.foundation.background
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Google Earth (Terrarium Design System `v0.3.6`) `Light` ColorScheme for embedded KML balloon
 * forms:
 * - Primary: `primary` `#0B57D0`, `onPrimary` `#FFFFFF`, `primaryContainer` `#D3E3FD`,
 *   `onPrimaryContainer` `#041E49`, `inversePrimary` `#A8C7FA`
 * - Secondary: `secondary` `#00639B`, `onSecondary` `#FFFFFF`, `secondaryContainer` `#C2E7FF`,
 *   `onSecondaryContainer` `#001D35`
 * - Tertiary: `tertiary` `#146C2E`, `onTertiary` `#FFFFFF`, `tertiaryContainer` `#C4EED0`,
 *   `onTertiaryContainer` `#072711`
 * - Neutral & Surface: `background` `#FFFFFF`, `onBackground` `#1F1F1F`, `surface` `#FFFFFF`,
 *   `onSurface` `#1F1F1F`, `surfaceDim` `#D3DBE5`, `surfaceBright` `#FFFFFF`,
 *   `surfaceContainerLowest` `#FFFFFF`, `surfaceContainerLow` `#F8FAFD`, `surfaceContainer`
 *   `#F0F4F9`, `surfaceContainerHigh` `#E9EEF6`, `surfaceContainerHighest` `#DDE3EA`,
 *   `surfaceVariant` `#E1E3E1`, `onSurfaceVariant` `#444746`, `outline` `#747775`, `outlineVariant`
 *   `#C4C7C5`, `scrim` `#000000`, `inverseSurface` `#303030`, `inverseOnSurface` `#F2F2F2`
 * - Error: `error` `#B3261E`, `onError` `#FFFFFF`, `errorContainer` `#F9DEDC`, `onErrorContainer`
 *   `#410E0B`
 */
val EarthLightColorScheme =
  lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    inversePrimary = Color(0xFFA8C7FA),
    secondary = Color(0xFF00639B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC2E7FF),
    onSecondaryContainer = Color(0xFF001D35),
    tertiary = Color(0xFF146C2E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC4EED0),
    onTertiaryContainer = Color(0xFF072711),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1F1F1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F1F1F),
    surfaceVariant = Color(0xFFE1E3E1),
    onSurfaceVariant = Color(0xFF444746),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF303030),
    inverseOnSurface = Color(0xFFF2F2F2),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = Color(0xFF747775),
    outlineVariant = Color(0xFFC4C7C5),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFD3DBE5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFD),
    surfaceContainer = Color(0xFFF0F4F9),
    surfaceContainerHigh = Color(0xFFE9EEF6),
    surfaceContainerHighest = Color(0xFFDDE3EA),
    primaryFixed = Color(0xFFD3E3FD),
    primaryFixedDim = Color(0xFFA8C7FA),
    onPrimaryFixed = Color(0xFF041E49),
    onPrimaryFixedVariant = Color(0xFF0842A0),
    secondaryFixed = Color(0xFFC2E7FF),
    secondaryFixedDim = Color(0xFF7FCFFF),
    onSecondaryFixed = Color(0xFF001D35),
    onSecondaryFixedVariant = Color(0xFF004A77),
    tertiaryFixed = Color(0xFFC4EED0),
    tertiaryFixedDim = Color(0xFF6DD58C),
    onTertiaryFixed = Color(0xFF072711),
    onTertiaryFixedVariant = Color(0xFF0F5223),
  )

/** Google Earth (Terrarium Design System `v0.3.6`) `Light High Contrast` ColorScheme. */
val EarthLightHighContrastColorScheme =
  lightColorScheme(
    primary = Color(0xFF041E49),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFFD3E3FD),
    secondary = Color(0xFF001D35),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF004A77),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFF072711),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF0F5223),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFE1E3E1),
    onSurfaceVariant = Color(0xFF1F1F1F),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF303030),
    inverseOnSurface = Color(0xFFFFFFFF),
    error = Color(0xFF410E0B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFFFFFF),
    outline = Color(0xFF444746),
    outlineVariant = Color(0xFF444746),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFC4C7C5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4F9),
    surfaceContainer = Color(0xFFE9EEF6),
    surfaceContainerHigh = Color(0xFFDDE3EA),
    surfaceContainerHighest = Color(0xFFD3DBE5),
    primaryFixed = Color(0xFF0842A0),
    primaryFixedDim = Color(0xFF041E49),
    onPrimaryFixed = Color(0xFFFFFFFF),
    onPrimaryFixedVariant = Color(0xFFFFFFFF),
    secondaryFixed = Color(0xFF004A77),
    secondaryFixedDim = Color(0xFF001D35),
    onSecondaryFixed = Color(0xFFFFFFFF),
    onSecondaryFixedVariant = Color(0xFFFFFFFF),
    tertiaryFixed = Color(0xFF0F5223),
    tertiaryFixedDim = Color(0xFF072711),
    onTertiaryFixed = Color(0xFFFFFFFF),
    onTertiaryFixedVariant = Color(0xFFFFFFFF),
  )

/**
 * Google Earth (Terrarium Design System `v0.3.6`) `Dark` ColorScheme for embedded KML balloon
 * forms:
 * - Primary: `primary` `#A8C7FA`, `onPrimary` `#062E6F`, `primaryContainer` `#0842A0`,
 *   `onPrimaryContainer` `#D3E3FD`, `inversePrimary` `#0B57D0`
 * - Secondary: `secondary` `#7FCFFF`, `onSecondary` `#003355`, `secondaryContainer` `#004A77`,
 *   `onSecondaryContainer` `#C2E7FF`
 * - Tertiary: `tertiary` `#6DD58C`, `onTertiary` `#0A3818`, `tertiaryContainer` `#0F5223`,
 *   `onTertiaryContainer` `#C4EED0`
 * - Neutral & Surface: `background` `#131314`, `onBackground` `#E3E3E3`, `surface` `#131314`,
 *   `onSurface` `#E3E3E3`, `surfaceDim` `#131314`, `surfaceBright` `#37393B`,
 *   `surfaceContainerLowest` `#0E0E0E`, `surfaceContainerLow` `#1B1B1B`, `surfaceContainer`
 *   `#1E1F20`, `surfaceContainerHigh` `#282A2C`, `surfaceContainerHighest` `#333537`,
 *   `surfaceVariant` `#444746`, `onSurfaceVariant` `#C4C7C5`, `outline` `#8E918F`, `outlineVariant`
 *   `#444746`, `scrim` `#000000`, `inverseSurface` `#E3E3E3`, `inverseOnSurface` `#303030`
 * - Error: `error` `#F2B8B5`, `onError` `#601410`, `errorContainer` `#8C1D18`, `onErrorContainer`
 *   `#F9DEDC`
 */
val EarthDarkColorScheme =
  darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    inversePrimary = Color(0xFF0B57D0),
    secondary = Color(0xFF7FCFFF),
    onSecondary = Color(0xFF003355),
    secondaryContainer = Color(0xFF004A77),
    onSecondaryContainer = Color(0xFFC2E7FF),
    tertiary = Color(0xFF6DD58C),
    onTertiary = Color(0xFF0A3818),
    tertiaryContainer = Color(0xFF0F5223),
    onTertiaryContainer = Color(0xFFC4EED0),
    background = Color(0xFF131314),
    onBackground = Color(0xFFE3E3E3),
    surface = Color(0xFF131314),
    onSurface = Color(0xFFE3E3E3),
    surfaceVariant = Color(0xFF444746),
    onSurfaceVariant = Color(0xFFC4C7C5),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFE3E3E3),
    inverseOnSurface = Color(0xFF303030),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    outline = Color(0xFF8E918F),
    outlineVariant = Color(0xFF444746),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF37393B),
    surfaceDim = Color(0xFF131314),
    surfaceContainerLowest = Color(0xFF0E0E0E),
    surfaceContainerLow = Color(0xFF1B1B1B),
    surfaceContainer = Color(0xFF1E1F20),
    surfaceContainerHigh = Color(0xFF282A2C),
    surfaceContainerHighest = Color(0xFF333537),
    primaryFixed = Color(0xFFD3E3FD),
    primaryFixedDim = Color(0xFFA8C7FA),
    onPrimaryFixed = Color(0xFF041E49),
    onPrimaryFixedVariant = Color(0xFF0842A0),
    secondaryFixed = Color(0xFFC2E7FF),
    secondaryFixedDim = Color(0xFF7FCFFF),
    onSecondaryFixed = Color(0xFF001D35),
    onSecondaryFixedVariant = Color(0xFF004A77),
    tertiaryFixed = Color(0xFFC4EED0),
    tertiaryFixedDim = Color(0xFF6DD58C),
    onTertiaryFixed = Color(0xFF072711),
    onTertiaryFixedVariant = Color(0xFF0F5223),
  )

/** Google Earth (Terrarium Design System `v0.3.6`) `Dark High Contrast` ColorScheme. */
val EarthDarkHighContrastColorScheme =
  darkColorScheme(
    primary = Color(0xFFECF3FE),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFFA8C7FA),
    onPrimaryContainer = Color(0xFF000000),
    inversePrimary = Color(0xFF0842A0),
    secondary = Color(0xFFE5F4FF),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF7FCFFF),
    onSecondaryContainer = Color(0xFF000000),
    tertiary = Color(0xFFE7F8ED),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF6DD58C),
    onTertiaryContainer = Color(0xFF000000),
    background = Color(0xFF131314),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF131314),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF444746),
    onSurfaceVariant = Color(0xFFF2F2F2),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFE3E3E3),
    inverseOnSurface = Color(0xFF000000),
    error = Color(0xFFFCEEEE),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFFF2B8B5),
    onErrorContainer = Color(0xFF000000),
    outline = Color(0xFFC4C7C5),
    outlineVariant = Color(0xFFC4C7C5),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF444746),
    surfaceDim = Color(0xFF131314),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF1E1F20),
    surfaceContainer = Color(0xFF282A2C),
    surfaceContainerHigh = Color(0xFF333537),
    surfaceContainerHighest = Color(0xFF37393B),
    primaryFixed = Color(0xFF0842A0),
    primaryFixedDim = Color(0xFF041E49),
    onPrimaryFixed = Color(0xFFFFFFFF),
    onPrimaryFixedVariant = Color(0xFFFFFFFF),
    secondaryFixed = Color(0xFF004A77),
    secondaryFixedDim = Color(0xFF001D35),
    onSecondaryFixed = Color(0xFFFFFFFF),
    onSecondaryFixedVariant = Color(0xFFFFFFFF),
    tertiaryFixed = Color(0xFF0F5223),
    tertiaryFixedDim = Color(0xFF072711),
    onTertiaryFixed = Color(0xFFFFFFFF),
    onTertiaryFixedVariant = Color(0xFFFFFFFF),
  )

/** Returns the Google Earth (Terrarium) [ColorScheme] for the given [darkTheme] and [contrast]. */
fun earthColorScheme(
  darkTheme: Boolean = false,
  contrast: AppContrast = AppContrast.STANDARD,
): ColorScheme =
  when (contrast) {
    AppContrast.STANDARD,
    AppContrast.MEDIUM -> if (darkTheme) EarthDarkColorScheme else EarthLightColorScheme
    AppContrast.HIGH ->
      if (darkTheme) EarthDarkHighContrastColorScheme else EarthLightHighContrastColorScheme
  }

/** Google Earth (Terrarium Design System `v0.3.6`) standard-contrast Fixed color roles. */
val EarthStandardFixedColors =
  AppFixedColorScheme(
    primaryFixed = Color(0xFFD3E3FD),
    primaryFixedDim = Color(0xFFA8C7FA),
    onPrimaryFixed = Color(0xFF041E49),
    onPrimaryFixedVariant = Color(0xFF0842A0),
    secondaryFixed = Color(0xFFC2E7FF),
    secondaryFixedDim = Color(0xFF7FCFFF),
    onSecondaryFixed = Color(0xFF001D35),
    onSecondaryFixedVariant = Color(0xFF004A77),
    tertiaryFixed = Color(0xFFC4EED0),
    tertiaryFixedDim = Color(0xFF6DD58C),
    onTertiaryFixed = Color(0xFF072711),
    onTertiaryFixedVariant = Color(0xFF0F5223),
  )

/** Google Earth (Terrarium Design System `v0.3.6`) high-contrast Fixed color roles. */
val EarthHighContrastFixedColors =
  AppFixedColorScheme(
    primaryFixed = Color(0xFF0842A0),
    primaryFixedDim = Color(0xFF041E49),
    onPrimaryFixed = Color(0xFFFFFFFF),
    onPrimaryFixedVariant = Color(0xFFFFFFFF),
    secondaryFixed = Color(0xFF004A77),
    secondaryFixedDim = Color(0xFF001D35),
    onSecondaryFixed = Color(0xFFFFFFFF),
    onSecondaryFixedVariant = Color(0xFFFFFFFF),
    tertiaryFixed = Color(0xFF0F5223),
    tertiaryFixedDim = Color(0xFF072711),
    onTertiaryFixed = Color(0xFFFFFFFF),
    onTertiaryFixedVariant = Color(0xFFFFFFFF),
  )
