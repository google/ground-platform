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
package org.openforis.collectone.core.forms.ui

import androidx.compose.material3.ColorScheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.core.forms.ui.choice.LikertOptionColors
import org.openforis.collectone.core.forms.ui.choice.likertOptionColors

/** Text and step number contrast of the Likert scale options, in every theme. */
class LikertOptionColorsTest {

  private val schemes: Map<String, ColorScheme> =
    mapOf(
      "light" to AppLightColorScheme,
      "light medium contrast" to AppLightMediumContrastColorScheme,
      "light high contrast" to AppLightHighContrastColorScheme,
      "dark" to AppDarkColorScheme,
      "dark medium contrast" to AppDarkMediumContrastColorScheme,
      "dark high contrast" to AppDarkHighContrastColorScheme,
      "earth light" to EarthLightColorScheme,
      "earth light high contrast" to EarthLightHighContrastColorScheme,
      "earth dark" to EarthDarkColorScheme,
      "earth dark high contrast" to EarthDarkHighContrastColorScheme,
    )

  private val choiceColorHexes =
    listOf("#C62828", "#EF6C00", "#F9A825", "#689F38", "#1B5E20", "#1976D2", "#8E24AA", "#546E7A")

  private fun assertReadable(colors: LikertOptionColors, description: String) {
    val pairs =
      listOf(
        "label" to (colors.label to colors.container),
        "hint" to (colors.supporting to colors.container),
        "step number" to (colors.badgeContent to colors.badgeContainer),
      )
    for ((role, pair) in pairs) {
      val (foreground, background) = pair
      assertEquals(1f, foreground.alpha, "$description $role is opaque")
      val contrast = ChoiceImageRegistry.contrastRatio(foreground, background)
      // WCAG 2.1 AA for normal-size text.
      assertTrue(contrast >= 4.5f, "$description $role contrast is $contrast")
    }
  }

  @Test
  fun plainOptions_areReadableSelectedAndUnselectedInEveryTheme() {
    for ((name, scheme) in schemes) {
      for (isSelected in listOf(false, true)) {
        assertReadable(
          likertOptionColors(scheme, isSelected, colorStyle = null),
          "$name ${if (isSelected) "selected" else "unselected"}",
        )
      }
    }
  }

  @Test
  fun optionsWithAChoiceColor_areReadableSelectedAndUnselectedInEveryTheme() {
    for ((name, scheme) in schemes) {
      for (hex in choiceColorHexes) {
        val choiceColor = assertNotNull(ChoiceImageRegistry.parseChoiceColor(hex), hex)
        for (isSelected in listOf(false, true)) {
          val style =
            ChoiceImageRegistry.choiceOptionColorStyle(
              choiceColor = choiceColor,
              isSelected = isSelected,
              surfaceColor = scheme.surfaceContainerLow,
              onSurfaceColor = scheme.onSurface,
              tintContainer = false,
            )
          assertReadable(
            likertOptionColors(scheme, isSelected, style),
            "$name $hex ${if (isSelected) "selected" else "unselected"}",
          )
        }
      }
    }
  }

  @Test
  fun colorsAreThemeRoles() {
    val scheme = AppLightColorScheme
    val unselected = likertOptionColors(scheme, isSelected = false, colorStyle = null)
    assertEquals(scheme.surfaceContainerLow, unselected.container)
    assertEquals(scheme.onSurface, unselected.label)
    assertEquals(scheme.onSurfaceVariant, unselected.supporting)
    assertEquals(scheme.secondaryContainer, unselected.badgeContainer)
    assertEquals(scheme.onSecondaryContainer, unselected.badgeContent)
    assertEquals(scheme.outlineVariant, unselected.badgeBorder)

    val selected = likertOptionColors(scheme, isSelected = true, colorStyle = null)
    assertEquals(scheme.primaryContainer, selected.container)
    assertEquals(scheme.onPrimaryContainer, selected.label)
    assertEquals(scheme.onPrimaryContainer, selected.supporting)
    assertEquals(scheme.primary, selected.badgeContainer)
    assertEquals(scheme.onPrimary, selected.badgeContent)
    assertNull(selected.badgeBorder)
  }
}
