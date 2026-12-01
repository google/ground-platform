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
 * Figma `Shadow` token (`#000000`, `VariableID:12230:23124`), shared across all six design system
 * theme and contrast modes.
 */
val AppShadowColor = Color(0xFF000000)

/**
 * Complete Material 3 `Light` ColorScheme using the exact tokens from the Figma design system:
 * - Primary: `primary` `#36693E`, `onPrimary` `#FFFFFF`, `primaryContainer` `#B7F1B9`,
 *   `onPrimaryContainer` `#1D5128`, `inversePrimary` `#9CD49F`, `surfaceTint` `#36693E`
 * - Secondary: `secondary` `#516351`, `onSecondary` `#FFFFFF`, `secondaryContainer` `#D4E8D1`,
 *   `onSecondaryContainer` `#3A4B3A`
 * - Tertiary: `tertiary` `#39656C`, `onTertiary` `#FFFFFF`, `tertiaryContainer` `#BDEAF3`,
 *   `onTertiaryContainer` `#1F4D54`
 * - Neutral & Neutral Variant: `background` `#F7FBF2`, `onBackground` `#181D18`, `surface`
 *   `#F7FBF2`, `onSurface` `#181D18`, `surfaceDim` `#D7DBD3`, `surfaceBright` `#F7FBF2`,
 *   `surfaceContainerLowest` `#FFFFFF`, `surfaceContainerLow` `#F1F5EC`, `surfaceContainer`
 *   `#EBEFE7`, `surfaceContainerHigh` `#E5E9E1`, `surfaceContainerHighest` `#E0E4DB`,
 *   `surfaceVariant` `#DDE5D9`, `onSurfaceVariant` `#424940`, `outline` `#727970`, `outlineVariant`
 *   `#C1C9BE`, `scrim` `#000000`, `inverseSurface` `#2D322C`, `inverseOnSurface` `#EEF2E9`
 * - Error: `error` `#BA1A1A`, `onError` `#FFFFFF`, `errorContainer` `#FFDAD6`, `onErrorContainer`
 *   `#93000A`
 * - Fixed: `primaryFixed` `#B7F1B9`, `primaryFixedDim` `#9CD49F`, `onPrimaryFixed` `#002108`,
 *   `onPrimaryFixedVariant` `#1D5128`, `secondaryFixed` `#D4E8D1`, `secondaryFixedDim` `#B8CCB5`,
 *   `onSecondaryFixed` `#0F1F11`, `onSecondaryFixedVariant` `#3A4B3A`, `tertiaryFixed` `#BDEAF3`,
 *   `tertiaryFixedDim` `#A1CED7`, `onTertiaryFixed` `#001F24`, `onTertiaryFixedVariant` `#1F4D54`
 */
val AppLightColorScheme =
  lightColorScheme(
    primary = Color(0xFF36693E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB7F1B9),
    onPrimaryContainer = Color(0xFF1D5128),
    inversePrimary = Color(0xFF9CD49F),
    secondary = Color(0xFF516351),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E8D1),
    onSecondaryContainer = Color(0xFF3A4B3A),
    tertiary = Color(0xFF39656C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBDEAF3),
    onTertiaryContainer = Color(0xFF1F4D54),
    background = Color(0xFFF7FBF2),
    onBackground = Color(0xFF181D18),
    surface = Color(0xFFF7FBF2),
    onSurface = Color(0xFF181D18),
    surfaceVariant = Color(0xFFDDE5D9),
    onSurfaceVariant = Color(0xFF424940),
    surfaceTint = Color(0xFF36693E),
    inverseSurface = Color(0xFF2D322C),
    inverseOnSurface = Color(0xFFEEF2E9),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    outline = Color(0xFF727970),
    outlineVariant = Color(0xFFC1C9BE),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF7FBF2),
    surfaceDim = Color(0xFFD7DBD3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5EC),
    surfaceContainer = Color(0xFFEBEFE7),
    surfaceContainerHigh = Color(0xFFE5E9E1),
    surfaceContainerHighest = Color(0xFFE0E4DB),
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

