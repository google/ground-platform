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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.core.forms.model.ResolvedChoiceOption
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.controls.Surface

/**
 * Strips a redundant leading 1-based ordinal prefix (such as `"1 - "`, `"1: "`, `"1. "`, `"1) "`,
 * or `"(1) "`) from [rawLabel] when it matches [stepNumber], so a Likert option rendered beside a
 * numbered step badge does not repeat the step number (for example, `"1 - Severe Dieback"` becomes
 * `"Severe Dieback"`). Preserves hyphenated ranges like `"1-5 trees"` and labels that consist only
 * of the number itself.
 */
internal fun formatLikertOptionLabel(rawLabel: String, stepNumber: Int): String {
  val trimmed = rawLabel.trim()
  if (trimmed.isEmpty() || stepNumber <= 0) return rawLabel
  val step = stepNumber.toString()
  val patterns =
    listOf(
      Regex("^\\($step\\)\\s+(.+)$"),
      Regex("^$step[.):]\\s+(.+)$"),
      Regex("^$step\\s+[-–—]\\s*(.+)$"),
      Regex("^$step\\s*[-–—]\\s+(.+)$"),
    )
  for (pattern in patterns) {
    val match = pattern.matchEntire(trimmed)
    val remainder = match?.groupValues?.getOrNull(1)?.trim()
    if (!remainder.isNullOrEmpty()) {
      return remainder
    }
  }
  return rawLabel
}

/**
 * Vertical ordinal scale for `select1` controls with `appearance="likert"`.
 *
 * Stacks full-width option cards vertically so long or translated labels are completely readable
 * before tapping, while visually connecting consecutive steps with a vertical continuum track
 * aligned to each option's 1-based ordinal badge (`1`..`N`).
 */
@Composable
internal fun LikertScaleColumn(
  options: List<ResolvedChoiceOption>,
  selectedValue: String,
  onSelect: (String) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Column(modifier = Modifier.fillMaxWidth()) {
    options.forEachIndexed { index, option ->
      val stepNumber = index + 1
      val isSelected = selectedValue == option.value
      LikertChoiceCardRow(
        stepNumber = stepNumber,
        option = option,
        isSelected = isSelected,
        onClick = { onSelect(option.value) },
      )
      if (index < options.lastIndex) {
        // Center of the 28.dp badge inside a card with 1.dp border + 12.dp start padding is at
        // 27.dp; a 2.dp connector line starting at 26.dp aligns directly with the badge center.
        Box(
          modifier =
            Modifier.padding(start = 26.dp)
              .width(2.dp)
              .height(6.dp)
              .background(colors.outlineVariant)
        )
      }
    }
  }
}

@Composable
private fun LikertChoiceCardRow(
  stepNumber: Int,
  option: ResolvedChoiceOption,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val choiceColor = ChoiceImageRegistry.parseChoiceColor(option.properties["color"])
  val colorStyle = choiceColor?.let {
    ChoiceImageRegistry.choiceOptionColorStyle(
      choiceColor = it,
      isSelected = isSelected,
      surfaceColor = colors.surfaceContainerLow,
      onSurfaceColor = colors.onSurface,
      tintContainer = false,
    )
  }
  val choiceBitmap =
    ChoiceImageRegistry.rememberChoiceImageBitmap(
      imageUri = option.label.media?.image_uri,
      inlineImageDataUri = option.properties["collectone_image"],
    )
  val displayLabel = formatLikertOptionLabel(option.label.text, stepNumber)

  OutlinedCard(
    onClick = onClick,
    modifier =
      Modifier.fillMaxWidth()
        .then(
          if (colorStyle != null) {
            Modifier.testTag("choice-color-card-${option.value}")
          } else {
            Modifier
          }
        ),
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.outlinedCardColors(
        containerColor =
          colorStyle?.containerColor
            ?: if (isSelected) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor =
          colorStyle?.contentColor
            ?: if (isSelected) colors.onPrimaryContainer else colors.onSurface,
      ),
    border =
      BorderStroke(
        width = colorStyle?.borderWidth ?: if (isSelected) 2.dp else 1.dp,
        color =
          colorStyle?.borderColor ?: if (isSelected) colors.primary else colors.outlineVariant,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier =
          Modifier.weight(1f)
            .padding(
              start = 12.dp,
              end = 12.dp,
              top = 9.dp,
              bottom = 9.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          modifier =
            Modifier.size(28.dp)
              .then(
                if (colorStyle != null) {
                  Modifier.testTag("choice-color-swatch-${option.value}")
                } else {
                  Modifier
                }
              ),
          shape = CircleShape,
          color =
            colorStyle?.swatchColor
              ?: if (isSelected) colors.primary else colors.secondaryContainer,
          contentColor =
            colorStyle?.onSwatchColor
              ?: if (isSelected) colors.onPrimary else colors.onSecondaryContainer,
          border =
            when {
              colorStyle != null -> BorderStroke(1.dp, colorStyle.swatchBorderColor)
              isSelected -> null
              else -> BorderStroke(1.dp, colors.outlineVariant)
            },
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = stepNumber.toString(),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              softWrap = false,
            )
          }
        }
        if (choiceBitmap != null) {
          Image(
            bitmap = choiceBitmap,
            contentDescription = displayLabel,
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(8.dp)),
          )
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = displayLabel,
            style =
              MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color =
                  colorStyle?.contentColor
                    ?: if (isSelected) colors.onPrimaryContainer else colors.onSurface,
              ),
          )
          if (!option.label.guidanceText.isNullOrBlank()) {
            Text(
              text = option.label.guidanceText.orEmpty(),
              style =
                MaterialTheme.typography.bodySmall.copy(
                  color =
                    colorStyle?.secondaryContentColor
                      ?: if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.8f)
                      else colors.onSurfaceVariant
                ),
            )
          }
          val media = option.label.media
          if (media != null) {
            val showImageBadge = choiceBitmap == null && media.image_uri.isNotBlank()
            val hasBadges =
              showImageBadge ||
                media.big_image_uri.isNotBlank() ||
                media.audio_uri.isNotBlank() ||
                media.video_uri.isNotBlank()
            if (hasBadges) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (showImageBadge) {
                  TonalBadge(media.image_uri, BadgeTone.PRIMARY)
                }
                if (media.big_image_uri.isNotBlank()) {
                  TonalBadge(media.big_image_uri, BadgeTone.PRIMARY)
                }
                if (media.audio_uri.isNotBlank()) {
                  TonalBadge(media.audio_uri, BadgeTone.SECONDARY)
                }
                if (media.video_uri.isNotBlank()) {
                  TonalBadge(media.video_uri, BadgeTone.TERTIARY)
                }
              }
            }
          }
        }
        if (isSelected) {
          if (colorStyle != null) {
            Surface(
              modifier = Modifier.size(24.dp),
              shape = CircleShape,
              color = colorStyle.swatchColor,
              contentColor = colorStyle.onSwatchColor,
              border = BorderStroke(1.dp, colorStyle.swatchBorderColor),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = null,
                  tint = colorStyle.onSwatchColor,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          } else {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = null,
              tint = colors.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}
