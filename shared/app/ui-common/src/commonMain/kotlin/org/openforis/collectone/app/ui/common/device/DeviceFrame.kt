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
package org.openforis.collectone.app.ui.common.device

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.DeviceFormFactor
import org.openforis.collectone.app.domain.model.DeviceOrientation
import org.openforis.collectone.core.forms.ui.AppAccentColors
import org.openforis.collectone.core.forms.ui.AppTheme
import org.openforis.collectone.core.forms.ui.LocalContainOverlaysInBounds
import org.openforis.collectone.core.forms.ui.controls.Surface

/**
 * Top inset (status bar height) inside the mobile viewport when the status bar is overlaid
 * transparently on top of the screen content (such as on the main map screen). `0.dp` when the
 * status bar occupies its own opaque row above the screen content.
 */
val LocalMobileTopInset = compositionLocalOf { 0.dp }

/**
 * Mobile or tablet hardware device frame (bezel, status bar, and gesture bar) sized for
 * [formFactor] in [orientation], embedding [content] as the device screen under a [AppTheme] with
 * [isDarkTheme]. The screen background is transparent when [isScreenTransparent] (e.g. so a map
 * rendered behind the frame shows through). When [isTopInsetTransparent] is `true`, the top status
 * bar is overlaid with a semi-transparent scrim on top of [content] and its height is provided via
 * [LocalMobileTopInset].
 *
 * [statusBarColor] and [gestureBarColor] replace the frame's own bar colors, for a host whose
 * screens continue their containers behind the system bars; [Color.Transparent] lets [content] (or
 * what is behind the frame) show through.
 */
@Composable
fun DeviceFrame(
  isDarkTheme: Boolean,
  formFactor: DeviceFormFactor = DeviceFormFactor.MOBILE,
  orientation: DeviceOrientation = formFactor.defaultOrientation,
  isScreenTransparent: Boolean = false,
  isTopInsetTransparent: Boolean = isScreenTransparent,
  statusBarColor: Color? = null,
  gestureBarColor: Color? = null,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val frameWidthDp = formFactor.widthForOrientation(orientation)
  val frameHeightDp = formFactor.heightForOrientation(orientation)
  val density = LocalDensity.current
  var statusBarHeight by remember { mutableStateOf(28.dp) }

  // Outer Device Hardware Bezel (dynamically sized for Mobile vs Tablet and Portrait vs
  // Landscape)
  val outerShape = RoundedCornerShape(formFactor.outerCornerRadiusDp.dp)
  val innerShape = RoundedCornerShape(formFactor.innerCornerRadiusDp.dp)
  Box(
    modifier =
      modifier
        .width(frameWidthDp.dp)
        .height(frameHeightDp.dp)
        .clip(outerShape)
        .background(AppAccentColors.CharcoalInk)
        .border(2.dp, AppAccentColors.BezelSlate, outerShape)
        .padding(if (formFactor == DeviceFormFactor.TABLET) 12.dp else 10.dp)
  ) {
    AppTheme(darkTheme = isDarkTheme) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .clip(innerShape)
            .background(
              if (isScreenTransparent) {
                Color.Transparent
              } else {
                MaterialTheme.colorScheme.surface
              }
            )
      ) {
        // Screen viewport + Overlaid or Stacked Device Status Bar
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          val topInsetForContent = if (isTopInsetTransparent) statusBarHeight else 0.dp
          val contentTopPadding = if (isTopInsetTransparent) 0.dp else statusBarHeight
          CompositionLocalProvider(
            LocalMobileTopInset provides topInsetForContent,
            LocalContainOverlaysInBounds provides true,
          ) {
            Box(modifier = Modifier.fillMaxSize().padding(top = contentTopPadding)) { content() }
          }

          DeviceStatusBar(
            formFactor = formFactor,
            orientation = orientation,
            color = statusBarColor,
            isOverContent = isTopInsetTransparent,
            modifier =
              Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { size ->
                val measuredHeight = with(density) { size.height.toDp() }
                if (measuredHeight > 0.dp) {
                  statusBarHeight = measuredHeight
                }
              },
          )
        }

        DeviceGestureBar(
          formFactor = formFactor,
          orientation = orientation,
          color = gestureBarColor,
        )
      }
    }
  }
}

/**
 * The simulated status bar: clock, camera, and signal. [color] replaces its own color, which is a
 * scrim when it is [isOverContent] (laid over the screen) and opaque otherwise.
 */
@Composable
private fun DeviceStatusBar(
  formFactor: DeviceFormFactor,
  orientation: DeviceOrientation,
  color: Color?,
  isOverContent: Boolean,
  modifier: Modifier = Modifier,
) {
  val container =
    color
      ?: if (isOverContent) {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
      } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
      }
  Surface(
    color = container,
    contentColor = contentColorFor(container).takeOrElse { MaterialTheme.colorScheme.onSurface },
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text =
          if (formFactor == DeviceFormFactor.TABLET || orientation == DeviceOrientation.LANDSCAPE) {
            "09:41 • Wed Sep 19"
          } else {
            "09:41"
          },
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
      )
      // Camera punch-hole notch (Mobile) or slim landscape bezel sensor (Tablet)
      if (formFactor == DeviceFormFactor.MOBILE) {
        Box(
          modifier =
            Modifier.width(68.dp)
              .height(11.dp)
              .clip(CircleShape)
              .background(AppAccentColors.BezelNotchInk)
        )
      } else {
        Box(
          modifier = Modifier.size(8.dp).clip(CircleShape).background(AppAccentColors.BezelNotchInk)
        )
      }
      Text(
        text = "5G • 100%",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

/** The simulated gesture navigation bar. [color] replaces its own color. */
@Composable
private fun DeviceGestureBar(
  formFactor: DeviceFormFactor,
  orientation: DeviceOrientation,
  color: Color?,
) {
  Surface(
    color = color ?: MaterialTheme.colorScheme.surfaceContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Box(
      modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.width(
              if (
                formFactor == DeviceFormFactor.TABLET || orientation == DeviceOrientation.LANDSCAPE
              ) {
                160.dp
              } else {
                116.dp
              }
            )
            .height(4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outline)
      )
    }
  }
}