/**
 * Complete Material 3 `Light Medium Contrast` ColorScheme using the exact tokens from the Figma
 * design system:
 * - Primary: `primary` `#073F19`, `onPrimary` `#FFFFFF`, `primaryContainer` `#45784B`,
 *   `onPrimaryContainer` `#FFFFFF`, `inversePrimary` `#9CD49F`, `surfaceTint` `#36693E`
 * - Secondary: `secondary` `#293A2A`, `onSecondary` `#FFFFFF`, `secondaryContainer` `#5F725F`,
 *   `onSecondaryContainer` `#FFFFFF`
 * - Tertiary: `tertiary` `#083C43`, `onTertiary` `#FFFFFF`, `tertiaryContainer` `#48747B`,
 *   `onTertiaryContainer` `#FFFFFF`
 * - Neutral & Neutral Variant: `background` `#F7FBF2`, `onBackground` `#181D18`, `surface`
 *   `#F7FBF2`, `onSurface` `#0E120E`, `surfaceDim` `#C3C8C0`, `surfaceBright` `#F7FBF2`,
 *   `surfaceContainerLowest` `#FFFFFF`, `surfaceContainerLow` `#F1F5EC`, `surfaceContainer`
 *   `#E5E9E1`, `surfaceContainerHigh` `#DADED6`, `surfaceContainerHighest` `#CFD3CB`,
 *   `surfaceVariant` `#DDE5D9`, `onSurfaceVariant` `#313830`, `outline` `#4D544C`, `outlineVariant`
 *   `#686F66`, `scrim` `#000000`, `inverseSurface` `#2D322C`, `inverseOnSurface` `#EEF2E9`
 * - Error: `error` `#740006`, `onError` `#FFFFFF`, `errorContainer` `#CF2C27`, `onErrorContainer`
 *   `#FFFFFF`
 * - Fixed: `primaryFixed` `#45784B`, `primaryFixedDim` `#2C5F35`, `onPrimaryFixed` `#FFFFFF`,
 *   `onPrimaryFixedVariant` `#FFFFFF`, `secondaryFixed` `#5F725F`, `secondaryFixedDim` `#485947`,
 *   `onSecondaryFixed` `#FFFFFF`, `onSecondaryFixedVariant` `#FFFFFF`, `tertiaryFixed` `#48747B`,
 *   `tertiaryFixedDim` `#2F5B63`, `onTertiaryFixed` `#FFFFFF`, `onTertiaryFixedVariant` `#FFFFFF`
 */
val AppLightMediumContrastColorScheme =
  lightColorScheme(
    primary = Color(0xFF073F19),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF45784B),
    onPrimaryContainer = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFF9CD49F),
    secondary = Color(0xFF293A2A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF5F725F),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFF083C43),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF48747B),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFFF7FBF2),
    onBackground = Color(0xFF181D18),
    surface = Color(0xFFF7FBF2),
    onSurface = Color(0xFF0E120E),
    surfaceVariant = Color(0xFFDDE5D9),
    onSurfaceVariant = Color(0xFF313830),
    surfaceTint = Color(0xFF36693E),
    inverseSurface = Color(0xFF2D322C),
    inverseOnSurface = Color(0xFFEEF2E9),
    error = Color(0xFF740006),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFCF2C27),
    onErrorContainer = Color(0xFFFFFFFF),
    outline = Color(0xFF4D544C),
    outlineVariant = Color(0xFF686F66),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF7FBF2),
    surfaceDim = Color(0xFFC3C8C0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5EC),
    surfaceContainer = Color(0xFFE5E9E1),
    surfaceContainerHigh = Color(0xFFDADED6),
    surfaceContainerHighest = Color(0xFFCFD3CB),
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

