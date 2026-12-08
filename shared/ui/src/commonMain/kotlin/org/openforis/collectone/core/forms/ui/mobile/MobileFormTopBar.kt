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
package org.openforis.collectone.core.forms.ui.mobile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.AppFixedColorScheme
import org.openforis.collectone.core.forms.ui.FormHeaderTitle
import org.openforis.collectone.core.forms.ui.LocalAppFixedColors
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.core.forms.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.core.forms.ui.controls.Card
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_close_form

/**
 * The primary-colored banner at the top of the mobile form: the form [title] (at most two lines, so
 * a long title can't push the rest of the screen around), a [subtitle] line, a single close button
 * ([onClose], hidden when `null`), any [extraContent] (the language selector), and the [progress]
 * through the form. The progress indicator is drawn in `onPrimary` over a track from the primary
 * fixed roles ([appBarProgressTrackColor]), so it stands out from the bar.
 *
 * [subtitle] and [extraContent] are drawn on `primary`: their default text style is `labelSmall` in
 * a de-emphasized `onPrimary`.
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
  extraContent: @Composable () -> Unit = {},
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

      CompositionLocalProvider(LocalContentColor provides onAppBarSecondary) {
        ProvideTextStyle(MaterialTheme.typography.labelSmall, extraContent)
      }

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

/** The groups enclosing a step outside any repeat entry. */
@Composable
internal fun BreadcrumbBar(breadcrumbs: List<String>) {
  val colors = MaterialTheme.colorScheme
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.cardColors(
        containerColor = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
      ),
  ) {
    Text(
      text = breadcrumbs.joinToString("  ›  "),
      style =
        MaterialTheme.typography.labelMedium.copy(
          fontWeight = FontWeight.SemiBold,
          color = colors.onSecondaryContainer,
        ),
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
    )
  }
}

internal val LanguageIcon: ImageVector by lazy {
  ImageVector.Builder(
      name = "App.Language",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    )
    .addPath(
      pathData =
        PathParser()
          .parsePathString(
            "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2z" +
              "M18.92,8h-2.95c-0.32,-1.25 -0.78,-2.45 -1.38,-3.56 1.84,0.63 3.37,1.91 4.33,3.56z" +
              "M12,4.04c0.83,1.2 1.48,2.53 1.91,3.96h-3.82c0.43,-1.43 1.08,-2.76 1.91,-3.96z" +
              "M4.26,14C4.1,13.36 4,12.69 4,12s0.1,-1.36 0.26,-2h3.38c-0.08,0.66 -0.14,1.32 -0.14,2" +
              " 0,0.68 0.06,1.34 0.14,2H4.26zM5.08,16h2.95c0.32,1.25 0.78,2.45 1.38,3.56" +
              " -1.84,-0.63 -3.37,-1.9 -4.33,-3.56zM8.03,8H5.08c0.96,-1.66 2.49,-2.93 4.33,-3.56" +
              "C8.81,5.55 8.35,6.75 8.03,8zM12,19.96c-0.83,-1.2 -1.48,-2.53 -1.91,-3.96h3.82" +
              "c-0.43,1.43 -1.08,2.76 -1.91,3.96zM14.34,14H9.66c-0.09,-0.66 -0.16,-1.32 -0.16,-2" +
              " 0,-0.68 0.07,-1.35 0.16,-2h4.68c0.09,0.65 0.16,1.32 0.16,2 0,0.68 -0.07,1.34 -0.16,2z" +
              "M14.59,19.56c0.6,-1.11 1.06,-2.31 1.38,-3.56h2.95c-0.96,1.65 -2.49,2.93 -4.33,3.56z" +
              "M16.36,14c0.08,-0.66 0.14,-1.32 0.14,-2 0,-0.68 -0.06,-1.34 -0.14,-2h3.38" +
              "c0.16,0.64 0.26,1.31 0.26,2s-0.1,1.36 -0.26,2h-3.38z"
          )
          .toNodes(),
      fill = SolidColor(Color.Black),
    )
    .build()
}
