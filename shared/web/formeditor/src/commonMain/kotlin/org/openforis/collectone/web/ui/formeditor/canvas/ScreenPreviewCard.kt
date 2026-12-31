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
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.DropdownMenuItem
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_always_shown
import org.openforis.collectone.web.resources.formeditor_drag_to_reorder
import org.openforis.collectone.web.resources.formeditor_has_issues
import org.openforis.collectone.web.resources.formeditor_linked_to_standard_field
import org.openforis.collectone.web.ui.common.GrabPointerIcon
import org.openforis.collectone.web.ui.formeditor.LocalQuestionTypeAvailability
import org.openforis.collectone.web.ui.formeditor.questionTypeIcon

private val SelectionFrameShape = RoundedCornerShape(16.dp)
private val HeaderCardShape = RoundedCornerShape(10.dp)
private val TypeDropdownTriggerShape = RoundedCornerShape(6.dp)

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
  inlineEdit: ScreenInlineEditActions? = null,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  var isHovered by remember { mutableStateOf(false) }
  var typeMenuExpanded by remember { mutableStateOf(false) }
  val editSession =
    rememberScreenInlineEditSession(
      questionKey = question.key,
      isSelected = isSelected,
      isCardHovered = isHovered || typeMenuExpanded,
      inlineEdit = inlineEdit,
      onSelectCard = onClick,
    )
  val isHoverHighlighted = (isHovered || typeMenuExpanded) && !isSelected && !isDragged
  val selectionBorder =
    screenPreviewSelectionBorder(
      isDragged = isDragged,
      hasIssues = hasIssues,
      isSelected = isSelected,
      isHoverHighlighted = isHoverHighlighted,
    )

  // Unselected steps sit bare on the canvas with a compact header card above the phone frame.
  // Selecting, hovering, dragging, or flagging issues wraps both the header card and phone frame
  // in an outer outline without shifting layout geometry.
  Surface(
    onClick = {
      editSession?.onClearEdit?.invoke()
      onClick()
    },
    modifier = modifier.width(CardWidth).height(CardHeight).trackHover { isHovered = it },
    shape = SelectionFrameShape,
    color =
      if (isHoverHighlighted) colors.secondaryContainer.copy(alpha = 0.16f) else Color.Transparent,
    contentColor = colors.onSurface,
    border = selectionBorder,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ScreenPreviewHeaderCard(
        question = question,
        form = form,
        datasets = datasets,
        isDragged = isDragged,
        isLinked = isLinked,
        hasIssues = hasIssues,
        showDragHandle = showDragHandle,
        typeMenuExpanded = typeMenuExpanded,
        onTypeMenuExpandedChange = { expanded ->
          if (expanded) {
            onClick()
            editSession?.onClearEdit?.invoke()
          }
          typeMenuExpanded = expanded
        },
        onChangeType = inlineEdit?.onChangeType,
      )
      MiniPhoneFrame(modifier = Modifier.weight(1f).fillMaxWidth()) {
        MiniScreen(
          question = question,
          formTitle = form.title,
          datasets = datasets,
          stepIndex = index,
          totalQuestions = form.questions.size,
          section = if (question.sectionId.isNotBlank()) form.section(question.sectionId) else null,
          activeLanguage = activeLanguage,
          defaultLanguage = defaultLanguage,
          editSession = editSession,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
private fun rememberScreenInlineEditSession(
  questionKey: String,
  isSelected: Boolean,
  isCardHovered: Boolean,
  inlineEdit: ScreenInlineEditActions?,
  onSelectCard: () -> Unit,
): MiniInlineEditSession? {
  var activeEdit by remember(questionKey) { mutableStateOf<MiniInlineEditTarget?>(null) }
  var selectAllOnStart by remember(questionKey) { mutableStateOf(false) }
  LaunchedEffect(isSelected) { if (!isSelected) activeEdit = null }
  return inlineEdit?.let { actions ->
    MiniInlineEditSession(
      isCardHovered = isCardHovered || activeEdit != null,
      activeTarget = activeEdit,
      selectAllOnStart = selectAllOnStart,
      onStartEdit = { target, selectAll ->
        onSelectCard()
        selectAllOnStart = selectAll
        activeEdit = target
      },
      onStopEdit = { target -> if (activeEdit == target) activeEdit = null },
      onClearEdit = { activeEdit = null },
      actions = actions,
    )
  }
}

@Composable
private fun screenPreviewSelectionBorder(
  isDragged: Boolean,
  hasIssues: Boolean,
  isSelected: Boolean,
  isHoverHighlighted: Boolean,
): BorderStroke? {
  val colors = MaterialTheme.colorScheme
  return when {
    isDragged -> BorderStroke(2.dp, colors.outline)
    hasIssues -> BorderStroke(2.dp, colors.error)
    isSelected -> BorderStroke(2.dp, colors.primary)
    isHoverHighlighted -> BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.55f))
    else -> null
  }
}

@Composable
private fun ScreenPreviewHeaderCard(
  question: EditorQuestion,
  form: EditorForm,
  datasets: List<EditorDataset>,
  isDragged: Boolean,
  isLinked: Boolean,
  hasIssues: Boolean,
  showDragHandle: Boolean,
  typeMenuExpanded: Boolean,
  onTypeMenuExpandedChange: (Boolean) -> Unit,
  onChangeType: ((EditorQuestionType) -> Unit)?,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = HeaderCardShape,
    color = colors.surfaceContainerLow,
    contentColor = colors.onSurface,
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (hasIssues) colors.error.copy(alpha = SurfaceAlphas.HIGH) else colors.outlineVariant,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      ScreenPreviewCardHeader(
        question = question,
        isDragged = isDragged,
        isLinked = isLinked,
        hasIssues = hasIssues,
        showDragHandle = showDragHandle,
        typeMenuExpanded = typeMenuExpanded,
        onTypeMenuExpandedChange = onTypeMenuExpandedChange,
        onChangeType = onChangeType,
      )
      ScreenPreviewRelevanceRow(form = form, question = question, datasets = datasets)
    }
  }
}

