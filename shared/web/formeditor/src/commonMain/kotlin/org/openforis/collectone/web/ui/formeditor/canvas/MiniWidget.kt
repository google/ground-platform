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
package org.openforis.collectone.web.ui.formeditor.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pentagon
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.MediaSource
import org.openforis.collectone.app.ui.text.displayLabel
import org.openforis.collectone.core.forms.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_new_feature
import org.openforis.collectone.web.resources.formeditor_add_new_item
import org.openforis.collectone.web.resources.formeditor_answer
import org.openforis.collectone.web.resources.formeditor_capture_point_gps
import org.openforis.collectone.web.resources.formeditor_capture_point_or_draw
import org.openforis.collectone.web.resources.formeditor_choose_data_table
import org.openforis.collectone.web.resources.formeditor_choose_map_layer
import org.openforis.collectone.web.resources.formeditor_more_choices
import org.openforis.collectone.web.resources.formeditor_read_only_note
import org.openforis.collectone.web.resources.formeditor_record_audio
import org.openforis.collectone.web.resources.formeditor_record_audio_or_upload
import org.openforis.collectone.web.resources.formeditor_record_video
import org.openforis.collectone.web.resources.formeditor_record_video_or_upload
import org.openforis.collectone.web.resources.formeditor_take_photo
import org.openforis.collectone.web.resources.formeditor_take_photo_or_upload
import org.openforis.collectone.web.resources.formeditor_walk_line_gps
import org.openforis.collectone.web.resources.formeditor_walk_line_or_draw
import org.openforis.collectone.web.resources.formeditor_walk_polygon_gps
import org.openforis.collectone.web.resources.formeditor_walk_polygon_or_draw
import org.openforis.collectone.web.ui.formeditor.activeLanguage
import org.openforis.collectone.web.ui.formeditor.choices.rememberChoiceImageBitmap
import org.openforis.collectone.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.web.ui.formeditor.featureNounText
import org.openforis.collectone.web.ui.formeditor.saveto.datasetIcon
import org.openforis.collectone.web.ui.formeditor.text

@Composable
internal fun MiniWidget(
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  activeLanguage: String = "en",
  defaultLanguage: String = "en",
) {
  when (question.type) {
    EditorQuestionType.TEXT -> MiniField(stringResource(Res.string.formeditor_answer), 26.dp)
    EditorQuestionType.LONG_TEXT -> MiniField(stringResource(Res.string.formeditor_answer), 52.dp)
    EditorQuestionType.NUMBER -> MiniField(if (question.decimalPlaces <= 0) "123" else "1.5", 26.dp)
    EditorQuestionType.DATE -> MiniField("YYYY-MM-DD", 26.dp, Icons.Outlined.DateRange)
    EditorQuestionType.SELECT_ONE,
    EditorQuestionType.SELECT_MULTIPLE ->
      MiniSelectChoices(
        question = question,
        datasets = datasets,
        activeLanguage = activeLanguage,
        defaultLanguage = defaultLanguage,
      )
    EditorQuestionType.LOCATION,
    EditorQuestionType.LINE,
    EditorQuestionType.POLYGON -> MiniGeometryPlaceholder(question)
    EditorQuestionType.PHOTO,
    EditorQuestionType.VIDEO,
    EditorQuestionType.AUDIO -> MiniMediaPlaceholder(question)
    EditorQuestionType.NOTE -> MiniNoteWidget()
  }
}

@Composable
private fun MiniGeometryPlaceholder(question: EditorQuestion) {
  when (question.type) {
    EditorQuestionType.LOCATION ->
      MiniPlaceholder(
        geometryPlaceholderText(
          question,
          Res.string.formeditor_capture_point_gps,
          Res.string.formeditor_capture_point_or_draw,
        ),
        Icons.Outlined.LocationOn,
      )
    EditorQuestionType.LINE ->
      MiniPlaceholder(
        geometryPlaceholderText(
          question,
          Res.string.formeditor_walk_line_gps,
          Res.string.formeditor_walk_line_or_draw,
        ),
        Icons.Outlined.Timeline,
      )
    else ->
      MiniPlaceholder(
        geometryPlaceholderText(
          question,
          Res.string.formeditor_walk_polygon_gps,
          Res.string.formeditor_walk_polygon_or_draw,
        ),
        Icons.Outlined.Pentagon,
      )
  }
}

