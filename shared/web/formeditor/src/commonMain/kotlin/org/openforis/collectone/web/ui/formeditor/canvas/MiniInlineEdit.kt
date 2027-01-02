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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key as eventKey
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.editor.ChoiceColors
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.web.ui.formeditor.QuestionActions
import org.openforis.collectone.web.ui.formeditor.QuestionFieldTarget

/** Callbacks for in-place editing on a form-editor preview card; `null` when read-only. */
internal data class ScreenInlineEditActions(
  val onChangeType: (EditorQuestionType) -> Unit,
  val onUpdateLabel: (String) -> Unit,
  val onUpdateHint: (String) -> Unit,
  val onUpdateChoiceLabel: (index: Int, label: String) -> Unit,
  val onAddChoice: () -> Unit,
  val onRemoveChoice: (index: Int) -> Unit,
  val onMoveChoice: (fromIndex: Int, toIndex: Int) -> Unit,
)

internal fun buildScreenInlineEditActions(
  question: EditorQuestion,
  isReadOnly: Boolean,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  choiceActions: ChoiceActions,
): ScreenInlineEditActions? {
  if (isReadOnly) return null
  return ScreenInlineEditActions(
    onChangeType = { type ->
      selectionActions.select(question.key)
      questionActions.changeType(question.key, type)
    },
    onUpdateLabel = { label -> questionActions.updateQuestionLabel(question.key, label) },
    onUpdateHint = { hint -> questionActions.updateQuestionHint(question.key, hint) },
    onUpdateChoiceLabel = { idx, label ->
      choiceActions.updateChoiceLabel(question.key, idx, label)
    },
    onAddChoice = {
      selectionActions.select(question.key)
      addInlineChoice(question, choiceActions, questionActions)
    },
    onRemoveChoice = { idx ->
      selectionActions.select(question.key)
      choiceActions.removeChoice(question.key, idx)
    },
    onMoveChoice = { from, to ->
      selectionActions.select(question.key)
      choiceActions.moveChoice(question.key, from, to)
    },
  )
}

private fun addInlineChoice(
  question: EditorQuestion,
  choiceActions: ChoiceActions,
  questionActions: QuestionActions,
) {
  val key = question.key
  val hasColors = question.choices.any { it.colorHex != null }
  choiceActions.addChoice(key)
  if (hasColors) {
    questionActions.updateQuestion(key) { q ->
      val lastIdx = q.choices.lastIndex
      if (lastIdx >= 0) {
        val color = ChoiceColors.palette[lastIdx % ChoiceColors.palette.size].second
        q.copy(
          choices =
            q.choices.mapIndexed { idx, c ->
              if (idx == lastIdx && c.colorHex == null) c.copy(colorHex = color, image = null)
              else c
            }
        )
      } else {
        q
      }
    }
  }
}

/** Which text element inside a flow-canvas screen card currently has an active inline editor. */
internal sealed interface MiniInlineEditTarget {
  data object Label : MiniInlineEditTarget

  data object Hint : MiniInlineEditTarget

  data class Choice(val index: Int) : MiniInlineEditTarget

  fun toQuestionFieldTarget(): QuestionFieldTarget =
    when (this) {
      Label -> QuestionFieldTarget.Label
      Hint -> QuestionFieldTarget.Hint
      is Choice -> QuestionFieldTarget.Choice(index)
    }
}

/**
 * Active inline editing session threaded from [ScreenPreviewCard] into [MiniScreen] / [MiniWidget].
 */
internal data class MiniInlineEditSession(
  val isCardHovered: Boolean,
  val activeTarget: MiniInlineEditTarget?,
  val panelFocusedTarget: QuestionFieldTarget? = null,
  val selectAllOnStart: Boolean = false,
  val onStartEdit: (MiniInlineEditTarget, Boolean) -> Unit,
  val onStopEdit: (MiniInlineEditTarget) -> Unit,
  val onClearEdit: () -> Unit,
  val actions: ScreenInlineEditActions,
)

internal fun Modifier.trackHover(onHoveredChange: (Boolean) -> Unit): Modifier =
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

/**
 * Clips a question card to [shape], tracks pointer hover for border feedback, and handles click
 * selection with `indication = null` so Material 3's default hover scrim never dims card content.
 */
@Composable
internal fun Modifier.questionCardHoverClick(
  shape: Shape,
  onHoveredChange: (Boolean) -> Unit,
  onClick: () -> Unit,
): Modifier =
  this.clip(shape)
    .trackHover(onHoveredChange)
    .clickable(
      interactionSource = remember { MutableInteractionSource() },
      indication = null,
      onClick = onClick,
    )

private val InlineEditShape = RoundedCornerShape(4.dp)

