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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_always_shown
import org.openforis.collectone.web.resources.formeditor_drag_to_reorder
import org.openforis.collectone.web.resources.formeditor_has_issues
import org.openforis.collectone.web.resources.formeditor_linked_to_standard_field
import org.openforis.collectone.web.resources.formeditor_question_number_badge
import org.openforis.collectone.web.resources.formeditor_question_type_required
import org.openforis.collectone.web.ui.common.GrabPointerIcon
import org.openforis.collectone.web.ui.formeditor.activeLanguage
import org.openforis.collectone.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.questionTypeIcon
import org.openforis.collectone.web.ui.formeditor.text
import org.openforis.collectone.web.ui.formeditor.validationSummaryText

@Composable
internal fun ScreenPreviewCard(
  index: Int,
  question: EditorQuestion,
  form: EditorForm,
  datasets: List<EditorDataset>,
  isSelected: Boolean,
  hasIssues: Boolean,
  isDragged: Boolean,
  onClick: () -> Unit,
  isLinked: Boolean = false,
  showDragHandle: Boolean = true,
  activeLanguage: String = "en",
  defaultLanguage: String = "en",
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  var isHovered by remember { mutableStateOf(false) }
  val isHoverHighlighted = isHovered && !isSelected && !isDragged
  // Subtle selection using AppTheme's muted secondary roles (the same treatment as selected
  // list rows elsewhere in the app) rather than the bright primaryContainer accent.
  // Hovering the card body highlights the entire card and shows a pointer cursor (click to select),
  // while hovering the drag handle icon shows an open-hand grab cursor (drag to reorder); active
  // dragging switches the whole canvas to a closed-hand grabbing cursor.
  OutlinedCard(
    onClick = onClick,
    modifier = modifier.width(CardWidth).height(CardHeight).trackHover { isHovered = it },
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.outlinedCardColors(
        containerColor =
          when {
            isSelected -> colors.secondaryContainer
            isHoverHighlighted -> colors.secondaryContainer.copy(alpha = 0.28f)
            else -> colors.surface
          },
        contentColor = if (isSelected) colors.onSecondaryContainer else colors.onSurface,
      ),
    border =
      BorderStroke(
        width = if (isSelected || isDragged || isHoverHighlighted) 2.dp else 1.dp,
        color =
          screenPreviewBorderColor(
            isDragged = isDragged,
            hasIssues = hasIssues,
            isSelected = isSelected,
            isHoverHighlighted = isHoverHighlighted,
          ),
      ),
  ) {
    Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
      ScreenPreviewCardHeader(
        index = index,
        question = question,
        form = form,
        isSelected = isSelected,
        isDragged = isDragged,
        isLinked = isLinked,
        hasIssues = hasIssues,
        showDragHandle = showDragHandle,
      )
      ScreenPreviewRelevanceLabel(
        form = form,
        question = question,
        datasets = datasets,
        isSelected = isSelected,
      )

      MiniScreen(
        question = question,
        formTitle = form.title,
        datasets = datasets,
        stepIndex = index,
        totalQuestions = form.questions.size,
        section = if (question.sectionId.isNotBlank()) form.section(question.sectionId) else null,
        activeLanguage = activeLanguage,
        defaultLanguage = defaultLanguage,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      )

      ScreenPreviewCardFooter(question = question, isSelected = isSelected)
    }
  }
}

private fun Modifier.trackHover(onHoveredChange: (Boolean) -> Unit): Modifier =
  pointerInput(Unit) {
    awaitPointerEventScope {
      while (true) {
        when (awaitPointerEvent().type) {
          PointerEventType.Enter -> onHoveredChange(true)
          PointerEventType.Exit -> onHoveredChange(false)
        }
      }
    }
  }