/**
 * Complete Material 3 `Light High Contrast` ColorScheme using the exact tokens from the Figma
 * design system:
 * - Primary: `primary` `#003411`, `onPrimary` `#FFFFFF`, `primaryContainer` `#20532A`,
 *   `onPrimaryContainer` `#FFFFFF`, `inversePrimary` `#9CD49F`, `surfaceTint` `#36693E`
 * - Secondary: `secondary` `#203021`, `onSecondary` `#FFFFFF`, `secondaryContainer` `#3C4D3C`,
 *   `onSecondaryContainer` `#FFFFFF`
 * - Tertiary: `tertiary` `#003138`, `onTertiary` `#FFFFFF`, `tertiaryContainer` `#224F57`,
 *   `onTertiaryContainer` `#FFFFFF`
 * - Neutral & Neutral Variant: `background` `#F7FBF2`, `onBackground` `#181D18`, `surface`
 *   `#F7FBF2`, `onSurface` `#000000`, `surfaceDim` `#B6BAB2`, `surfaceBright` `#F7FBF2`,
 *   `surfaceContainerLowest` `#FFFFFF`, `surfaceContainerLow` `#EEF2E9`, `surfaceContainer`
 *   `#E0E4DB`, `surfaceContainerHigh` `#D1D6CD`, `surfaceContainerHighest` `#C3C8C0`,
 *   `surfaceVariant` `#DDE5D9`, `onSurfaceVariant` `#000000`, `outline` `#272E27`, `outlineVariant`
 *   `#444B43`, `scrim` `#000000`, `inverseSurface` `#2D322C`, `inverseOnSurface` `#FFFFFF`
 * - Error: `error` `#600004`, `onError` `#FFFFFF`, `errorContainer` `#98000A`, `onErrorContainer`
 *   `#FFFFFF`
 * - Fixed: `primaryFixed` `#20532A`, `primaryFixedDim` `#033C16`, `onPrimaryFixed` `#FFFFFF`,
 *   `onPrimaryFixedVariant` `#FFFFFF`, `secondaryFixed` `#3C4D3C`, `secondaryFixedDim` `#263727`,
 *   `onSecondaryFixed` `#FFFFFF`, `onSecondaryFixedVariant` `#FFFFFF`, `tertiaryFixed` `#224F57`,
 *   `tertiaryFixedDim` `#03383F`, `onTertiaryFixed` `#FFFFFF`, `onTertiaryFixedVariant` `#FFFFFF`
 */
val AppLightHighContrastColorScheme =
  lightColorScheme(
    primary = Color(0xFF003411),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF20532A),
    onPrimaryContainer = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFF9CD49F),
    secondary = Color(0xFF203021),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF3C4D3C),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFF003138),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF224F57),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFFF7FBF2),
    onBackground = Color(0xFF181D18),
    surface = Color(0xFFF7FBF2),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFDDE5D9),
    onSurfaceVariant = Color(0xFF000000),
    surfaceTint = Color(0xFF36693E),
    inverseSurface = Color(0xFF2D322C),
    inverseOnSurface = Color(0xFFFFFFFF),
    error = Color(0xFF600004),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF98000A),
    onErrorContainer = Color(0xFFFFFFFF),
    outline = Color(0xFF272E27),
    outlineVariant = Color(0xFF444B43),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF7FBF2),
    surfaceDim = Color(0xFFB6BAB2),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF2E9),
    surfaceContainer = Color(0xFFE0E4DB),
    surfaceContainerHigh = Color(0xFFD1D6CD),
    surfaceContainerHighest = Color(0xFFC3C8C0),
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

