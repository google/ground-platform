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
package org.openforis.collectone.v2.core.forms.ui.choice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.core.forms.ui.controls.Surface

/**
 * Prominent color-coded pill displaying a multiple-choice option's label alongside a left color
 * accent stripe, a high-visibility swatch, a tinted surface, and accessible contrast.
 */
@Composable
fun ChoiceColorPill(
  label: String,
  color: Color,
  modifier: Modifier = Modifier,
  isSelected: Boolean = true,
  compact: Boolean = false,
) {
  val colors = MaterialTheme.colorScheme
  val colorStyle =
    ChoiceImageRegistry.choiceOptionColorStyle(
      choiceColor = color,
      isSelected = isSelected,
      surfaceColor = colors.surfaceContainerLow,
      onSurfaceColor = colors.onSurface,
    )
  val cornerRadius = if (compact) 6.dp else 8.dp
  Surface(
    modifier = modifier.testTag("choice-color-pill-$label"),
    shape = RoundedCornerShape(cornerRadius),
    color = colorStyle.containerColor,
    contentColor = colorStyle.contentColor,
    border =
      BorderStroke(
        width = if (compact) 1.dp else 1.5.dp,
        color = colorStyle.borderColor,
      ),
  ) {
    Row(
      modifier = Modifier.height(IntrinsicSize.Min),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.width(if (compact) 4.dp else 5.dp)
            .fillMaxHeight()
            .background(colorStyle.accentStripeColor)
      )
      Row(
        modifier =
          Modifier.padding(
            horizontal = if (compact) 6.dp else 9.dp,
            vertical = if (compact) 2.dp else 4.dp,
          ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp),
      ) {
        Surface(
          modifier = Modifier.size(if (compact) 10.dp else 13.dp),
          shape = RoundedCornerShape(if (compact) 3.dp else 4.dp),
          color = colorStyle.swatchColor,
          border = BorderStroke(1.dp, colorStyle.swatchBorderColor),
        ) {}
        Text(
          text = label,
          style =
            (if (compact) MaterialTheme.typography.labelSmall
              else MaterialTheme.typography.bodySmall)
              .copy(
                fontWeight = FontWeight.SemiBold,
                color = colorStyle.contentColor,
              ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/**
 * Displays one or more [ResolvedChoiceAnswerColor] items as a wrapping row of [ChoiceColorPill]s.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceColorPillsRow(
  items: List<ResolvedChoiceAnswerColor>,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    items.forEach { item ->
      ChoiceColorPill(
        label = item.label,
        color = item.color,
        isSelected = true,
        compact = compact,
      )
    }
  }
}
