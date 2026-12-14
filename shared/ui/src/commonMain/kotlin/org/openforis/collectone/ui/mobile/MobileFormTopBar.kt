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
package org.openforis.collectone.ui.mobile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.ui.AppFixedColorScheme
import org.openforis.collectone.ui.FormHeaderTitle
import org.openforis.collectone.ui.LocalAppFixedColors
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_close_form

/**
 * The primary-colored banner at the top of the mobile form: the form [title] (at most two lines, so
 * a long title can't push the rest of the screen around), a [subtitle] line, a single close button
 * ([onClose], hidden when `null`), and the [progress] through the form. The progress indicator is
 * drawn in `onPrimary` over a track from the primary fixed roles ([appBarProgressTrackColor]), so
 * it stands out from the bar.
 *
 * [subtitle] is drawn on `primary`: its default text style is `labelSmall` in a de-emphasized
 * `onPrimary`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileFormTopBar(
  title: String,
  progress: Float,
  modifier: Modifier = Modifier,
  overline: String? = null,
  onClose: (() -> Unit)? = null,
  subtitle: @Composable () -> Unit = {},
) {
  val colors = MaterialTheme.colorScheme
  // The bar is a saturated `primary` surface, so everything drawn on it is tinted from `onPrimary`
  // rather than the default surface roles. Deriving the de-emphasized variants by alpha (instead of
  // naming more palette entries) keeps the title / subtitle hierarchy intact under both the light
  // and dark schemes.
  val onAppBar = colors.onPrimary
  val onAppBarSecondary = colors.onPrimary.copy(alpha = SurfaceAlphas.ON_CONTAINER_SECONDARY)
  val appBarTrack =
    appBarProgressTrackColor(indicator = onAppBar, fixed = LocalAppFixedColors.current)
  Surface(
    modifier = modifier,
    color = colors.primary,
    contentColor = onAppBar,
    tonalElevation = 2.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      TopAppBar(
        title = {
          FormHeaderTitle(
            title = title,
            titleColor = onAppBar,
            overline = overline,
            overlineColor = onAppBarSecondary,
          ) {
            CompositionLocalProvider(LocalContentColor provides onAppBarSecondary) {
              ProvideTextStyle(MaterialTheme.typography.labelSmall, subtitle)
            }
          }
        },
        actions = {
          if (onClose != null) {
            IconButton(
              onClick = onClose,
              colors = IconButtonDefaults.iconButtonColors(contentColor = onAppBar),
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(Res.string.forms_close_form),
              )
            }
          }
        },
        // Fixed, and tall enough for a two-line title over the subtitle.
        expandedHeight = MobileFormTopBarHeight,
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = colors.primary,
            titleContentColor = onAppBar,
            actionIconContentColor = onAppBar,
          ),
      )

      LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(5.dp),
        color = onAppBar,
        trackColor = appBarTrack,
      )
    }
  }
}

private val MobileFormTopBarHeight = 72.dp

/**
 * Track of the progress line on the `primary` banner, behind an [indicator] drawn in `onPrimary`:
 * the darker green `onPrimaryFixedVariant` or `primaryFixed`, whichever of the two contrasts more
 * with the indicator in the active scheme. (Under a light indicator that is the darker green; the
 * dark and the raised-contrast schemes, whose `onPrimaryFixedVariant` nears their indicator, get
 * `primaryFixed`.)
 */
internal fun appBarProgressTrackColor(indicator: Color, fixed: AppFixedColorScheme): Color =
  listOf(fixed.onPrimaryFixedVariant, fixed.primaryFixed).maxBy {
    ChoiceImageRegistry.contrastRatio(it, indicator)
  }
