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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openforis.collectone.core.forms.ui.controls.AssistChip
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface

/**
 * The bar at the bottom of the mobile form: Back at the start, the step position chip (opens the
 * list of all steps) in the middle, and the step's [primaryAction] (Next, Review, or Submit) at the
 * end.
 *
 * The primary action is measured first, so its label is never cut short: on a narrow screen or in a
 * language with long labels, Back gives up its label and shows only its arrow (with [backLabel] as
 * its accessibility label) before anything else gets squeezed.
 */
@Composable
internal fun MobileFormBottomBar(
  backLabel: String,
  canGoBack: Boolean,
  onBack: () -> Unit,
  stepCounter: String,
  stepCounterDescription: String,
  onOpenSteps: () -> Unit,
  modifier: Modifier = Modifier,
  primaryAction: @Composable () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = colors.surfaceContainer,
    contentColor = colors.onSurface,
    tonalElevation = 3.dp,
  ) {
    Layout(
      content = {
        Box { BottomBarBackButton(label = backLabel, enabled = canGoBack, onClick = onBack) }
        Box {
          AssistChip(
            onClick = onOpenSteps,
            label = { Text(text = stepCounter, maxLines = 1, softWrap = false) },
            trailingIcon = {
              Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = stepCounterDescription,
                modifier = Modifier.size(18.dp),
              )
            },
          )
        }
        Box { primaryAction() }
      },
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    ) { measurables, constraints ->
      val gap = BottomBarGap.roundToPx()
      val loose = constraints.copy(minWidth = 0, minHeight = 0)
      val width = constraints.maxWidth
      // The primary action first, then the chip; Back gets what is left.
      val primary = measurables[2].measure(loose)
      val chip =
        measurables[1].measure(
          loose.copy(maxWidth = (width - primary.width - gap).coerceAtLeast(0))
        )
      val back =
        measurables[0].measure(
          loose.copy(maxWidth = (width - primary.width - chip.width - 2 * gap).coerceAtLeast(0))
        )
      val height =
        maxOf(primary.height, chip.height, back.height)
          .coerceIn(constraints.minHeight, constraints.maxHeight)
      layout(width, height) {
        back.placeRelative(0, (height - back.height) / 2)
        primary.placeRelative(width - primary.width, (height - primary.height) / 2)
        // Centered in the bar, unless Back or the primary action reaches into the middle.
        val chipMinX = back.width + gap
        val chipMaxX = width - primary.width - gap - chip.width
        val chipX =
          if (chipMaxX >= chipMinX) ((width - chip.width) / 2).coerceIn(chipMinX, chipMaxX)
          else chipMinX
        chip.placeRelative(chipX, (height - chip.height) / 2)
      }
    }
  }
}

/**
 * The bottom bar's primary action button. Its [label] stays on one line; [showArrow] adds the
 * forward arrow of a step that leads to another.
 */
@Composable
internal fun MobileFormPrimaryButton(
  label: String,
  onClick: () -> Unit,
  enabled: Boolean = true,
  showArrow: Boolean = false,
) {
  Button(onClick = onClick, enabled = enabled) {
    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
    if (showArrow) {
      Spacer(modifier = Modifier.width(6.dp))
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}

/** Back, with its [label] when the width it is given holds the whole label, else only its arrow. */
@Composable
private fun BottomBarBackButton(label: String, enabled: Boolean, onClick: () -> Unit) {
  val labelStyle = MaterialTheme.typography.labelLarge
  val textMeasurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val labelWidth =
    remember(label, labelStyle, density) {
      with(density) {
        textMeasurer
          .measure(text = label, style = labelStyle, maxLines = 1, softWrap = false)
          .size
          .width
          .toDp()
      }
    }
  BoxWithConstraints {
    val showLabel = maxWidth >= labelWidth + BackButtonChromeWidth
    OutlinedButton(
      onClick = onClick,
      enabled = enabled,
      contentPadding =
        if (showLabel) ButtonDefaults.ContentPadding else PaddingValues(horizontal = 12.dp),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = if (showLabel) null else label,
        modifier = Modifier.size(if (showLabel) 16.dp else 18.dp),
      )
      if (showLabel) {
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
      }
    }
  }
}

private val BottomBarGap = 8.dp

/**
 * What Back needs besides its label: the button's content padding on both sides, the arrow, the
 * space between the arrow and the label, and a pixel of rounding slack.
 */
private val BackButtonChromeWidth = 24.dp * 2 + 16.dp + 6.dp + 1.dp