/**
 * Complete Material 3 `Dark` ColorScheme using the exact tokens from the Figma design system:
 * - Primary: `primary` `#9CD49F`, `onPrimary` `#003914`, `primaryContainer` `#1D5128`,
 *   `onPrimaryContainer` `#B7F1B9`, `inversePrimary` `#36693E`, `surfaceTint` `#9CD49F`
 * - Secondary: `secondary` `#B8CCB5`, `onSecondary` `#243425`, `secondaryContainer` `#3A4B3A`,
 *   `onSecondaryContainer` `#D4E8D1`
 * - Tertiary: `tertiary` `#A1CED7`, `onTertiary` `#00363D`, `tertiaryContainer` `#1F4D54`,
 *   `onTertiaryContainer` `#BDEAF3`
 * - Neutral & Neutral Variant: `background` `#101510`, `onBackground` `#E0E4DB`, `surface`
 *   `#101510`, `onSurface` `#E0E4DB`, `surfaceDim` `#101510`, `surfaceBright` `#363A35`,
 *   `surfaceContainerLowest` `#0B0F0B`, `surfaceContainerLow` `#181D18`, `surfaceContainer`
 *   `#1C211C`, `surfaceContainerHigh` `#272B26`, `surfaceContainerHighest` `#313630`,
 *   `surfaceVariant` `#424940`, `onSurfaceVariant` `#C1C9BE`, `outline` `#8B9389`, `outlineVariant`
 *   `#424940`, `scrim` `#000000`, `inverseSurface` `#E0E4DB`, `inverseOnSurface` `#2D322C`
 * - Error: `error` `#FFB4AB`, `onError` `#690005`, `errorContainer` `#93000A`, `onErrorContainer`
 *   `#FFDAD6`
 * - Fixed: `primaryFixed` `#B7F1B9`, `primaryFixedDim` `#9CD49F`, `onPrimaryFixed` `#002108`,
 *   `onPrimaryFixedVariant` `#1D5128`, `secondaryFixed` `#D4E8D1`, `secondaryFixedDim` `#B8CCB5`,
 *   `onSecondaryFixed` `#0F1F11`, `onSecondaryFixedVariant` `#3A4B3A`, `tertiaryFixed` `#BDEAF3`,
 *   `tertiaryFixedDim` `#A1CED7`, `onTertiaryFixed` `#001F24`, `onTertiaryFixedVariant` `#1F4D54`
 */
val AppDarkColorScheme =
  darkColorScheme(
    primary = Color(0xFF9CD49F),
    onPrimary = Color(0xFF003914),
    primaryContainer = Color(0xFF1D5128),
    onPrimaryContainer = Color(0xFFB7F1B9),
    inversePrimary = Color(0xFF36693E),
    secondary = Color(0xFFB8CCB5),
    onSecondary = Color(0xFF243425),
    secondaryContainer = Color(0xFF3A4B3A),
    onSecondaryContainer = Color(0xFFD4E8D1),
    tertiary = Color(0xFFA1CED7),
    onTertiary = Color(0xFF00363D),
    tertiaryContainer = Color(0xFF1F4D54),
    onTertiaryContainer = Color(0xFFBDEAF3),
    background = Color(0xFF101510),
    onBackground = Color(0xFFE0E4DB),
    surface = Color(0xFF101510),
    onSurface = Color(0xFFE0E4DB),
    surfaceVariant = Color(0xFF424940),
    onSurfaceVariant = Color(0xFFC1C9BE),
    surfaceTint = Color(0xFF9CD49F),
    inverseSurface = Color(0xFFE0E4DB),
    inverseOnSurface = Color(0xFF2D322C),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8B9389),
    outlineVariant = Color(0xFF424940),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF363A35),
    surfaceDim = Color(0xFF101510),
    surfaceContainerLowest = Color(0xFF0B0F0B),
    surfaceContainerLow = Color(0xFF181D18),
    surfaceContainer = Color(0xFF1C211C),
    surfaceContainerHigh = Color(0xFF272B26),
    surfaceContainerHighest = Color(0xFF313630),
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

