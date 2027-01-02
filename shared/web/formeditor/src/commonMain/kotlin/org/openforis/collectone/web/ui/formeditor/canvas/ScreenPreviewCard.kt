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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.testTag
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
import org.openforis.collectone.web.ui.common.GrabbingPointerIcon
import org.openforis.collectone.web.ui.formeditor.EditorFieldFocusCoordinator
import org.openforis.collectone.web.ui.formeditor.LocalEditorFieldFocusCoordinator
import org.openforis.collectone.web.ui.formeditor.LocalQuestionTypeAvailability
import org.openforis.collectone.web.ui.formeditor.QuestionFieldTarget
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
  val fieldFocus = LocalEditorFieldFocusCoordinator.current
  var isHovered by remember { mutableStateOf(false) }
  var typeMenuExpanded by remember { mutableStateOf(false) }
  val panelFocusedTarget = fieldFocus?.panelFocusedTargetFor(question.key)
  val editSession =
    rememberScreenInlineEditSession(
      questionKey = question.key,
      isSelected = isSelected,
      isCardHovered = isHovered || typeMenuExpanded,
      panelFocusedTarget = panelFocusedTarget,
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
  // in an outer outline without shifting layout geometry or dimming the screen contents.
  Surface(
    modifier =
      modifier
        .width(CardWidth)
        .height(CardHeight)
        .questionCardHoverClick(
          shape = SelectionFrameShape,
          onHoveredChange = { isHovered = it },
          onClick = {
            editSession?.onClearEdit?.invoke()
            onClick()
          },
        ),
    shape = SelectionFrameShape,
    color = Color.Transparent,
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
        isTypeHighlighted = panelFocusedTarget == QuestionFieldTarget.Type,
        onTypeMenuExpandedChange = { expanded ->
          syncTypeMenuFocus(expanded, question.key, onClick, editSession, fieldFocus)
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

internal fun syncTypeMenuFocus(
  expanded: Boolean,
  questionKey: String,
  onSelectCard: () -> Unit,
  editSession: MiniInlineEditSession?,
  fieldFocus: EditorFieldFocusCoordinator?,
) {
  if (expanded) {
    onSelectCard()
    editSession?.onClearEdit?.invoke()
    fieldFocus?.focusFromCanvas(questionKey, QuestionFieldTarget.Type)
  } else {
    fieldFocus?.clearFromCanvas(questionKey, QuestionFieldTarget.Type)
  }
}

@Composable
internal fun rememberScreenInlineEditSession(
  questionKey: String,
  isSelected: Boolean,
  isCardHovered: Boolean,
  panelFocusedTarget: QuestionFieldTarget?,
  inlineEdit: ScreenInlineEditActions?,
  onSelectCard: () -> Unit,
): MiniInlineEditSession? {
  val fieldFocus = LocalEditorFieldFocusCoordinator.current
  var activeEdit by remember(questionKey) { mutableStateOf<MiniInlineEditTarget?>(null) }
  var selectAllOnStart by remember(questionKey) { mutableStateOf(false) }
  LaunchedEffect(isSelected) {
    if (!isSelected) {
      activeEdit = null
      fieldFocus?.clearFromCanvas(questionKey)
    }
  }
  DisposableEffect(fieldFocus, questionKey) {
    onDispose { fieldFocus?.clearFromCanvas(questionKey) }
  }
  return inlineEdit?.let { actions ->
    MiniInlineEditSession(
      isCardHovered = isCardHovered || activeEdit != null,
      activeTarget = activeEdit,
      panelFocusedTarget = panelFocusedTarget,
      selectAllOnStart = selectAllOnStart,
      onStartEdit = { target, selectAll ->
        onSelectCard()
        selectAllOnStart = selectAll
        activeEdit = target
        fieldFocus?.focusFromCanvas(questionKey, target.toQuestionFieldTarget())
      },
      onStopEdit = { target ->
        if (activeEdit == target) activeEdit = null
        fieldFocus?.clearFromCanvas(questionKey, target.toQuestionFieldTarget())
      },
      onClearEdit = {
        activeEdit = null
        fieldFocus?.clearFromCanvas(questionKey)
      },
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
    isHoverHighlighted -> BorderStroke(2.dp, colors.primary.copy(alpha = 0.65f))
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
  isTypeHighlighted: Boolean,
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
    QuestionCardHeaderContent(
      question = question,
      form = form,
      datasets = datasets,
      isDragged = isDragged,
      isLinked = isLinked,
      hasIssues = hasIssues,
      showDragHandle = showDragHandle,
      typeMenuExpanded = typeMenuExpanded,
      isTypeHighlighted = isTypeHighlighted,
      onTypeMenuExpandedChange = onTypeMenuExpandedChange,
      onChangeType = onChangeType,
    )
  }
}

@Composable
internal fun QuestionCardHeaderContent(
  question: EditorQuestion,
  form: EditorForm,
  datasets: List<EditorDataset>,
  isDragged: Boolean,
  isLinked: Boolean,
  hasIssues: Boolean,
  showDragHandle: Boolean,
  typeMenuExpanded: Boolean,
  isTypeHighlighted: Boolean,
  onTypeMenuExpandedChange: (Boolean) -> Unit,
  onChangeType: ((EditorQuestionType) -> Unit)?,
  onSelectSection: ((String) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = modifier.fillMaxWidth().padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (showDragHandle) {
      Icon(
        Icons.Outlined.DragIndicator,
        contentDescription = stringResource(Res.string.formeditor_drag_to_reorder),
        tint = if (isDragged) colors.onSurface else colors.onSurfaceVariant,
        modifier =
          Modifier.size(16.dp)
            .pointerHoverIcon(if (isDragged) GrabbingPointerIcon else GrabPointerIcon),
      )
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      ScreenPreviewCardHeader(
        question = question,
        isLinked = isLinked,
        hasIssues = hasIssues,
        typeMenuExpanded = typeMenuExpanded,
        isTypeHighlighted = isTypeHighlighted,
        onTypeMenuExpandedChange = onTypeMenuExpandedChange,
        onChangeType = onChangeType,
      )
      ScreenPreviewRelevanceRow(
        form = form,
        question = question,
        datasets = datasets,
        onSelectSection = onSelectSection,
        modifier = Modifier.padding(start = 3.dp),
      )
    }
  }
}

@Composable
internal fun ScreenPreviewRelevanceRow(
  form: EditorForm,
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  onSelectSection: ((String) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val isConditionallyShown = form.isShownConditionally(question)
  val section = if (question.sectionId.isNotBlank()) form.section(question.sectionId) else null
  Row(
    modifier = modifier.fillMaxWidth(),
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
      val badgeModifier =
        if (onSelectSection != null) {
          Modifier.clip(CircleShape).clickable { onSelectSection(section.id) }
        } else {
          Modifier
        }
      TonalBadge(
        text = if (section.repeatable) "↻ ${section.title}" else "▤ ${section.title}",
        tone = if (section.repeatable) BadgeTone.PRIMARY else BadgeTone.SECONDARY,
        modifier = badgeModifier,
      )
    }
  }
}

@Composable
private fun ScreenPreviewCardHeader(
  question: EditorQuestion,
  isLinked: Boolean,
  hasIssues: Boolean,
  typeMenuExpanded: Boolean,
  isTypeHighlighted: Boolean,
  onTypeMenuExpandedChange: (Boolean) -> Unit,
  onChangeType: ((EditorQuestionType) -> Unit)?,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    ScreenPreviewTypeSelector(
      type = question.type,
      expanded = typeMenuExpanded,
      highlighted = isTypeHighlighted,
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
internal fun ScreenPreviewTypeSelector(
  type: EditorQuestionType,
  expanded: Boolean,
  highlighted: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  onChangeType: ((EditorQuestionType) -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val hoverSource = remember { MutableInteractionSource() }
  val isHovered by hoverSource.collectIsHoveredAsState()
  val interactive = onChangeType != null
  val bringIntoView = remember { BringIntoViewRequester() }
  LaunchedEffect(highlighted) { if (highlighted) bringIntoView.bringIntoView() }

  Box(modifier = modifier.bringIntoViewRequester(bringIntoView)) {
    val showHoverBorder = interactive && (isHovered || expanded) && !highlighted
    Row(
      modifier =
        Modifier.clip(TypeDropdownTriggerShape)
          .background(
            if (highlighted) colors.primaryContainer.copy(alpha = 0.35f) else Color.Transparent
          )
          .then(
            when {
              highlighted ->
                Modifier.border(1.5.dp, colors.primary, TypeDropdownTriggerShape)
                  .testTag("synced-canvas-field-type")
              showHoverBorder ->
                Modifier.border(1.dp, colors.primary.copy(alpha = 0.6f), TypeDropdownTriggerShape)
              else -> Modifier
            }
          )
          .then(
            if (interactive) {
              Modifier.hoverable(hoverSource).clickable(
                interactionSource = hoverSource,
                indication = null,
              ) {
                onExpandedChange(true)
              }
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
    if (onChangeType != null) {
      ScreenPreviewTypeDropdownMenu(
        currentType = type,
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        onChangeType = onChangeType,
      )
    }
  }
}

@Composable
private fun ScreenPreviewTypeDropdownMenu(
  currentType: EditorQuestionType,
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  onChangeType: (EditorQuestionType) -> Unit,
) {
  val isTypeAvailable = LocalQuestionTypeAvailability.current
  DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
    EditorQuestionType.entries.forEach { option ->
      DropdownMenuItem(
        text = { Text(stringResource(option.labelRes)) },
        leadingIcon = {
          Icon(
            questionTypeIcon(option),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        },
        enabled = isTypeAvailable(option),
        onClick = {
          onExpandedChange(false)
          if (option != currentType) onChangeType(option)
        },
      )
    }
  }
}
