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
package org.openforis.collectone.ui.compact

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.ValidationStatus
import org.openforis.collectone.ui.CompactGeometryInput
import org.openforis.collectone.ui.ControlWidget
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.FormVariant
import org.openforis.collectone.ui.FormWizardStep
import org.openforis.collectone.ui.LocalFormVariant
import org.openforis.collectone.ui.MapDrawingRequestWidget
import org.openforis.collectone.ui.MapDrawingUnfinishedError
import org.openforis.collectone.ui.VariantIncompatibleQuestionWarning
import org.openforis.collectone.ui.breadcrumbsWithinEntry
import org.openforis.collectone.ui.choice.ChoiceColorPillsRow
import org.openforis.collectone.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.ui.fieldValueDisplayText
import org.openforis.collectone.ui.hintTextForVariant
import org.openforis.collectone.ui.incompatibleQuestionTypeForVariant
import org.openforis.collectone.ui.isDenseDensity
import org.openforis.collectone.ui.mapDrawingKindOf
import org.openforis.collectone.ui.questionLabel
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_collapse_question
import org.openforis.collectone.ui.resources.forms_expand_question
import org.openforis.collectone.ui.resources.forms_required_label
import org.openforis.collectone.ui.resources.forms_skip
import org.openforis.collectone.ui.resources.forms_status_not_answered
import org.openforis.collectone.ui.resources.forms_status_skipped

/**
 * One collapsible question card of the compact layout. The header row holds the status icon, the
 * question label (with `*` when required), and a chevron; the body holds the hint, the input widget
 * ([ControlWidget]), validation errors, and the optional **Skip** action.
 *
 * Clicking the header runs [onHeaderClick] (by default [onToggle]); the chevron always toggles.
 * Hosts that use a click to select the question (the Form designer) pass their own [onHeaderClick].
 * Both the header row and its chevron button are excluded from keyboard `Tab` / `Shift+Tab`
 * traversal (`canFocus = false`) so collectors step directly between answer inputs while retaining
 * pointer click, hover cursor, and accessibility semantics.
 */
@Composable
fun CompactQuestionCard(
  step: FormWizardStep.QuestionStep,
  controller: FormRunnerViewModel,
  status: CompactQuestionStatus,
  expanded: Boolean,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
  questionNumber: Int? = null,
  onHeaderClick: () -> Unit = onToggle,
  onSkip: (() -> Unit)? = null,
  readOnly: Boolean = false,
  isSelected: Boolean = false,
  showValidationErrors: Boolean = false,
  geometryInput: CompactGeometryInput = CompactGeometryInput.Device,
  variant: FormVariant = LocalFormVariant.current,
) {
  val colors = MaterialTheme.colorScheme
  val control = step.control
  val fieldState = control.fieldState
  val incompatibleType = incompatibleQuestionTypeForVariant(control, variant)
  val hintText = hintTextForVariant(control, variant)
  val mapDrawing =
    (geometryInput as? CompactGeometryInput.MapDrawing)?.takeIf {
      !fieldState.isReadOnly && mapDrawingKindOf(fieldState.dataType) != null
    }
  val isEarth = variant == FormVariant.GOOGLE_EARTH
  val borderColor =
    when {
      isSelected -> colors.primary
      status == CompactQuestionStatus.INVALID -> colors.error
      else -> colors.outlineVariant
    }

  val cardContent: @Composable () -> Unit = {
    CompactQuestionHeader(
      step = step,
      status = status,
      expanded = expanded,
      questionNumber = questionNumber,
      isIncompatible = incompatibleType != null,
      flatStyle = isEarth,
      onHeaderClick = onHeaderClick,
      onToggle = onToggle,
    )
    if (expanded) {
      CompactQuestionBody(
        control = control,
        controller = controller,
        hintText = hintText,
        incompatibleType = incompatibleType,
        mapDrawing = mapDrawing,
        readOnly = readOnly,
        showValidationErrors = showValidationErrors,
        onSkip = onSkip,
        variant = variant,
      )
    }
  }

  if (isEarth) {
    Column(
      modifier =
        modifier
          .fillMaxWidth()
          .animateContentSize()
          .then(
            if (isSelected) {
              Modifier.background(
                color = colors.primaryContainer.copy(alpha = 0.25f),
                shape = MaterialTheme.shapes.small,
              )
            } else {
              Modifier
            }
          )
          .testTag("compact_question_flat")
    ) {
      cardContent()
    }
  } else {
    OutlinedCard(
      modifier = modifier.fillMaxWidth().animateContentSize().testTag("compact_question_card"),
      shape = MaterialTheme.shapes.medium,
      colors = CardDefaults.outlinedCardColors(containerColor = colors.surfaceContainerLowest),
      border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) { cardContent() }
    }
  }
}