@Composable
private fun ScreenPreviewRelevanceLabel(
  form: EditorForm,
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  isSelected: Boolean,
) {
  val colors = MaterialTheme.colorScheme
  val isConditionallyShown = form.isShownConditionally(question)
  Text(
    text =
      form.describeRelevance(question, datasets)
        ?: stringResource(Res.string.formeditor_always_shown),
    style = MaterialTheme.typography.labelSmall,
    color =
      when {
        isSelected -> colors.onSecondaryContainer
        isConditionallyShown -> colors.primary
        else -> colors.onSurfaceVariant
      },
    fontWeight = if (isConditionallyShown) FontWeight.Bold else FontWeight.Normal,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
  )
}

@Composable
private fun screenPreviewBorderColor(
  isDragged: Boolean,
  hasIssues: Boolean,
  isSelected: Boolean,
  isHoverHighlighted: Boolean,
): androidx.compose.ui.graphics.Color {
  val colors = MaterialTheme.colorScheme
  return when {
    isDragged -> colors.outline
    hasIssues -> colors.error
    isSelected -> colors.secondary
    isHoverHighlighted -> colors.primary.copy(alpha = 0.65f)
    else -> colors.outlineVariant
  }
}

@Composable
private fun ScreenPreviewCardHeader(
  index: Int,
  question: EditorQuestion,
  form: EditorForm,
  isSelected: Boolean,
  isDragged: Boolean,
  isLinked: Boolean,
  hasIssues: Boolean,
  showDragHandle: Boolean,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (showDragHandle) {
      Icon(
        Icons.Outlined.DragIndicator,
        contentDescription = stringResource(Res.string.formeditor_drag_to_reorder),
        tint =
          when {
            isSelected -> colors.onSecondaryContainer
            isDragged -> colors.onSurface
            else -> colors.onSurfaceVariant
          },
        modifier = Modifier.size(16.dp).pointerHoverIcon(GrabPointerIcon),
      )
    }
    TonalBadge(
      text = stringResource(Res.string.formeditor_question_number_badge, index + 1),
      tone = BadgeTone.NEUTRAL,
    )
    val section = if (question.sectionId.isNotBlank()) form.section(question.sectionId) else null
    if (section != null) {
      TonalBadge(
        text = if (section.repeatable) "↻ ${section.title}" else "▤ ${section.title}",
        tone = if (section.repeatable) BadgeTone.PRIMARY else BadgeTone.SECONDARY,
      )
    }
    Icon(
      questionTypeIcon(question.type),
      contentDescription = null,
      modifier = Modifier.size(14.dp),
      tint = if (isSelected) colors.onSecondaryContainer else colors.onSurfaceVariant,
    )
    Text(
      text = stringResource(question.type.labelRes),
      style = MaterialTheme.typography.labelSmall,
      color = if (isSelected) colors.onSecondaryContainer else colors.onSurfaceVariant,
      modifier = Modifier.weight(1f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (isLinked) {
      Icon(
        Icons.Outlined.Link,
        contentDescription = stringResource(Res.string.formeditor_linked_to_standard_field),
        tint = if (isSelected) colors.onSecondaryContainer else colors.primary,
        modifier = Modifier.size(14.dp),
      )
    }
    if (hasIssues) {
      Icon(
        Icons.Outlined.Warning,
        contentDescription = stringResource(Res.string.formeditor_has_issues),
        tint = colors.error,
        modifier = Modifier.size(14.dp),
      )
    }
  }
}

@Composable
private fun ScreenPreviewCardFooter(question: EditorQuestion, isSelected: Boolean) {
  val colors = MaterialTheme.colorScheme
  val validationSummary =
    validationSummaryText(question.type, question.validation)?.resolve()?.takeIf { it.isNotBlank() }
  val typeText = stringResource(question.type.labelRes)
  val baseText =
    if (question.required) {
      stringResource(Res.string.formeditor_question_type_required, typeText)
    } else {
      typeText
    }
  Text(
    text = if (validationSummary != null) "$baseText · $validationSummary" else baseText,
    style = MaterialTheme.typography.labelSmall,
    color = if (isSelected) colors.onSecondaryContainer else colors.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
  )
}
