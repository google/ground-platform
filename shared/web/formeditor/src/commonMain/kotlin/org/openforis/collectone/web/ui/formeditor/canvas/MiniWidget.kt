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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.MediaSource
import org.openforis.collectone.app.ui.common.DragAxis
import org.openforis.collectone.app.ui.text.displayLabel
import org.openforis.collectone.core.forms.media.MediaCaptureKind
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.DEFAULT_LONG_TEXT_MAX_LENGTH
import org.openforis.collectone.ui.DEFAULT_TEXT_MAX_LENGTH
import org.openforis.collectone.ui.RedoIcon
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.UndoIcon
import org.openforis.collectone.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.ui.choice.ChoiceOptionColorStyle
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.ui.geo.GeoMapStaticPreview
import org.openforis.collectone.ui.media.LockIcon
import org.openforis.collectone.ui.media.mediaKindIcon
import org.openforis.collectone.ui.resources.Res as UiRes
import org.openforis.collectone.ui.resources.forms_add_new
import org.openforis.collectone.ui.resources.forms_capture_location
import org.openforis.collectone.ui.resources.forms_capture_vertex
import org.openforis.collectone.ui.resources.forms_date_placeholder
import org.openforis.collectone.ui.resources.forms_media_capture_only
import org.openforis.collectone.ui.resources.forms_media_choose_from_device
import org.openforis.collectone.ui.resources.forms_media_kind_audio
import org.openforis.collectone.ui.resources.forms_media_kind_photo
import org.openforis.collectone.ui.resources.forms_media_kind_video
import org.openforis.collectone.ui.resources.forms_media_record_audio
import org.openforis.collectone.ui.resources.forms_media_record_video
import org.openforis.collectone.ui.resources.forms_media_take_photo
import org.openforis.collectone.ui.resources.forms_start_walking
import org.openforis.collectone.ui.resources.forms_text_char_limit_count
import org.openforis.collectone.ui.resources.forms_text_placeholder
import org.openforis.collectone.ui.resources.forms_vertex_count
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_option
import org.openforis.collectone.web.resources.formeditor_choose_data_table
import org.openforis.collectone.web.resources.formeditor_choose_map_layer
import org.openforis.collectone.web.resources.formeditor_drag_to_reorder
import org.openforis.collectone.web.resources.formeditor_more_choices
import org.openforis.collectone.web.resources.formeditor_read_only_note
import org.openforis.collectone.web.resources.formeditor_remove_choice
import org.openforis.collectone.web.ui.common.GrabPointerIcon
import org.openforis.collectone.web.ui.formeditor.QuestionFieldTarget
import org.openforis.collectone.web.ui.formeditor.choices.rememberChoiceImageBitmap
import org.openforis.collectone.web.ui.formeditor.saveto.datasetIcon

@Composable
internal fun MiniWidget(
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  activeLanguage: String = "en",
  defaultLanguage: String = "en",
  editSession: MiniInlineEditSession? = null,
) {
  when (question.type) {
    EditorQuestionType.TEXT -> MiniTextFieldPreview(question = question, multiline = false)
    EditorQuestionType.LONG_TEXT -> MiniTextFieldPreview(question = question, multiline = true)
    EditorQuestionType.NUMBER ->
      MiniOutlinedField(
        hint = if (question.decimalPlaces <= 0) "0" else "0.0",
        height = 28.dp,
        multiline = false,
      )
    EditorQuestionType.DATE ->
      MiniOutlinedField(
        hint = stringResource(UiRes.string.forms_date_placeholder),
        height = 28.dp,
        multiline = false,
        trailingIcon = Icons.Default.DateRange,
      )
    EditorQuestionType.SELECT_ONE,
    EditorQuestionType.SELECT_MULTIPLE ->
      MiniSelectChoices(
        question = question,
        datasets = datasets,
        activeLanguage = activeLanguage,
        defaultLanguage = defaultLanguage,
        editSession = editSession,
      )
    EditorQuestionType.LOCATION,
    EditorQuestionType.LINE,
    EditorQuestionType.POLYGON -> MiniGeometryPreview(question)
    EditorQuestionType.PHOTO,
    EditorQuestionType.VIDEO,
    EditorQuestionType.AUDIO -> MiniMediaCaptureCard(question)
    EditorQuestionType.NOTE -> MiniNoteWidget()
  }
}

