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

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font as UiFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.google_sans_code
import org.openforis.collectone.ui.resources.google_sans_flex_bold
import org.openforis.collectone.ui.resources.google_sans_flex_extrabold
import org.openforis.collectone.ui.resources.google_sans_flex_medium
import org.openforis.collectone.ui.resources.google_sans_flex_regular
import org.openforis.collectone.ui.resources.google_sans_flex_semibold

/**
 * CompositionLocal providing the Google Sans Flex [FontFamily] for Collect One brand and UI text.
 */
val LocalAppBrandFontFamily = compositionLocalOf<FontFamily> { FontFamily.Default }

/**
 * CompositionLocal providing the Google Sans Code [FontFamily] ([appMonospaceFontFamily]). Its
 * default, the platform's monospace font, stands for "not provided".
 */
val LocalAppMonospaceFontFamily = compositionLocalOf<FontFamily> { FontFamily.Monospace }

private const val DEFAULT_RESOURCE_FONT_IDENTITY = "org.jetbrains.compose.resources.defaultFont"

internal fun UiFont.isPlaceholderResourceFont(): Boolean =
  toString().contains(DEFAULT_RESOURCE_FONT_IDENTITY)

/**
 * Google Sans Flex font family (`400`..`800`) used across all brand, heading, title, body, and
 * label typography roles in Collect One.
 */
@Composable
fun appFontFamily(): FontFamily {
  val existing = LocalAppBrandFontFamily.current
  if (existing !== FontFamily.Default) return existing
  return FontFamily(
    Font(Res.font.google_sans_flex_regular, FontWeight.Normal),
    Font(Res.font.google_sans_flex_medium, FontWeight.Medium),
    Font(Res.font.google_sans_flex_semibold, FontWeight.SemiBold),
    Font(Res.font.google_sans_flex_bold, FontWeight.Bold),
    Font(Res.font.google_sans_flex_extrabold, FontWeight.ExtraBold),
  )
}

/** The weights monospace text is drawn in; all come from the one variable font file. */
private val MonospaceWeights =
  listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

@Composable
internal fun monospaceFonts(): List<UiFont> = MonospaceWeights.map { weight ->
  Font(Res.font.google_sans_code, weight)
}

/**
 * Google Sans Code: the monospace font for text that is a value rather than prose (identifiers,
 * URLs, coordinates, regular expressions, hex colors). Use it instead of `FontFamily.Monospace`,
 * which is a different font on every platform.
 */
@Composable
fun appMonospaceFontFamily(): FontFamily {
  val existing = LocalAppMonospaceFontFamily.current
  if (existing !== FontFamily.Monospace) return existing
  val fonts = monospaceFonts()
  return remember(fonts) { FontFamily(fonts) }
}

/**
 * Returns the Collect One Material Design 3 15-role [Typography] scale unified on **Google Sans
 * Flex** ([appFontFamily]).
 */
@Composable
fun appTypography(fontFamily: FontFamily = appFontFamily()): Typography {
  val baseline = Typography()
  return Typography(
    displayLarge = baseline.displayLarge.copy(fontFamily = fontFamily),
    displayMedium = baseline.displayMedium.copy(fontFamily = fontFamily),
    displaySmall = baseline.displaySmall.copy(fontFamily = fontFamily),
    headlineLarge = baseline.headlineLarge.copy(fontFamily = fontFamily),
    headlineMedium = baseline.headlineMedium.copy(fontFamily = fontFamily),
    headlineSmall = baseline.headlineSmall.copy(fontFamily = fontFamily),
    titleLarge = baseline.titleLarge.copy(fontFamily = fontFamily),
    titleMedium = baseline.titleMedium.copy(fontFamily = fontFamily),
    titleSmall = baseline.titleSmall.copy(fontFamily = fontFamily),
    bodyLarge = baseline.bodyLarge.copy(fontFamily = fontFamily),
    bodyMedium = baseline.bodyMedium.copy(fontFamily = fontFamily),
    bodySmall = baseline.bodySmall.copy(fontFamily = fontFamily),
    labelLarge = baseline.labelLarge.copy(fontFamily = fontFamily),
    labelMedium = baseline.labelMedium.copy(fontFamily = fontFamily),
    labelSmall = baseline.labelSmall.copy(fontFamily = fontFamily),
  )
}

/**
 * Denser desktop-inspector [Typography] scale for Google Earth KML balloons ([GoogleEarthTheme]),
 * tightening title, body, and label roles to match Google Earth's Terrarium inspector panel.
 */
@Composable
fun earthTypography(fontFamily: FontFamily = appFontFamily()): Typography {
  val baseline = appTypography(fontFamily)
  return baseline.copy(
    titleLarge = baseline.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = baseline.titleMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
    titleSmall = baseline.titleSmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = baseline.bodyLarge.copy(fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = baseline.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = baseline.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = baseline.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = baseline.labelMedium.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
    labelSmall = baseline.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
  )
}

/** Returns [baseStyle] styled with the Collect One brand [FontFamily] (**Google Sans Flex**). */
@Composable
fun appBrandTextStyle(baseStyle: TextStyle = MaterialTheme.typography.titleLarge): TextStyle =
  baseStyle.copy(fontFamily = LocalAppBrandFontFamily.current)
