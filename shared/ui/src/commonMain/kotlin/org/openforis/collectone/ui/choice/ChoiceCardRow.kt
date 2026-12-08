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
package org.openforis.collectone.ui.choice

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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.core.forms.model.ResolvedChoiceOption
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.isDenseDensity

private data class ChoiceRowMetrics(
  val horizontalPadding: Dp,
  val verticalPadding: Dp,
  val spacing: Dp,
  val swatchSize: Dp,
  val swatchCorner: Dp,
)

private val DefaultChoiceRowMetrics =
  ChoiceRowMetrics(
    horizontalPadding = 14.dp,
    verticalPadding = 12.dp,
    spacing = 10.dp,
    swatchSize = 24.dp,
    swatchCorner = 7.dp,
  )

private val DenseChoiceRowMetrics =
  ChoiceRowMetrics(
    horizontalPadding = 10.dp,
    verticalPadding = 6.dp,
    spacing = 8.dp,
    swatchSize = 18.dp,
    swatchCorner = 5.dp,
  )

@Composable
internal fun ChoiceCardRow(
  option: ResolvedChoiceOption,
  isSelected: Boolean,
  @Suppress("UnusedParameter") isMultiSelect: Boolean,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val metrics = if (isDenseDensity()) DenseChoiceRowMetrics else DefaultChoiceRowMetrics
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
        modifier =
          Modifier.weight(1f)
            .padding(horizontal = metrics.horizontalPadding, vertical = metrics.verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.spacing),
      ) {
        if (choiceBitmap != null) {
          ChoiceThumbnailImage(choiceBitmap, option.label.text)
        }
        if (colorStyle != null) {
          Surface(
            modifier =
              Modifier.size(metrics.swatchSize).testTag("choice-color-swatch-${option.value}"),
            shape = RoundedCornerShape(metrics.swatchCorner),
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
  val dense = isDenseDensity()
  val thumbShape = RoundedCornerShape(if (dense) 6.dp else 8.dp)
  Image(
    bitmap = bitmap,
    contentDescription = contentDescription,
    contentScale = ContentScale.Crop,
    modifier =
      Modifier.size(if (dense) 32.dp else 40.dp)
        .clip(thumbShape)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, thumbShape),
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
  val dense = isDenseDensity()
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(if (dense) 2.dp else 4.dp),
  ) {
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
  val dense = isDenseDensity()
  Icon(
    imageVector = Icons.Default.Check,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(if (dense) 16.dp else 20.dp).testTag(SELECTED_CHOICE_CHECK_TAG),
  )
}