/**
 * Complete Material 3 `Dark Medium Contrast` ColorScheme using the exact tokens from the Figma
 * design system:
 * - Primary: `primary` `#B1EAB4`, `onPrimary` `#002D0E`, `primaryContainer` `#689D6D`,
 *   `onPrimaryContainer` `#000000`, `inversePrimary` `#1E5229`, `surfaceTint` `#9CD49F`
 * - Secondary: `secondary` `#CEE2CB`, `onSecondary` `#19291A`, `secondaryContainer` `#839681`,
 *   `onSecondaryContainer` `#000000`
 * - Tertiary: `tertiary` `#B7E4ED`, `onTertiary` `#002A30`, `tertiaryContainer` `#6C98A0`,
 *   `onTertiaryContainer` `#000000`
 * - Neutral & Neutral Variant: `background` `#101510`, `onBackground` `#E0E4DB`, `surface`
 *   `#101510`, `onSurface` `#FFFFFF`, `surfaceDim` `#101510`, `surfaceBright` `#414640`,
 *   `surfaceContainerLowest` `#050805`, `surfaceContainerLow` `#1A1F1A`, `surfaceContainer`
 *   `#242924`, `surfaceContainerHigh` `#2F342E`, `surfaceContainerHighest` `#3A3F39`,
 *   `surfaceVariant` `#424940`, `onSurfaceVariant` `#D7DED3`, `outline` `#ADB4AA`, `outlineVariant`
 *   `#8B9289`, `scrim` `#000000`, `inverseSurface` `#E0E4DB`, `inverseOnSurface` `#272B26`
 * - Error: `error` `#FFD2CC`, `onError` `#540003`, `errorContainer` `#FF5449`, `onErrorContainer`
 *   `#000000`
 * - Fixed: `primaryFixed` `#B7F1B9`, `primaryFixedDim` `#9CD49F`, `onPrimaryFixed` `#001504`,
 *   `onPrimaryFixedVariant` `#073F19`, `secondaryFixed` `#D4E8D1`, `secondaryFixedDim` `#B8CCB5`,
 *   `onSecondaryFixed` `#051407`, `onSecondaryFixedVariant` `#293A2A`, `tertiaryFixed` `#BDEAF3`,
 *   `tertiaryFixedDim` `#A1CED7`, `onTertiaryFixed` `#001417`, `onTertiaryFixedVariant` `#083C43`
 */
val AppDarkMediumContrastColorScheme =
  darkColorScheme(
    primary = Color(0xFFB1EAB4),
    onPrimary = Color(0xFF002D0E),
    primaryContainer = Color(0xFF689D6D),
    onPrimaryContainer = Color(0xFF000000),
    inversePrimary = Color(0xFF1E5229),
    secondary = Color(0xFFCEE2CB),
    onSecondary = Color(0xFF19291A),
    secondaryContainer = Color(0xFF839681),
    onSecondaryContainer = Color(0xFF000000),
    tertiary = Color(0xFFB7E4ED),
    onTertiary = Color(0xFF002A30),
    tertiaryContainer = Color(0xFF6C98A0),
    onTertiaryContainer = Color(0xFF000000),
    background = Color(0xFF101510),
    onBackground = Color(0xFFE0E4DB),
    surface = Color(0xFF101510),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF424940),
    onSurfaceVariant = Color(0xFFD7DED3),
    surfaceTint = Color(0xFF9CD49F),
    inverseSurface = Color(0xFFE0E4DB),
    inverseOnSurface = Color(0xFF272B26),
    error = Color(0xFFFFD2CC),
    onError = Color(0xFF540003),
    errorContainer = Color(0xFFFF5449),
    onErrorContainer = Color(0xFF000000),
    outline = Color(0xFFADB4AA),
    outlineVariant = Color(0xFF8B9289),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF414640),
    surfaceDim = Color(0xFF101510),
    surfaceContainerLowest = Color(0xFF050805),
    surfaceContainerLow = Color(0xFF1A1F1A),
    surfaceContainer = Color(0xFF242924),
    surfaceContainerHigh = Color(0xFF2F342E),
    surfaceContainerHighest = Color(0xFF3A3F39),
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

