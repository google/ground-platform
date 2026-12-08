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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import org.openforis.collectone.core.forms.model.ResolvedChoiceOption
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.Surface

@Composable
internal fun ChoiceCardRow(
  option: ResolvedChoiceOption,
  isSelected: Boolean,
  @Suppress("UnusedParameter") isMultiSelect: Boolean,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val colorStyle = rememberChoiceOptionColorStyle(option, isSelected)
  val choiceBitmap =
    ChoiceImageRegistry.rememberChoiceImageBitmap(
      imageUri = option.label.media?.image_uri,
      inlineImageDataUri = option.properties["collectone_image"],
    )
  OutlinedCard(
    onClick = onClick,
    modifier =
      Modifier.fillMaxWidth()
        .then(
          if (colorStyle != null) Modifier.testTag("choice-color-card-${option.value}")
          else Modifier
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
        modifier = Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (choiceBitmap != null) {
          ChoiceThumbnailImage(choiceBitmap, option.label.text)
        }
        if (colorStyle != null) {
          Surface(
            modifier = Modifier.size(24.dp).testTag("choice-color-swatch-${option.value}"),
            shape = RoundedCornerShape(7.dp),
            color = colorStyle.swatchColor,
            contentColor = colorStyle.onSwatchColor,
            border = BorderStroke(1.dp, colorStyle.swatchBorderColor),
          ) {}
        }
        ChoiceCardTextColumn(
          option = option,
          isSelected = isSelected,
          colorStyle = colorStyle,
          hasBitmap = choiceBitmap != null,
          modifier = Modifier.weight(1f),
        )
        if (isSelected) SelectedChoiceCheckMark()
      }
    }
  }
}

@Composable
internal fun rememberChoiceOptionColorStyle(
  option: ResolvedChoiceOption,
  isSelected: Boolean,
): ChoiceOptionColorStyle? {
  val colors = MaterialTheme.colorScheme
  val choiceColor = ChoiceImageRegistry.parseChoiceColor(option.properties["color"]) ?: return null
  return ChoiceImageRegistry.choiceOptionColorStyle(
    choiceColor = choiceColor,
    isSelected = isSelected,
    surfaceColor = colors.surfaceContainerLow,
    onSurfaceColor = colors.onSurface,
    tintContainer = false,
  )
}

@Composable
internal fun ChoiceThumbnailImage(
  bitmap: androidx.compose.ui.graphics.ImageBitmap,
  contentDescription: String,
) {
  Image(
    bitmap = bitmap,
    contentDescription = contentDescription,
    contentScale = ContentScale.Crop,
    modifier =
      Modifier.size(40.dp)
        .clip(RoundedCornerShape(8.dp))
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
  )
}

@Composable
private fun ChoiceCardTextColumn(
  option: ResolvedChoiceOption,
  isSelected: Boolean,
  colorStyle: ChoiceOptionColorStyle?,
  hasBitmap: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text = option.label.text,
      style =
        MaterialTheme.typography.bodyMedium.copy(
          fontWeight =
            when {
              isSelected -> FontWeight.Bold
              colorStyle != null -> FontWeight.SemiBold
              else -> FontWeight.Medium
            },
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
                ?: if (isSelected)
                  colors.onPrimaryContainer.copy(alpha = SurfaceAlphas.ON_CONTAINER_SECONDARY)
                else colors.onSurfaceVariant
          ),
      )
    }
    option.label.media?.let { media ->
      ChoiceMediaBadges(media = media, hasBitmap = hasBitmap)
    }
  }
}

@Composable
internal fun ChoiceMediaBadges(
  media: openforis.collectone.v1.forms.MediaRef,
  hasBitmap: Boolean,
) {
  val showImageBadge = !hasBitmap && media.image_uri.isNotBlank()
  val hasBadges =
    showImageBadge ||
      media.big_image_uri.isNotBlank() ||
      media.audio_uri.isNotBlank() ||
      media.video_uri.isNotBlank()
  if (!hasBadges) return
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    if (showImageBadge) TonalBadge(media.image_uri, BadgeTone.PRIMARY)
    if (media.big_image_uri.isNotBlank()) TonalBadge(media.big_image_uri, BadgeTone.PRIMARY)
    if (media.audio_uri.isNotBlank()) TonalBadge(media.audio_uri, BadgeTone.SECONDARY)
    if (media.video_uri.isNotBlank()) TonalBadge(media.video_uri, BadgeTone.TERTIARY)
  }
}

/** Test tag of the check mark of a selected answer option. */
internal const val SELECTED_CHOICE_CHECK_TAG = "choice-selected-check"

/**
 * The mark of a selected answer option in multiple-choice and Likert questions: a check on its own
 * at the end of the row, in the theme's `primary` (green in the Collect One palette), with no
 * circle or swatch around it. Options with and without a choice color use the same mark.
 */
@Composable
internal fun SelectedChoiceCheckMark() {
  Icon(
    imageVector = Icons.Default.Check,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(20.dp).testTag(SELECTED_CHOICE_CHECK_TAG),
  )
}