@Composable
private fun MiniMediaPlaceholder(question: EditorQuestion) {
  when (question.type) {
    EditorQuestionType.PHOTO ->
      MiniPlaceholder(
        mediaPlaceholderText(
          question,
          Res.string.formeditor_take_photo,
          Res.string.formeditor_take_photo_or_upload,
        ),
        Icons.Outlined.Add,
      )
    EditorQuestionType.VIDEO ->
      MiniPlaceholder(
        mediaPlaceholderText(
          question,
          Res.string.formeditor_record_video,
          Res.string.formeditor_record_video_or_upload,
        ),
        Icons.Outlined.Videocam,
      )
    else ->
      MiniPlaceholder(
        mediaPlaceholderText(
          question,
          Res.string.formeditor_record_audio,
          Res.string.formeditor_record_audio_or_upload,
        ),
        Icons.Outlined.Mic,
      )
  }
}

@Composable
private fun MiniNoteWidget() {
  val colors = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(
      Icons.Outlined.Info,
      contentDescription = null,
      tint = colors.onSurfaceVariant,
      modifier = Modifier.size(12.dp),
    )
    Spacer(Modifier.width(4.dp))
    Text(
      text = stringResource(Res.string.formeditor_read_only_note),
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurfaceVariant,
    )
  }
}