@Composable
private fun ScreenPreviewRelevanceRow(
  form: EditorForm,
  question: EditorQuestion,
  datasets: List<EditorDataset>,
) {
  val colors = MaterialTheme.colorScheme
  val isConditionallyShown = form.isShownConditionally(question)
  val section = if (question.sectionId.isNotBlank()) form.section(question.sectionId) else null
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text =
        form.describeRelevance(question, datasets)
          ?: stringResource(Res.string.formeditor_always_shown),
      style = MaterialTheme.typography.labelSmall,
      color = if (isConditionallyShown) colors.primary else colors.onSurfaceVariant,
      fontWeight = if (isConditionallyShown) FontWeight.Bold else FontWeight.Normal,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (section != null) {
      TonalBadge(
        text = if (section.repeatable) "↻ ${section.title}" else "▤ ${section.title}",
        tone = if (section.repeatable) BadgeTone.PRIMARY else BadgeTone.SECONDARY,
      )
    }
  }
}

@Composable
private fun ScreenPreviewCardHeader(
  question: EditorQuestion,
  isDragged: Boolean,
  isLinked: Boolean,
  hasIssues: Boolean,
  showDragHandle: Boolean,
  typeMenuExpanded: Boolean,
  onTypeMenuExpandedChange: (Boolean) -> Unit,
  onChangeType: ((EditorQuestionType) -> Unit)?,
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
        tint = if (isDragged) colors.onSurface else colors.onSurfaceVariant,
        modifier = Modifier.size(16.dp).pointerHoverIcon(GrabPointerIcon),
      )
    }
    ScreenPreviewTypeSelector(
      type = question.type,
      expanded = typeMenuExpanded,
      onExpandedChange = onTypeMenuExpandedChange,
      onChangeType = onChangeType,
      modifier = Modifier.weight(1f),
    )
    if (isLinked) {
      Icon(
        Icons.Outlined.Link,
        contentDescription = stringResource(Res.string.formeditor_linked_to_standard_field),
        tint = colors.primary,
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
private fun ScreenPreviewTypeSelector(
  type: EditorQuestionType,
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  onChangeType: ((EditorQuestionType) -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val isTypeAvailable = LocalQuestionTypeAvailability.current
  val hoverSource = remember { MutableInteractionSource() }
  val isHovered by hoverSource.collectIsHoveredAsState()
  val interactive = onChangeType != null

  Box(modifier = modifier) {
    Row(
      modifier =
        Modifier.clip(TypeDropdownTriggerShape)
          .background(
            if (interactive && (isHovered || expanded)) {
              colors.surfaceContainerHighest.copy(alpha = 0.75f)
            } else {
              Color.Transparent
            }
          )
          .then(
            if (interactive) {
              Modifier.hoverable(hoverSource).clickable { onExpandedChange(true) }
            } else {
              Modifier
            }
          )
          .padding(horizontal = 3.dp, vertical = 1.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        questionTypeIcon(type),
        contentDescription = null,
        modifier = Modifier.size(14.dp),
        tint = colors.onSurfaceVariant,
      )
      Text(
        text = stringResource(type.labelRes),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = colors.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      if (interactive) {
        Icon(
          Icons.Default.ArrowDropDown,
          contentDescription = null,
          modifier = Modifier.size(15.dp),
          tint = colors.onSurfaceVariant,
        )
      }
    }
    if (interactive) {
      DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
        EditorQuestionType.entries.forEach { option ->
          val enabled = isTypeAvailable(option)
          DropdownMenuItem(
            text = { Text(stringResource(option.labelRes)) },
            leadingIcon = {
              Icon(
                questionTypeIcon(option),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            },
            enabled = enabled,
            onClick = {
              onExpandedChange(false)
              if (option != type) onChangeType(option)
            },
          )
        }
      }
    }
  }
}