/**
 * Complete Material 3 `Dark High Contrast` ColorScheme using the exact tokens from the Figma design
 * system:
 * - Primary: `primary` `#C4FEC6`, `onPrimary` `#000000`, `primaryContainer` `#98D09B`,
 *   `onPrimaryContainer` `#000F03`, `inversePrimary` `#1E5229`, `surfaceTint` `#9CD49F`
 * - Secondary: `secondary` `#E1F6DE`, `onSecondary` `#000000`, `secondaryContainer` `#B4C8B2`,
 *   `onSecondaryContainer` `#020E03`
 * - Tertiary: `tertiary` `#CEF7FF`, `onTertiary` `#000000`, `tertiaryContainer` `#9DCAD3`,
 *   `onTertiaryContainer` `#000E10`
 * - Neutral & Neutral Variant: `background` `#101510`, `onBackground` `#E0E4DB`, `surface`
 *   `#101510`, `onSurface` `#FFFFFF`, `surfaceDim` `#101510`, `surfaceBright` `#4D514B`,
 *   `surfaceContainerLowest` `#000000`, `surfaceContainerLow` `#1C211C`, `surfaceContainer`
 *   `#2D322C`, `surfaceContainerHigh` `#383D37`, `surfaceContainerHighest` `#434842`,
 *   `surfaceVariant` `#424940`, `onSurfaceVariant` `#FFFFFF`, `outline` `#EBF2E7`, `outlineVariant`
 *   `#BDC5BA`, `scrim` `#000000`, `inverseSurface` `#E0E4DB`, `inverseOnSurface` `#000000`
 * - Error: `error` `#FFECE9`, `onError` `#000000`, `errorContainer` `#FFAEA4`, `onErrorContainer`
 *   `#220001`
 * - Fixed: `primaryFixed` `#B7F1B9`, `primaryFixedDim` `#9CD49F`, `onPrimaryFixed` `#000000`,
 *   `onPrimaryFixedVariant` `#001504`, `secondaryFixed` `#D4E8D1`, `secondaryFixedDim` `#B8CCB5`,
 *   `onSecondaryFixed` `#000000`, `onSecondaryFixedVariant` `#051407`, `tertiaryFixed` `#BDEAF3`,
 *   `tertiaryFixedDim` `#A1CED7`, `onTertiaryFixed` `#000000`, `onTertiaryFixedVariant` `#001417`
 */
val AppDarkHighContrastColorScheme =
  darkColorScheme(
    primary = Color(0xFFC4FEC6),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF98D09B),
    onPrimaryContainer = Color(0xFF000F03),
    inversePrimary = Color(0xFF1E5229),
    secondary = Color(0xFFE1F6DE),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFFB4C8B2),
    onSecondaryContainer = Color(0xFF020E03),
    tertiary = Color(0xFFCEF7FF),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF9DCAD3),
    onTertiaryContainer = Color(0xFF000E10),
    background = Color(0xFF101510),
    onBackground = Color(0xFFE0E4DB),
    surface = Color(0xFF101510),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF424940),
    onSurfaceVariant = Color(0xFFFFFFFF),
    surfaceTint = Color(0xFF9CD49F),
    inverseSurface = Color(0xFFE0E4DB),
    inverseOnSurface = Color(0xFF000000),
    error = Color(0xFFFFECE9),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFFFFAEA4),
    onErrorContainer = Color(0xFF220001),
    outline = Color(0xFFEBF2E7),
    outlineVariant = Color(0xFFBDC5BA),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF4D514B),
    surfaceDim = Color(0xFF101510),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF1C211C),
    surfaceContainer = Color(0xFF2D322C),
    surfaceContainerHigh = Color(0xFF383D37),
    surfaceContainerHighest = Color(0xFF434842),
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

/** Returns the Collect One [ColorScheme] for the given [darkTheme] and [contrast] mode. */
fun appColorScheme(
  darkTheme: Boolean = false,
  contrast: AppContrast = AppContrast.STANDARD,
): ColorScheme =
  when (contrast) {
    AppContrast.STANDARD -> if (darkTheme) AppDarkColorScheme else AppLightColorScheme
    AppContrast.MEDIUM ->
      if (darkTheme) AppDarkMediumContrastColorScheme else AppLightMediumContrastColorScheme
    AppContrast.HIGH ->
      if (darkTheme) AppDarkHighContrastColorScheme else AppLightHighContrastColorScheme
  }