@Composable
private fun MiniSelectChoices(
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  activeLanguage: String,
  defaultLanguage: String,
) {
  val colors = MaterialTheme.colorScheme
  val round = question.type == EditorQuestionType.SELECT_ONE
  val datasetId = question.choiceDatasetId
  val dataset = datasetId?.let { id -> datasets.firstOrNull { it.id == id } }
  if (question.usesDatasetChoices) {
    MiniDatasetChoiceHeader(
      effectiveSource = question.effectiveChoiceSource(datasets),
      dataset = dataset,
      datasetId = datasetId,
    )
  }
  val previewChoices = question.resolvedChoices(datasets)
  val maxItems = if (question.usesDatasetChoices) 3 else 4
  previewChoices.take(maxItems).forEach { choice ->
    MiniChoicePreviewRow(
      choice = choice,
      round = round,
      activeLanguage = activeLanguage,
      defaultLanguage = defaultLanguage,
    )
  }
  if (previewChoices.size > maxItems) {
    Text(
      text = stringResource(Res.string.formeditor_more_choices, previewChoices.size - maxItems),
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurfaceVariant,
    )
  }
  if (question.usesDatasetChoices && question.allowAddEntity) {
    Text(
      text =
        if (dataset != null) {
          stringResource(Res.string.formeditor_add_new_feature, dataset.featureNounText())
        } else {
          stringResource(Res.string.formeditor_add_new_item)
        },
      style = MaterialTheme.typography.labelSmall,
      color = colors.primary,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun MiniDatasetChoiceHeader(
  effectiveSource: ChoiceSource,
  dataset: EditorDataset?,
  datasetId: String?,
) {
  val colors = MaterialTheme.colorScheme
  val fallbackLabel =
    stringResource(
      if (effectiveSource == ChoiceSource.DATA_TABLE) Res.string.formeditor_choose_data_table
      else Res.string.formeditor_choose_map_layer
    )
  val defaultIcon =
    if (effectiveSource == ChoiceSource.DATA_TABLE) Icons.Outlined.TableChart
    else Icons.Outlined.Layers
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      dataset?.let(::datasetIcon) ?: defaultIcon,
      contentDescription = null,
      tint = colors.primary,
      modifier = Modifier.size(12.dp),
    )
    Text(
      text = dataset?.displayLabel() ?: datasetId.orEmpty().ifBlank { fallbackLabel },
      style = MaterialTheme.typography.labelSmall,
      color = colors.primary,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun MiniChoicePreviewRow(
  choice: org.openforis.collectone.app.domain.model.editor.EditorChoice,
  round: Boolean,
  activeLanguage: String,
  defaultLanguage: String,
) {
  val colors = MaterialTheme.colorScheme
  val label = choice.displayLabel(activeLanguage, defaultLanguage).ifBlank { choice.value }
  val colorStyle =
    ChoiceImageRegistry.parseChoiceColor(choice.colorHex)?.let { choiceColor ->
      ChoiceImageRegistry.choiceOptionColorStyle(
        choiceColor = choiceColor,
        isSelected = false,
        surfaceColor = colors.surfaceContainerLow,
        onSurfaceColor = colors.onSurface,
        tintContainer = false,
      )
    }
  val indicatorShape = if (round) CircleShape else RoundedCornerShape(2.dp)
  if (colorStyle != null) {
    Surface(
      shape = RoundedCornerShape(6.dp),
      color = colorStyle.containerColor,
      border = BorderStroke(1.dp, colorStyle.borderColor),
      modifier = Modifier.fillMaxWidth().testTag("preview-choice-color-card-${choice.value}"),
    ) {
      Row(
        modifier = Modifier.heightIn(min = 22.dp).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(10.dp).border(1.5.dp, colorStyle.accentStripeColor, indicatorShape)
        )
        Spacer(Modifier.width(5.dp))
        Box(
          modifier =
            Modifier.size(10.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(colorStyle.swatchColor)
              .border(1.dp, colorStyle.swatchBorderColor, RoundedCornerShape(3.dp))
        )
        Spacer(Modifier.width(5.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Medium,
          color = colorStyle.contentColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  } else {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(modifier = Modifier.size(10.dp).border(1.5.dp, colors.primary, indicatorShape))
      Spacer(Modifier.width(6.dp))
      choice.image?.let { image ->
        rememberChoiceImageBitmap(image)?.let { bitmap ->
          Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(14.dp).clip(RoundedCornerShape(2.dp)),
          )
          Spacer(Modifier.width(4.dp))
        }
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun MiniField(
  placeholder: String,
  height: Dp,
  icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .height(height)
        .border(1.dp, colors.outline, RoundedCornerShape(4.dp))
        .padding(horizontal = 6.dp, vertical = 4.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = placeholder,
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    if (icon != null) {
      Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.size(12.dp),
        tint = colors.onSurfaceVariant,
      )
    }
  }
}

/**
 * Caption of a geometry question's mini widget: [gpsOnly] when locked to GPS, or [gpsOrMap] (the
 * map alternative) when collectors may also draw on the map.
 */
@Composable
private fun geometryPlaceholderText(
  question: EditorQuestion,
  gpsOnly: StringResource,
  gpsOrMap: StringResource,
): String =
  when (question.capture) {
    GeometryCapture.GPS_ONLY -> stringResource(gpsOnly)
    GeometryCapture.GPS_OR_MAP -> stringResource(gpsOrMap)
  }

/**
 * Caption of a media question's mini widget: [captureOnly] when collectors must capture a fresh
 * file, or [captureOrUpload] (the upload alternative) when they may also pick one from their
 * device.
 */
@Composable
private fun mediaPlaceholderText(
  question: EditorQuestion,
  captureOnly: StringResource,
  captureOrUpload: StringResource,
): String =
  when (question.mediaSource) {
    MediaSource.CAPTURE_ONLY -> stringResource(captureOnly)
    MediaSource.CAPTURE_OR_UPLOAD -> stringResource(captureOrUpload)
  }

@Composable
private fun MiniPlaceholder(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
  val colors = MaterialTheme.colorScheme
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .height(64.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(colors.surfaceVariant),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      icon,
      contentDescription = null,
      tint = colors.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
    Text(text = text, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
  }
}
