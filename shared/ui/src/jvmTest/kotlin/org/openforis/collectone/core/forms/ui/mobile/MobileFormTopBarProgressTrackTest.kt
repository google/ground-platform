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
package org.openforis.collectone.core.forms.ui.mobile

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.ui.AppContrast
import org.openforis.collectone.core.forms.ui.AppFixedColors
import org.openforis.collectone.core.forms.ui.AppThemePalette
import org.openforis.collectone.core.forms.ui.appColorScheme
import org.openforis.collectone.core.forms.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.core.forms.ui.earthColorScheme

/**
 * The track of the progress line on the form's `primary` banner ([appBarProgressTrackColor]) keeps
 * the `onPrimary` indicator readable in every scheme.
 */
class MobileFormTopBarProgressTrackTest {

  @Test
  fun track_isAPrimaryFixedRole_withAtLeast3To1ContrastAgainstTheIndicator_inEveryScheme() {
    for (palette in AppThemePalette.entries) {
      for (contrast in AppContrast.entries) {
        for (darkTheme in listOf(false, true)) {
          val scheme =
            when (palette) {
              AppThemePalette.COLLECT_ONE -> appColorScheme(darkTheme, contrast)
              AppThemePalette.GOOGLE_EARTH -> earthColorScheme(darkTheme, contrast)
            }
          val fixed = AppFixedColors.forScheme(darkTheme, contrast, palette)
          val name = "$palette $contrast ${if (darkTheme) "dark" else "light"}"

          val track = appBarProgressTrackColor(indicator = scheme.onPrimary, fixed = fixed)

          assertContains(listOf(fixed.onPrimaryFixedVariant, fixed.primaryFixed), track, name)
          // WCAG 2.1 SC 1.4.11 (non-text contrast): 3:1 between the indicator and its track.
          val ratio = ChoiceImageRegistry.contrastRatio(scheme.onPrimary, track)
          assertTrue(ratio >= 3f, "$name: indicator on track is $ratio:1")
        }
      }
    }
  }

  @Test
  fun standardLightScheme_usesTheDarkerGreenUnderTheWhiteIndicator() {
    val scheme = appColorScheme(darkTheme = false, contrast = AppContrast.STANDARD)
    val fixed = AppFixedColors.forScheme()

    val track = appBarProgressTrackColor(indicator = scheme.onPrimary, fixed = fixed)

    assertTrue(track == fixed.onPrimaryFixedVariant)
    assertTrue(ChoiceImageRegistry.contrastRatio(scheme.onPrimary, track) > 7f)
  }
}
