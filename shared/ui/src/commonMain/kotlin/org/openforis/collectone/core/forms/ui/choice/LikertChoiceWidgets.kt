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
package org.openforis.collectone.core.forms.ui.choice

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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openforis.collectone.core.forms.model.ResolvedChoiceOption
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.Surface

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

/**
 * The colors of one Likert option, so its label, hint and step number read the same way in every
 * state and theme.
 *
 * @property container the option card's background.
 * @property label the option label, on [container].
 * @property supporting the option's hint text, on [container].
 * @property badgeContainer the step number badge's background.
 * @property badgeContent the step number, on [badgeContainer].
 * @property badgeBorder the badge's outline, or `null` when its fill already stands out.
 */
internal data class LikertOptionColors(
  val container: Color,
  val label: Color,
  val supporting: Color,
  val badgeContainer: Color,
  val badgeContent: Color,
  val badgeBorder: Color?,
)

/**
 * The [LikertOptionColors] of an option in [scheme]. Every text color is the Material "on" role of
 * the surface it sits on, at full opacity:
 * - Unselected: `onSurface` label and `onSurfaceVariant` hint on `surfaceContainerLow`, with an
 *   `onSecondaryContainer` number on a `secondaryContainer` badge.
 * - Selected: `onPrimaryContainer` label and hint on `primaryContainer`, with an `onPrimary` number
 *   on a `primary` badge.
 * - With a choice color ([colorStyle]): the card stays on the plain surface in both states, the
 *   label and hint are `onSurface` and `onSurfaceVariant`, and the badge is the choice color with
 *   whichever of black or white contrasts more with it.
 */
internal fun likertOptionColors(
  scheme: ColorScheme,
  isSelected: Boolean,
  colorStyle: ChoiceOptionColorStyle?,
): LikertOptionColors =
  when {
    colorStyle != null ->
      LikertOptionColors(
        container = colorStyle.containerColor,
        label = colorStyle.contentColor,
        supporting = scheme.onSurfaceVariant,
        badgeContainer = colorStyle.swatchColor,
        badgeContent = colorStyle.onSwatchColor,
        badgeBorder = colorStyle.swatchBorderColor,
      )
    isSelected ->
      LikertOptionColors(
        container = scheme.primaryContainer,
        label = scheme.onPrimaryContainer,
        supporting = scheme.onPrimaryContainer,
        badgeContainer = scheme.primary,
        badgeContent = scheme.onPrimary,
        badgeBorder = null,
      )
    else ->
      LikertOptionColors(
        container = scheme.surfaceContainerLow,
        label = scheme.onSurface,
        supporting = scheme.onSurfaceVariant,
        badgeContainer = scheme.secondaryContainer,
        badgeContent = scheme.onSecondaryContainer,
        badgeBorder = scheme.outlineVariant,
      )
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
  val optionColors = likertOptionColors(colors, isSelected, colorStyle)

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
        containerColor = optionColors.container,
        contentColor = optionColors.label,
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
          color = optionColors.badgeContainer,
          contentColor = optionColors.badgeContent,
          border = optionColors.badgeBorder?.let { BorderStroke(1.dp, it) },
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = stepNumber.toString(),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = optionColors.badgeContent,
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
                color = optionColors.label,
              ),
          )
          if (!option.label.guidanceText.isNullOrBlank()) {
            Text(
              text = option.label.guidanceText.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = optionColors.supporting,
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
        if (isSelected) SelectedChoiceCheckMark()
      }
    }
  }
}