@Composable
private fun MiniTextFieldPreview(question: EditorQuestion, multiline: Boolean) {
  val colors = MaterialTheme.colorScheme
  val defaultLimit = if (multiline) DEFAULT_LONG_TEXT_MAX_LENGTH else DEFAULT_TEXT_MAX_LENGTH
  val maxLength =
    question.validation
      ?.takeIf { it.condition == null }
      ?.max
      ?.trim()
      ?.toIntOrNull()
      ?.takeIf { it > 0 } ?: defaultLimit
  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    MiniOutlinedField(
      hint = stringResource(UiRes.string.forms_text_placeholder),
      height = if (multiline) 56.dp else 28.dp,
      multiline = multiline,
    )
    Text(
      text = stringResource(UiRes.string.forms_text_char_limit_count, 0, maxLength),
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurfaceVariant,
      maxLines = 1,
    )
  }
}

@Composable
private fun MiniOutlinedField(
  hint: String,
  height: Dp,
  multiline: Boolean,
  trailingIcon: ImageVector? = null,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .height(height)
        .border(1.dp, colors.outline, MaterialTheme.shapes.extraSmall)
        .padding(horizontal = 7.dp, vertical = if (multiline) 5.dp else 0.dp),
    verticalAlignment = if (multiline) Alignment.Top else Alignment.CenterVertically,
  ) {
    Text(
      text = hint,
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (trailingIcon != null) {
      Icon(
        imageVector = trailingIcon,
        contentDescription = null,
        modifier = Modifier.size(13.dp),
        tint = colors.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun MiniGeometryPreview(question: EditorQuestion) {
  val isPoint = question.type == EditorQuestionType.LOCATION
  val panAllowed = question.capture == GeometryCapture.GPS_OR_MAP
  Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
    if (!isPoint) {
      TonalBadge(
        text = pluralStringResource(UiRes.plurals.forms_vertex_count, 0, 0),
        tone = BadgeTone.WARNING,
      )
    }
    GeoMapStaticPreview(
      panAllowed = panAllowed,
      showStream = isPoint,
      modifier =
        Modifier.fillMaxWidth()
          .weight(1f, fill = false)
          .heightIn(min = 52.dp, max = if (isPoint) 92.dp else 76.dp),
    )
    MiniGeoActionRow(isPoint = isPoint, panAllowed = panAllowed)
  }
}

@Composable
private fun MiniGeoActionRow(isPoint: Boolean, panAllowed: Boolean) {
  val colors = MaterialTheme.colorScheme
  val actionLabel =
    when {
      isPoint -> stringResource(UiRes.string.forms_capture_location)
      panAllowed -> stringResource(UiRes.string.forms_capture_vertex)
      else -> stringResource(UiRes.string.forms_start_walking)
    }
  ScaledFontDensity(scale = 0.84f) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      listOf(UndoIcon, RedoIcon).forEach { icon ->
        Box(
          modifier = Modifier.size(19.dp).border(1.dp, colors.outlineVariant, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurface.copy(alpha = SurfaceAlphas.DISABLED),
            modifier = Modifier.size(10.dp),
          )
        }
      }
      Row(
        modifier =
          Modifier.weight(1f)
            .clip(RoundedCornerShape(50))
            .background(colors.primary)
            .padding(horizontal = 6.dp, vertical = 3.5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.LocationOn,
          contentDescription = null,
          tint = colors.onPrimary,
          modifier = Modifier.size(10.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = colors.onPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun MiniMediaCaptureCard(question: EditorQuestion) {
  val colors = MaterialTheme.colorScheme
  val kind =
    when (question.type) {
      EditorQuestionType.PHOTO -> MediaCaptureKind.PHOTO
      EditorQuestionType.VIDEO -> MediaCaptureKind.VIDEO
      else -> MediaCaptureKind.AUDIO
    }
  val titleRes =
    when (kind) {
      MediaCaptureKind.PHOTO -> UiRes.string.forms_media_kind_photo
      MediaCaptureKind.VIDEO -> UiRes.string.forms_media_kind_video
      else -> UiRes.string.forms_media_kind_audio
    }
  val actionRes =
    when (kind) {
      MediaCaptureKind.PHOTO -> UiRes.string.forms_media_take_photo
      MediaCaptureKind.VIDEO -> UiRes.string.forms_media_record_video
      else -> UiRes.string.forms_media_record_audio
    }
  val icon = mediaKindIcon(kind)
  val captureOnly = question.mediaSource == MediaSource.CAPTURE_ONLY

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    color = colors.surfaceContainerLow,
    border = BorderStroke(1.dp, colors.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(7.dp),
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      MiniMediaHeader(icon = icon, title = stringResource(titleRes), captureOnly = captureOnly)
      MiniMediaActionButtons(
        icon = icon,
        actionLabel = stringResource(actionRes),
        captureOnly = captureOnly,
      )
    }
  }
}

@Composable
private fun MiniMediaActionButtons(icon: ImageVector, actionLabel: String, captureOnly: Boolean) {
  val colors = MaterialTheme.colorScheme
  ScaledFontDensity(scale = 0.84f) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(50))
          .background(colors.primary)
          .padding(horizontal = 8.dp, vertical = 3.5.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = colors.onPrimary,
        modifier = Modifier.size(10.dp),
      )
      Spacer(Modifier.width(4.dp))
      Text(
        text = actionLabel,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = colors.onPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (!captureOnly) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .border(1.dp, colors.outline, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.5.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = stringResource(UiRes.string.forms_media_choose_from_device),
          style = MaterialTheme.typography.labelSmall,
          color = colors.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun MiniMediaHeader(icon: ImageVector, title: String, captureOnly: Boolean) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      modifier = Modifier.size(22.dp).clip(CircleShape).background(colors.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = colors.onPrimaryContainer,
        modifier = Modifier.size(13.dp),
      )
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (captureOnly) {
        Row(
          modifier =
            Modifier.clip(RoundedCornerShape(4.dp))
              .background(colors.tertiaryContainer)
              .padding(horizontal = 4.dp, vertical = 1.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Icon(
            imageVector = LockIcon,
            contentDescription = null,
            tint = colors.onTertiaryContainer,
            modifier = Modifier.size(9.dp),
          )
          Text(
            text = stringResource(UiRes.string.forms_media_capture_only),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onTertiaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun MiniNoteWidget() {
  val colors = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    color = colors.surfaceContainer,
    border = BorderStroke(1.dp, colors.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        Icons.Outlined.Info,
        contentDescription = null,
        tint = colors.onSurfaceVariant,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = stringResource(Res.string.formeditor_read_only_note),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** Visual sizing tokens for preview choice lists across mobile phone frames and web panels. */
internal data class ChoicePreviewMetrics(
  val rowMinHeight: Dp,
  val rowHorizontalPadding: Dp,
  val rowVerticalPadding: Dp,
  val staticRowVerticalPadding: Dp,
  val rowItemSpacing: Dp,
  val listSpacing: Dp,
  val thumbSize: Dp,
  val thumbCorner: Dp,
  val swatchSize: Dp,
  val swatchCorner: Dp,
  val dragIconSize: Dp,
  val deleteButtonSize: Dp,
  val deleteIconSize: Dp,
  val useBodyTextStyle: Boolean,
  val addOptionFontScale: Float,
  val maxStaticDatasetItems: Int,
  val maxStaticManualItems: Int,
)

internal val MobileChoicePreviewMetrics =
  ChoicePreviewMetrics(
    rowMinHeight = 24.dp,
    rowHorizontalPadding = 7.dp,
    rowVerticalPadding = 3.dp,
    staticRowVerticalPadding = 4.dp,
    rowItemSpacing = 4.dp,
    listSpacing = 4.dp,
    thumbSize = 16.dp,
    thumbCorner = 4.dp,
    swatchSize = 12.dp,
    swatchCorner = 3.dp,
    dragIconSize = 13.dp,
    deleteButtonSize = 18.dp,
    deleteIconSize = 12.dp,
    useBodyTextStyle = false,
    addOptionFontScale = 0.88f,
    maxStaticDatasetItems = 2,
    maxStaticManualItems = 3,
  )

internal val WebChoicePreviewMetrics =
  ChoicePreviewMetrics(
    rowMinHeight = 36.dp,
    rowHorizontalPadding = 10.dp,
    rowVerticalPadding = 6.dp,
    staticRowVerticalPadding = 7.dp,
    rowItemSpacing = 8.dp,
    listSpacing = 6.dp,
    thumbSize = 24.dp,
    thumbCorner = 6.dp,
    swatchSize = 18.dp,
    swatchCorner = 5.dp,
    dragIconSize = 16.dp,
    deleteButtonSize = 22.dp,
    deleteIconSize = 14.dp,
    useBodyTextStyle = true,
    addOptionFontScale = 1f,
    maxStaticDatasetItems = 3,
    maxStaticManualItems = 4,
  )

@Composable
internal fun MiniSelectChoices(
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  activeLanguage: String,
  defaultLanguage: String,
  editSession: MiniInlineEditSession?,
  metrics: ChoicePreviewMetrics = MobileChoicePreviewMetrics,
  scrollable: Boolean = true,
  onDraggingChange: (Boolean) -> Unit = {},
) {
  if (!question.usesDatasetChoices && editSession != null) {
    MiniEditableManualChoices(
      question = question,
      activeLanguage = activeLanguage,
      defaultLanguage = defaultLanguage,
      editSession = editSession,
      metrics = metrics,
      scrollable = scrollable,
      onDraggingChange = onDraggingChange,
    )
  } else {
    MiniStaticSelectChoices(
      question = question,
      datasets = datasets,
      activeLanguage = activeLanguage,
      defaultLanguage = defaultLanguage,
      metrics = metrics,
    )
  }
}

@Composable
private fun MiniStaticSelectChoices(
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  activeLanguage: String,
  defaultLanguage: String,
  metrics: ChoicePreviewMetrics,
) {
  val colors = MaterialTheme.colorScheme
  val datasetId = question.choiceDatasetId
  val dataset = datasetId?.let { id -> datasets.firstOrNull { it.id == id } }
  val previewChoices = question.resolvedChoices(datasets)
  val maxItems =
    if (question.usesDatasetChoices) metrics.maxStaticDatasetItems else metrics.maxStaticManualItems

  Column(verticalArrangement = Arrangement.spacedBy(metrics.listSpacing)) {
    if (question.usesDatasetChoices) {
      MiniDatasetChoiceHeader(
        effectiveSource = question.effectiveChoiceSource(datasets),
        dataset = dataset,
        datasetId = datasetId,
      )
    }
    previewChoices.take(maxItems).forEach { choice ->
      MiniChoiceCardRow(
        choice = choice,
        activeLanguage = activeLanguage,
        defaultLanguage = defaultLanguage,
        metrics = metrics,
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
      MiniAddInlineChoiceButton(fontScale = metrics.addOptionFontScale)
    }
  }
}

@Composable
private fun MiniEditableManualChoices(
  question: EditorQuestion,
  activeLanguage: String,
  defaultLanguage: String,
  editSession: MiniInlineEditSession,
  metrics: ChoicePreviewMetrics,
  scrollable: Boolean,
  onDraggingChange: (Boolean) -> Unit,
) {
  val density = LocalDensity.current
  val choiceDrag = remember(question.key) { DragReorderState() }
  val scrollState = rememberScrollState()
  var rowHeightPx by remember(question.key) { mutableFloatStateOf(0f) }
  val spacingPx = with(density) { metrics.listSpacing.toPx() }
  val defaultRowHeightPx = with(density) { (metrics.rowMinHeight + 2.dp).toPx() }
  val choicePitchPx = (if (rowHeightPx > 0f) rowHeightPx else defaultRowHeightPx) + spacingPx
  val activeChoiceTarget = editSession.activeTarget as? MiniInlineEditTarget.Choice

  LaunchedEffect(choiceDrag.isDragging) { onDraggingChange(choiceDrag.isDragging) }
  DisposableEffect(question.key) { onDispose { onDraggingChange(false) } }
  LaunchedEffect(scrollable, question.choices.size, activeChoiceTarget?.index) {
    val targetIndex = activeChoiceTarget?.index
    val scrollToLast =
      targetIndex != null && targetIndex >= 0 && targetIndex == question.choices.lastIndex
    if (scrollable && scrollToLast) {
      scrollState.scrollTo(scrollState.maxValue)
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(metrics.listSpacing)) {
    val rowsModifier =
      if (scrollable) {
        Modifier.fillMaxWidth()
          .weight(1f, fill = false)
          .verticalScroll(scrollState, enabled = !choiceDrag.isDragging)
      } else {
        Modifier.fillMaxWidth()
      }
    Column(
      modifier = rowsModifier,
      verticalArrangement = Arrangement.spacedBy(metrics.listSpacing),
    ) {
      question.choices.forEachIndexed { index, choice ->
        MiniEditableChoiceCardRow(
          choiceKey = "${question.key}:$index",
          index = index,
          count = question.choices.size,
          choice = choice,
          activeLanguage = activeLanguage,
          defaultLanguage = defaultLanguage,
          choiceDrag = choiceDrag,
          choicePitchPx = choicePitchPx,
          editSession = editSession,
          metrics = metrics,
          onMeasuredHeight = { height -> if (height > 0f) rowHeightPx = height },
        )
      }
    }
    val showAddOption = editSession.isCardHovered || choiceDrag.isDragging
    val addOptionClick: () -> Unit = {
      val newIndex = question.choices.size
      editSession.actions.onAddChoice()
      editSession.onStartEdit(MiniInlineEditTarget.Choice(newIndex), true)
    }
    if (scrollable) {
      if (showAddOption) {
        MiniHoverAddOptionButton(
          fontScale = metrics.addOptionFontScale,
          compact = false,
          onClick = addOptionClick,
        )
      }
    } else {
      // Fixed-height slot prevents cards below in a vertical stack from shifting on hover.
      Box(
        modifier = Modifier.fillMaxWidth().height(26.dp),
        contentAlignment = Alignment.Center,
      ) {
        if (showAddOption) {
          MiniHoverAddOptionButton(
            fontScale = metrics.addOptionFontScale,
            compact = true,
            onClick = addOptionClick,
          )
        }
      }
    }
  }
}

@Composable
private fun choiceCardBorder(
  isDragged: Boolean,
  isRowHovered: Boolean,
  isEditing: Boolean,
  isPanelFocused: Boolean,
  colorStyle: ChoiceOptionColorStyle?,
): BorderStroke {
  val colors = MaterialTheme.colorScheme
  val hoveredBorder = isRowHovered && !isEditing
  val borderColor =
    when {
      isDragged || isPanelFocused -> colors.primary
      hoveredBorder -> colorStyle?.borderColor ?: colors.primary.copy(alpha = 0.65f)
      else -> colorStyle?.borderColor ?: colors.outlineVariant
    }
  val baseWidth = colorStyle?.borderWidth ?: 1.dp
  val width =
    when {
      isDragged || isPanelFocused || hoveredBorder -> maxOf(baseWidth, 1.5.dp)
      else -> baseWidth
    }
  return BorderStroke(width = width, color = borderColor)
}

private fun choiceCardTestTag(
  choice: EditorChoice,
  index: Int,
  isPanelFocused: Boolean,
  colorStyle: ChoiceOptionColorStyle?,
): Modifier =
  when {
    isPanelFocused -> Modifier.testTag("synced-canvas-field-choice-$index")
    colorStyle != null -> Modifier.testTag("preview-choice-color-card-${choice.value}")
    else -> Modifier
  }

private fun choiceCardDragModifier(
  enabled: Boolean,
  choiceDrag: DragReorderState,
  choiceKey: String,
  index: Int,
  count: Int,
  choicePitchPx: Float,
  editSession: MiniInlineEditSession,
): Modifier =
  if (enabled) {
    Modifier.dragToReorder(
      state = choiceDrag,
      key = choiceKey,
      index = index,
      count = count,
      pitchPx = choicePitchPx,
      axis = DragAxis.VERTICAL,
      onMove = { _, toIndex ->
        editSession.onClearEdit()
        editSession.actions.onMoveChoice(index, toIndex)
      },
    )
  } else {
    Modifier
  }

@Composable
private fun MiniEditableChoiceCardRow(
  choiceKey: String,
  index: Int,
  count: Int,
  choice: EditorChoice,
  activeLanguage: String,
  defaultLanguage: String,
  choiceDrag: DragReorderState,
  choicePitchPx: Float,
  editSession: MiniInlineEditSession,
  metrics: ChoicePreviewMetrics,
  onMeasuredHeight: (Float) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val colorStyle = choiceCardColorStyle(choice)
  var isRowHovered by remember { mutableStateOf(false) }
  val isEditing = editSession.activeTarget == MiniInlineEditTarget.Choice(index)
  val isPanelFocused = editSession.panelFocusedTarget == QuestionFieldTarget.Choice(index)
  val isDragged = choiceDrag.draggingKey == choiceKey
  val bringIntoView = remember(choiceKey) { BringIntoViewRequester() }
  LaunchedEffect(isPanelFocused, isEditing) {
    if (isPanelFocused || isEditing) bringIntoView.bringIntoView()
  }
  val shift by
    animateFloatAsState(
      targetValue = choiceDrag.shiftFor(index) * choicePitchPx,
      animationSpec = if (choiceDrag.isDragging) spring() else snap(),
    )
  val dragModifier =
    choiceCardDragModifier(
      enabled = !isEditing && count > 1,
      choiceDrag = choiceDrag,
      choiceKey = choiceKey,
      index = index,
      count = count,
      choicePitchPx = choicePitchPx,
      editSession = editSession,
    )

  Surface(
    shape = MaterialTheme.shapes.small,
    color = colorStyle?.containerColor ?: colors.surfaceContainerLow,
    border = choiceCardBorder(isDragged, isRowHovered, isEditing, isPanelFocused, colorStyle),
    modifier =
      Modifier.fillMaxWidth()
        .bringIntoViewRequester(bringIntoView)
        .onGloballyPositioned { coords -> onMeasuredHeight(coords.size.height.toFloat()) }
        .zIndex(if (isDragged) 1f else 0f)
        .graphicsLayer {
          translationY = if (isDragged) choiceDrag.offset else shift
          shadowElevation = if (isDragged) 4.dp.toPx() else 0f
        }
        .trackHover { isRowHovered = it }
        .then(dragModifier)
        .then(choiceCardTestTag(choice, index, isPanelFocused, colorStyle)),
  ) {
    MiniEditableChoiceRowContent(
      index = index,
      choice = choice,
      activeLanguage = activeLanguage,
      defaultLanguage = defaultLanguage,
      colorStyle = colorStyle,
      isEditing = isEditing,
      isPanelFocused = isPanelFocused,
      isDragged = isDragged,
      showDragHandle = !isEditing && count > 1 && (isRowHovered || isDragged),
      showDeleteButton = !isEditing && isRowHovered && !choiceDrag.isDragging,
      editSession = editSession,
      metrics = metrics,
    )
  }
}

@Composable
private fun MiniEditableChoiceRowContent(
  index: Int,
  choice: EditorChoice,
  activeLanguage: String,
  defaultLanguage: String,
  colorStyle: ChoiceOptionColorStyle?,
  isEditing: Boolean,
  isPanelFocused: Boolean,
  isDragged: Boolean,
  showDragHandle: Boolean,
  showDeleteButton: Boolean,
  editSession: MiniInlineEditSession,
  metrics: ChoicePreviewMetrics,
) {
  val colors = MaterialTheme.colorScheme
  val rawLabel = choice.displayLabel(activeLanguage, defaultLanguage)
  val displayLabel = rawLabel.ifBlank { choice.value }
  val baseTextStyle =
    if (metrics.useBodyTextStyle) MaterialTheme.typography.bodySmall
    else MaterialTheme.typography.labelSmall
  Row(
    modifier =
      Modifier.heightIn(min = metrics.rowMinHeight)
        .padding(horizontal = metrics.rowHorizontalPadding, vertical = metrics.rowVerticalPadding),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(metrics.rowItemSpacing),
  ) {
    MiniChoiceLeadingVisual(choice = choice, colorStyle = colorStyle, metrics = metrics)
    MiniInlineEditableText(
      value = rawLabel,
      displayText = displayLabel,
      emptyPrompt = choice.value,
      textStyle =
        baseTextStyle.copy(
          fontWeight = if (colorStyle != null) FontWeight.SemiBold else FontWeight.Medium
        ),
      textColor = colorStyle?.contentColor ?: colors.onSurface,
      maxLines = 1,
      enabled = true,
      editing = isEditing,
      singleLine = true,
      selectAllOnFocus = editSession.selectAllOnStart,
      showHoverOutline = false,
      highlighted = isPanelFocused,
      onStartEditing = { editSession.onStartEdit(MiniInlineEditTarget.Choice(index), false) },
      onValueChange = { editSession.actions.onUpdateChoiceLabel(index, it) },
      onStopEditing = { editSession.onStopEdit(MiniInlineEditTarget.Choice(index)) },
      modifier = Modifier.weight(1f),
    )
    if (showDragHandle) {
      Icon(
        imageVector = Icons.Outlined.DragIndicator,
        contentDescription = stringResource(Res.string.formeditor_drag_to_reorder),
        tint = if (isDragged) colors.primary else colors.onSurfaceVariant,
        modifier = Modifier.size(metrics.dragIconSize).pointerHoverIcon(GrabPointerIcon),
      )
    }
    if (showDeleteButton) {
      MiniChoiceDeleteButton(
        buttonSize = metrics.deleteButtonSize,
        iconSize = metrics.deleteIconSize,
        onClick = {
          editSession.onClearEdit()
          editSession.actions.onRemoveChoice(index)
        },
      )
    }
  }
}

@Composable
private fun MiniChoiceDeleteButton(buttonSize: Dp, iconSize: Dp, onClick: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val hoverSource = remember { MutableInteractionSource() }
  val isHovered by hoverSource.collectIsHoveredAsState()
  Box(
    modifier =
      Modifier.size(buttonSize)
        .clip(CircleShape)
        .background(if (isHovered) colors.errorContainer.copy(alpha = 0.65f) else Color.Transparent)
        .hoverable(hoverSource)
        .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.Default.Close,
      contentDescription = stringResource(Res.string.formeditor_remove_choice),
      tint = if (isHovered) colors.error else colors.onSurfaceVariant,
      modifier = Modifier.size(iconSize),
    )
  }
}

@Composable
private fun MiniHoverAddOptionButton(fontScale: Float, compact: Boolean, onClick: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val hoverSource = remember { MutableInteractionSource() }
  val isHovered by hoverSource.collectIsHoveredAsState()
  val shape = MaterialTheme.shapes.small
  val verticalPadding = if (compact || fontScale < 1f) 3.dp else 4.dp
  val iconSize = if (fontScale < 1f) 11.dp else 13.dp
  ScaledFontDensity(scale = fontScale) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(shape)
          .background(
            if (isHovered) colors.primaryContainer.copy(alpha = 0.45f)
            else colors.surfaceContainerLow.copy(alpha = 0.7f)
          )
          .border(1.dp, colors.primary.copy(alpha = if (isHovered) 0.75f else 0.4f), shape)
          .hoverable(hoverSource)
          .clickable(onClick = onClick)
          .padding(horizontal = 8.dp, vertical = verticalPadding),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Default.Add,
        contentDescription = null,
        tint = colors.primary,
        modifier = Modifier.size(iconSize),
      )
      Spacer(Modifier.width(4.dp))
      Text(
        text = stringResource(Res.string.formeditor_add_option),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = colors.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun MiniAddInlineChoiceButton(fontScale: Float = 0.84f) {
  val colors = MaterialTheme.colorScheme
  ScaledFontDensity(scale = fontScale) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(50))
          .border(1.dp, colors.outline, RoundedCornerShape(50))
          .padding(horizontal = 8.dp, vertical = if (fontScale < 1f) 2.5.dp else 4.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Default.Add,
        contentDescription = null,
        tint = colors.primary,
        modifier = Modifier.size(if (fontScale < 1f) 10.dp else 13.dp),
      )
      Spacer(Modifier.width(3.dp))
      Text(
        text = stringResource(UiRes.string.forms_add_new),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = colors.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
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
private fun choiceCardColorStyle(choice: EditorChoice) =
  ChoiceImageRegistry.parseChoiceColor(choice.colorHex)?.let { choiceColor ->
    val colors = MaterialTheme.colorScheme
    ChoiceImageRegistry.choiceOptionColorStyle(
      choiceColor = choiceColor,
      isSelected = false,
      surfaceColor = colors.surfaceContainerLow,
      onSurfaceColor = colors.onSurface,
      tintContainer = false,
    )
  }

@Composable
private fun MiniChoiceLeadingVisual(
  choice: EditorChoice,
  colorStyle: ChoiceOptionColorStyle?,
  metrics: ChoicePreviewMetrics,
) {
  val colors = MaterialTheme.colorScheme
  choice.image?.let { image ->
    rememberChoiceImageBitmap(image)?.let { bitmap ->
      val thumbShape = RoundedCornerShape(metrics.thumbCorner)
      Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier =
          Modifier.size(metrics.thumbSize)
            .clip(thumbShape)
            .border(1.dp, colors.outlineVariant, thumbShape),
      )
    }
  }
  if (colorStyle != null) {
    val swatchShape = RoundedCornerShape(metrics.swatchCorner)
    Box(
      modifier =
        Modifier.size(metrics.swatchSize)
          .clip(swatchShape)
          .background(colorStyle.swatchColor)
          .border(1.dp, colorStyle.swatchBorderColor, swatchShape)
    )
  }
}

/** Matches mobile `ChoiceCardRow`: an outlined card row without radio or checkbox rings. */
@Composable
private fun MiniChoiceCardRow(
  choice: EditorChoice,
  activeLanguage: String,
  defaultLanguage: String,
  metrics: ChoicePreviewMetrics,
) {
  val colors = MaterialTheme.colorScheme
  val label = choice.displayLabel(activeLanguage, defaultLanguage).ifBlank { choice.value }
  val colorStyle = choiceCardColorStyle(choice)
  val baseTextStyle =
    if (metrics.useBodyTextStyle) MaterialTheme.typography.bodySmall
    else MaterialTheme.typography.labelSmall
  Surface(
    shape = MaterialTheme.shapes.small,
    color = colorStyle?.containerColor ?: colors.surfaceContainerLow,
    border =
      BorderStroke(
        width = colorStyle?.borderWidth ?: 1.dp,
        color = colorStyle?.borderColor ?: colors.outlineVariant,
      ),
    modifier =
      Modifier.fillMaxWidth()
        .then(
          if (colorStyle != null) Modifier.testTag("preview-choice-color-card-${choice.value}")
          else Modifier
        ),
  ) {
    Row(
      modifier =
        Modifier.heightIn(min = metrics.rowMinHeight)
          .padding(
            horizontal = metrics.rowHorizontalPadding,
            vertical = metrics.staticRowVerticalPadding,
          ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(metrics.rowItemSpacing),
    ) {
      MiniChoiceLeadingVisual(choice = choice, colorStyle = colorStyle, metrics = metrics)
      Text(
        text = label,
        style = baseTextStyle,
        fontWeight = if (colorStyle != null) FontWeight.SemiBold else FontWeight.Medium,
        color = colorStyle?.contentColor ?: colors.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