/**
 * Hover-and-click-to-edit text element for flow-canvas screen cards. Renders lightweight [Text] at
 * rest (with a subtle hover border when [enabled]) and mounts a focused [BasicTextField] only while
 * [editing] is true, keeping large flow canvases responsive in Wasm.
 */
@Composable
internal fun MiniInlineEditableText(
  value: String,
  displayText: String,
  emptyPrompt: String,
  textStyle: TextStyle,
  textColor: Color,
  maxLines: Int,
  enabled: Boolean,
  editing: Boolean,
  onStartEditing: () -> Unit,
  onValueChange: (String) -> Unit,
  onStopEditing: () -> Unit,
  singleLine: Boolean = false,
  selectAllOnFocus: Boolean = false,
  showHoverOutline: Boolean = true,
  highlighted: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  if (!enabled) {
    Text(
      text = displayText,
      style = textStyle,
      color = textColor,
      maxLines = maxLines,
      overflow = TextOverflow.Ellipsis,
      modifier = modifier,
    )
    return
  }

  if (!editing) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val showBorder = (isHovered || highlighted) && showHoverOutline
    Box(
      modifier =
        modifier
          .clip(InlineEditShape)
          .background(
            if (highlighted) colors.primaryContainer.copy(alpha = 0.25f) else Color.Transparent
          )
          .then(
            if (showBorder) {
              Modifier.border(
                width = if (highlighted) 1.5.dp else 1.dp,
                color = if (highlighted) colors.primary else colors.primary.copy(alpha = 0.6f),
                shape = InlineEditShape,
              )
            } else {
              Modifier
            }
          )
          .hoverable(hoverSource)
          .clickable(
            interactionSource = hoverSource,
            indication = null,
            onClick = onStartEditing,
          )
          .padding(horizontal = 2.dp, vertical = 1.dp)
    ) {
      Text(
        text = displayText,
        style = textStyle,
        color = textColor,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
      )
    }
    return
  }

  MiniInlineTextField(
    value = value,
    emptyPrompt = emptyPrompt,
    textStyle = textStyle,
    textColor = textColor,
    maxLines = maxLines,
    singleLine = singleLine,
    selectAllOnFocus = selectAllOnFocus,
    onValueChange = onValueChange,
    onStopEditing = onStopEditing,
    modifier = modifier,
  )
}

@Composable
private fun MiniInlineTextField(
  value: String,
  emptyPrompt: String,
  textStyle: TextStyle,
  textColor: Color,
  maxLines: Int,
  singleLine: Boolean,
  selectAllOnFocus: Boolean,
  onValueChange: (String) -> Unit,
  onStopEditing: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val focusRequester = remember { FocusRequester() }
  var hadFocus by remember { mutableStateOf(false) }
  var fieldValue by remember {
    val initialSelection =
      if (selectAllOnFocus) TextRange(0, value.length) else TextRange(value.length)
    mutableStateOf(TextFieldValue(text = value, selection = initialSelection))
  }
  if (fieldValue.text != value) {
    fieldValue = TextFieldValue(text = value, selection = TextRange(value.length))
  }
  LaunchedEffect(Unit) { focusRequester.requestFocus() }

  @Suppress("DEPRECATION")
  BasicTextField(
    value = fieldValue,
    onValueChange = { next ->
      val sanitized = next.text.replace("\n", " ").replace("\r", "")
      fieldValue =
        if (sanitized == next.text) next
        else next.copy(text = sanitized, selection = TextRange(sanitized.length))
      if (sanitized != value) onValueChange(sanitized)
    },
    singleLine = singleLine,
    maxLines = if (singleLine) 1 else maxLines,
    textStyle = textStyle.copy(color = textColor),
    cursorBrush = SolidColor(colors.primary),
    modifier =
      modifier
        .fillMaxWidth()
        .clip(InlineEditShape)
        .background(colors.surface)
        .border(1.5.dp, colors.primary, InlineEditShape)
        .focusRequester(focusRequester)
        .commitOnEnterOrEscape(onStopEditing)
        .onFocusChanged { focusState ->
          if (focusState.isFocused) hadFocus = true else if (hadFocus) onStopEditing()
        }
        .padding(horizontal = 4.dp, vertical = 2.dp),
    decorationBox = { innerTextField ->
      Box {
        if (fieldValue.text.isEmpty() && emptyPrompt.isNotBlank()) {
          Text(
            text = emptyPrompt,
            style = textStyle,
            color = colors.onSurfaceVariant.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        innerTextField()
      }
    },
  )
}

private fun Modifier.commitOnEnterOrEscape(onCommit: () -> Unit): Modifier =
  onPreviewKeyEvent { event ->
    val isCommitKey =
      event.eventKey == Key.Escape ||
        event.eventKey == Key.Enter ||
        event.eventKey == Key.NumPadEnter
    if (event.type == KeyEventType.KeyDown && isCommitKey) {
      onCommit()
      true
    } else {
      false
    }
  }
