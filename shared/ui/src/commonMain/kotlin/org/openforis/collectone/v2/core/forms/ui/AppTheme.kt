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

import androidx.compose.foundation.shape.RoundedCornerShape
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
import org.openforis.collectone.v2.core.forms.ui.resources.Res
import org.openforis.collectone.v2.core.forms.ui.resources.google_sans_flex_bold
import org.openforis.collectone.v2.core.forms.ui.resources.google_sans_flex_extrabold
import org.openforis.collectone.v2.core.forms.ui.resources.google_sans_flex_medium
import org.openforis.collectone.v2.core.forms.ui.resources.google_sans_flex_regular
import org.openforis.collectone.v2.core.forms.ui.resources.google_sans_flex_semibold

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
      val regular = Font(Res.font.google_sans_flex_regular, FontWeight.Normal)
      val medium = Font(Res.font.google_sans_flex_medium, FontWeight.Medium)
      val semibold = Font(Res.font.google_sans_flex_semibold, FontWeight.SemiBold)
      val bold = Font(Res.font.google_sans_flex_bold, FontWeight.Bold)
      val extrabold = Font(Res.font.google_sans_flex_extrabold, FontWeight.ExtraBold)

      if (
        regular.isPlaceholderResourceFont() ||
          medium.isPlaceholderResourceFont() ||
          semibold.isPlaceholderResourceFont() ||
          bold.isPlaceholderResourceFont() ||
          extrabold.isPlaceholderResourceFont()
      ) {
        return
      }

      remember(regular, medium, semibold, bold, extrabold) {
        FontFamily(regular, medium, semibold, bold, extrabold)
      }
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
  val typography = appTypography(fontFamily)
  CompositionLocalProvider(
    LocalAppBrandFontFamily provides fontFamily,
    LocalAppMonospaceFontFamily provides monospaceFontFamily,
    LocalAppFixedColors provides fixedColors,
    LocalInteractivePointerIcon provides interactivePointerIcon,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      shapes = AppShapes,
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
