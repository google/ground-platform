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
package org.openforis.collectone.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.Font
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.google_sans_flex_bold
import org.openforis.collectone.ui.resources.google_sans_flex_extrabold
import org.openforis.collectone.ui.resources.google_sans_flex_medium
import org.openforis.collectone.ui.resources.google_sans_flex_regular
import org.openforis.collectone.ui.resources.google_sans_flex_semibold

/** Contrast levels defined in the Figma design system token modes. */
enum class AppContrast {
  STANDARD,
  MEDIUM,
  HIGH,
}

/** Brand color palettes supported by the shared form UI. */
enum class AppThemePalette {
  /** Collect One default forest-green palette. */
  COLLECT_ONE,
  /** Google Earth (Terrarium Design System) palette for embedded KML balloon forms. */
  GOOGLE_EARTH,
}

/** Standard Material Design 3 5-tier shape scale (`extraSmall` 4dp through `extraLarge` 28dp). */
val AppShapes =
  Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

/** Tighter desktop-inspector shape scale matching Google Earth's Terrarium UI panels. */
val EarthShapes =
  Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(20.dp),
  )

/** Pointer-sized minimum interactive target for Google Earth KML balloon controls. */
private val EarthMinInteractiveSize = 32.dp

/**
 * Shared Collect One Material 3 theme for Mobile and Web surfaces unified on **Google Sans Flex**
 * ([appFontFamily]) across all brand, heading, title, body, and label typography roles.
 */
@Composable
fun AppTheme(
  darkTheme: Boolean = false,
  contrast: AppContrast = AppContrast.STANDARD,
  palette: AppThemePalette = AppThemePalette.COLLECT_ONE,
  interactivePointerIcon: PointerIcon = LocalInteractivePointerIcon.current,
  content: @Composable () -> Unit,
) {
  val existingFontFamily = LocalAppBrandFontFamily.current
  val fontFamily =
    if (existingFontFamily !== FontFamily.Default) {
      existingFontFamily
    } else {
      val brandFonts =
        listOf(
          Font(Res.font.google_sans_flex_regular, FontWeight.Normal),
          Font(Res.font.google_sans_flex_medium, FontWeight.Medium),
          Font(Res.font.google_sans_flex_semibold, FontWeight.SemiBold),
          Font(Res.font.google_sans_flex_bold, FontWeight.Bold),
          Font(Res.font.google_sans_flex_extrabold, FontWeight.ExtraBold),
        )
      if (brandFonts.any { it.isPlaceholderResourceFont() }) return
      remember(brandFonts) { FontFamily(brandFonts) }
    }

  val existingMonospaceFontFamily = LocalAppMonospaceFontFamily.current
  val monospaceFontFamily =
    if (existingMonospaceFontFamily !== FontFamily.Monospace) {
      existingMonospaceFontFamily
    } else {
      val fonts = monospaceFonts()
      if (fonts.any { it.isPlaceholderResourceFont() }) return
      remember(fonts) { FontFamily(fonts) }
    }

  val colorScheme =
    when (palette) {
      AppThemePalette.COLLECT_ONE -> appColorScheme(darkTheme = darkTheme, contrast = contrast)
      AppThemePalette.GOOGLE_EARTH -> earthColorScheme(darkTheme = darkTheme, contrast = contrast)
    }
  val fixedColors =
    AppFixedColors.forScheme(darkTheme = darkTheme, contrast = contrast, palette = palette)
  val isEarth = palette == AppThemePalette.GOOGLE_EARTH
  val typography = if (isEarth) earthTypography(fontFamily) else appTypography(fontFamily)
  val shapes = if (isEarth) EarthShapes else AppShapes
  val minInteractiveSize =
    if (isEarth) EarthMinInteractiveSize else LocalMinimumInteractiveComponentSize.current
  CompositionLocalProvider(
    LocalAppBrandFontFamily provides fontFamily,
    LocalAppMonospaceFontFamily provides monospaceFontFamily,
    LocalAppFixedColors provides fixedColors,
    LocalInteractivePointerIcon provides interactivePointerIcon,
    LocalMinimumInteractiveComponentSize provides minInteractiveSize,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      shapes = shapes,
      typography = typography,
      content = content,
    )
  }
}

/**
 * Alternate Material 3 theme using Google Earth's Terrarium Design System tokens (`#0B57D0` primary
 * blue, `#FFFFFF` / `#131314` surfaces, `#E1E3E1` / `#444746` variants) for forms embedded inside
 * Google Earth KML balloons.
 */
@Composable
fun GoogleEarthTheme(
  darkTheme: Boolean = false,
  contrast: AppContrast = AppContrast.STANDARD,
  content: @Composable () -> Unit,
) {
  AppTheme(
    darkTheme = darkTheme,
    contrast = contrast,
    palette = AppThemePalette.GOOGLE_EARTH,
    content = content,
  )
}