private data class QuestionHeaderMetrics(
  val startPadding: Dp,
  val endPadding: Dp,
  val verticalPadding: Dp,
  val spacing: Dp,
  val statusIconSize: Dp,
  val toggleButtonSize: Dp,
  val toggleIconSize: Dp,
)

private val DefaultQuestionHeaderMetrics =
  QuestionHeaderMetrics(
    startPadding = 10.dp,
    endPadding = 4.dp,
    verticalPadding = 8.dp,
    spacing = 8.dp,
    statusIconSize = 20.dp,
    toggleButtonSize = 32.dp,
    toggleIconSize = 20.dp,
  )

private val DenseQuestionHeaderMetrics =
  QuestionHeaderMetrics(
    startPadding = 0.dp,
    endPadding = 0.dp,
    verticalPadding = 4.dp,
    spacing = 8.dp,
    statusIconSize = 18.dp,
    toggleButtonSize = 28.dp,
    toggleIconSize = 20.dp,
  )

@Composable
private fun CompactQuestionHeader(
  step: FormWizardStep.QuestionStep,
  status: CompactQuestionStatus,
  expanded: Boolean,
  questionNumber: Int?,
  isIncompatible: Boolean,
  flatStyle: Boolean,
  onHeaderClick: () -> Unit,
  onToggle: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val metrics = if (isDenseDensity()) DenseQuestionHeaderMetrics else DefaultQuestionHeaderMetrics
  val fieldState = step.control.fieldState
  // Skip the question card heading row (and its collapse/expand chevron below) during Tab /
  // Shift+Tab keyboard traversal so collectors move directly between answer inputs. Pointer clicks,
  // hover cursor styling, and accessibility click semantics remain intact.
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .focusProperties { canFocus = false }
        .clickable(onClick = onHeaderClick)
        .padding(
          start = metrics.startPadding,
          end = metrics.endPadding,
          top = metrics.verticalPadding,
          bottom = metrics.verticalPadding,
        ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(metrics.spacing),
  ) {
    CompactStatusIcon(
      status = status,
      size = metrics.statusIconSize,
      questionNumber = questionNumber,
    )
    Column(modifier = Modifier.weight(1f)) {
      // Inside a repeat entry the entry's frame names it, so only a group within the entry (if any)
      // is worth repeating on the card.
      val contextLabel = breadcrumbsWithinEntry(step.breadcrumbs, step.repeatContext).lastOrNull()
      if (contextLabel != null) {
        Text(
          text = contextLabel,
          style = MaterialTheme.typography.labelSmall,
          color = colors.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text =
          if (fieldState.isRequired && !isIncompatible) {
            stringResource(Res.string.forms_required_label, step.questionLabel)
          } else {
            step.questionLabel
          },
        style =
          if (flatStyle) {
            MaterialTheme.typography.bodyMedium
          } else {
            MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
          },
        color = colors.onSurface,
        maxLines = if (expanded) Int.MAX_VALUE else 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (!expanded) {
        CompactCollapsedSummary(control = step.control, status = status, flatStyle = flatStyle)
      }
    }
    IconButton(
      onClick = onToggle,
      modifier = Modifier.size(metrics.toggleButtonSize).focusProperties { canFocus = false },
    ) {
      Icon(
        imageVector =
          if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
        contentDescription =
          stringResource(
            if (expanded) Res.string.forms_collapse_question else Res.string.forms_expand_question
          ),
        tint = colors.onSurfaceVariant,
        modifier = Modifier.size(metrics.toggleIconSize),
      )
    }
  }
}

@Composable
private fun CompactCollapsedSummary(
  control: org.openforis.collectone.core.forms.model.ComponentState.ControlState,
  status: CompactQuestionStatus,
  flatStyle: Boolean,
) {
  val colors = MaterialTheme.colorScheme
  val fieldState = control.fieldState
  val selectedValues =
    fieldState.value?.list_value?.values?.mapNotNull { it.string_value }?.filter { it.isNotBlank() }
      ?: fieldState.value?.scalar_value?.string_value?.split(' ')?.filter { it.isNotBlank() }
      ?: emptyList()
  val coloredSelections =
    if (status == CompactQuestionStatus.ANSWERED) {
      ChoiceImageRegistry.resolveSelectedOptionColors(control.options, selectedValues)
    } else {
      emptyList()
    }
  if (coloredSelections.isNotEmpty()) {
    ChoiceColorPillsRow(
      items = coloredSelections,
      compact = true,
      modifier = Modifier.padding(top = 2.dp),
    )
    return
  }
  val summary =
    when (status) {
      CompactQuestionStatus.SKIPPED -> stringResource(Res.string.forms_status_skipped)
      CompactQuestionStatus.PENDING -> stringResource(Res.string.forms_status_not_answered)
      else -> fieldValueDisplayText(fieldState.value, fieldState.dataType)
    }
  Text(
    text = summary,
    style =
      if (flatStyle) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
    color =
      when (status) {
        CompactQuestionStatus.ANSWERED -> if (flatStyle) colors.onSurface else colors.primary
        CompactQuestionStatus.INVALID -> colors.error
        else -> colors.onSurfaceVariant
      },
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = if (flatStyle) Modifier.padding(top = 2.dp) else Modifier,
  )
}

private val DenseQuestionBodyPadding =
  PaddingValues(
    start =
      DenseQuestionHeaderMetrics.startPadding +
        DenseQuestionHeaderMetrics.statusIconSize +
        DenseQuestionHeaderMetrics.spacing,
    top = 4.dp,
    bottom = 4.dp,
  )

private val DefaultQuestionBodyPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp)

@Composable
private fun CompactQuestionBody(
  control: org.openforis.collectone.core.forms.model.ComponentState.ControlState,
  controller: FormRunnerViewModel,
  hintText: String?,
  incompatibleType: org.openforis.collectone.ui.IncompatibleQuestionType?,
  mapDrawing: CompactGeometryInput.MapDrawing?,
  readOnly: Boolean,
  showValidationErrors: Boolean,
  onSkip: (() -> Unit)?,
  variant: FormVariant,
) {
  val colors = MaterialTheme.colorScheme
  val dense = isDenseDensity()
  val bodyPadding = if (dense) DenseQuestionBodyPadding else DefaultQuestionBodyPadding
  Column(
    modifier = Modifier.fillMaxWidth().padding(bodyPadding),
    verticalArrangement = Arrangement.spacedBy(if (dense) 6.dp else 8.dp),
  ) {
    if (hintText != null) {
      Text(
        text = hintText,
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
      )
    }
    when {
      incompatibleType != null ->
        VariantIncompatibleQuestionWarning(
          incompatibleType = incompatibleType,
          variant = variant,
          fieldPath = control.canonicalPath,
        )
      mapDrawing != null -> {
        MapDrawingRequestWidget(
          control = control,
          controller = controller,
          host = mapDrawing.host,
          readOnly = readOnly,
        )
        if (mapDrawing.submitHeldBackPath == control.canonicalPath) {
          MapDrawingUnfinishedError(control = control, host = mapDrawing.host)
        }
      }
      readOnly -> ReadOnlyInputs { ControlWidget(control = control, controller = controller) }
      else -> ControlWidget(control = control, controller = controller)
    }
    val validation = control.fieldState.validationStatus
    if (validation is ValidationStatus.Invalid && showValidationErrors) {
      validation.errors.forEach { err ->
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = colors.error,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = err.message,
            style = MaterialTheme.typography.labelSmall,
            color = colors.error,
          )
        }
      }
    }
    if (onSkip != null) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(
          onClick = onSkip,
          modifier = if (dense) Modifier.heightIn(min = 26.dp) else Modifier,
          contentPadding =
            if (dense) PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            else PaddingValues(horizontal = 10.dp),
        ) {
          Text(
            stringResource(Res.string.forms_skip),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
  }
}

/**
 * Shows [content] dimmed and blocks every pointer event before it reaches the inputs, so a live
 * widget can be used as a faithful read-only preview.
 */
@Composable
private fun ReadOnlyInputs(content: @Composable () -> Unit) {
  Box(modifier = Modifier.fillMaxWidth()) {
    Box(modifier = Modifier.alpha(0.78f)) { content() }
    Box(
      modifier =
        Modifier.matchParentSize().pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
          }
        }
    )
  }
}
