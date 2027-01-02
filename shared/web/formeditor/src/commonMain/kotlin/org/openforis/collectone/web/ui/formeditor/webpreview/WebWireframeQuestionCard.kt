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
package org.openforis.collectone.web.ui.formeditor.webpreview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.ui.resources.Res as UiRes
import org.openforis.collectone.ui.resources.forms_badge_read_only
import org.openforis.collectone.ui.resources.forms_required_label
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_hint
import org.openforis.collectone.web.resources.formeditor_no_label
import org.openforis.collectone.web.ui.formeditor.LocalEditorFieldFocusCoordinator
import org.openforis.collectone.web.ui.formeditor.QuestionFieldTarget
import org.openforis.collectone.web.ui.formeditor.canvas.MiniInlineEditSession
import org.openforis.collectone.web.ui.formeditor.canvas.MiniInlineEditTarget
import org.openforis.collectone.web.ui.formeditor.canvas.MiniInlineEditableText
import org.openforis.collectone.web.ui.formeditor.canvas.QuestionCardHeaderContent
import org.openforis.collectone.web.ui.formeditor.canvas.ScreenInlineEditActions
import org.openforis.collectone.web.ui.formeditor.canvas.questionCardHoverClick
import org.openforis.collectone.web.ui.formeditor.canvas.rememberScreenInlineEditSession
import org.openforis.collectone.web.ui.formeditor.canvas.syncTypeMenuFocus

/**
 * Editable web-form question card inside [WebLayoutCanvasPanel]. Mirrors `CompactQuestionCard` from
 * the web dashboard while pairing it with the editor's top metadata strip (vertically centered drag
 * handle, left-aligned question type selector and condition label), in-place editing of label,
 * hint, and manual multiple-choice options, and bidirectional focus sync with the properties panel.
 */
@Composable
internal fun WebWireframeQuestionCard(
  question: EditorQuestion,
  form: EditorForm,
  datasets: List<EditorDataset>,
  isSelected: Boolean,
  hasIssues: Boolean,
  isLinked: Boolean,
  onClick: () -> Unit,
  isDragged: Boolean = false,
  showDragHandle: Boolean = false,
  activeLanguage: String = "en",
  defaultLanguage: String = "en",
  isZoomedIn: Boolean = false,
  onToggleZoom: () -> Unit = {},
  onSelectSection: (String) -> Unit = {},
  inlineEdit: ScreenInlineEditActions? = null,
  headerDragModifier: Modifier = Modifier,
  onChoiceDraggingChange: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val fieldFocus = LocalEditorFieldFocusCoordinator.current
  var isHovered by remember { mutableStateOf(false) }
  var typeMenuExpanded by remember { mutableStateOf(false) }
  val panelFocusedTarget = fieldFocus?.panelFocusedTargetFor(question.key)
  val isCardHovered = isHovered || typeMenuExpanded
  val isHoverHighlighted = isCardHovered && !isSelected && !isDragged
  val editSession =
    rememberScreenInlineEditSession(
      questionKey = question.key,
      isSelected = isSelected,
      isCardHovered = isCardHovered,
      panelFocusedTarget = panelFocusedTarget,
      inlineEdit = inlineEdit,
      onSelectCard = onClick,
    )
  val cardShape = MaterialTheme.shapes.medium
  OutlinedCard(
    modifier =
      modifier
        .fillMaxWidth()
        .questionCardHoverClick(
          shape = cardShape,
          onHoveredChange = { isHovered = it },
          onClick = {
            editSession?.onClearEdit?.invoke()
            onClick()
          },
        ),
    shape = cardShape,
    colors =
      CardDefaults.outlinedCardColors(
        containerColor = colors.surfaceContainerLowest,
        contentColor = colors.onSurface,
      ),
    border = webQuestionCardBorder(isDragged, hasIssues, isSelected, isHoverHighlighted),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      WebQuestionCardHeaderStrip(
        question = question,
        form = form,
        datasets = datasets,
        isSelected = isSelected,
        isDragged = isDragged,
        isLinked = isLinked,
        hasIssues = hasIssues,
        showDragHandle = showDragHandle,
        typeMenuExpanded = typeMenuExpanded,
        isTypeHighlighted = panelFocusedTarget == QuestionFieldTarget.Type,
        headerDragModifier = headerDragModifier,
        onTypeMenuExpandedChange = { expanded ->
          syncTypeMenuFocus(expanded, question.key, onClick, editSession, fieldFocus)
          typeMenuExpanded = expanded
        },
        onChangeType = inlineEdit?.onChangeType,
        onSelectSection = onSelectSection,
      )
      HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.65f))
      WebQuestionCardBody(
        question = question,
        datasets = datasets,
        activeLanguage = activeLanguage,
        defaultLanguage = defaultLanguage,
        isZoomedIn = isZoomedIn,
        onToggleZoom = onToggleZoom,
        editSession = editSession,
        onChoiceDraggingChange = onChoiceDraggingChange,
      )
    }
  }
}

@Composable
private fun WebQuestionCardHeaderStrip(
  question: EditorQuestion,
  form: EditorForm,
  datasets: List<EditorDataset>,
  isSelected: Boolean,
  isDragged: Boolean,
  isLinked: Boolean,
  hasIssues: Boolean,
  showDragHandle: Boolean,
  typeMenuExpanded: Boolean,
  isTypeHighlighted: Boolean,
  onTypeMenuExpandedChange: (Boolean) -> Unit,
  onChangeType: ((EditorQuestionType) -> Unit)?,
  onSelectSection: (String) -> Unit = {},
  headerDragModifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val headerBackground =
    if (isSelected) colors.secondaryContainer.copy(alpha = 0.45f) else colors.surfaceContainerLow
  Box(modifier = Modifier.fillMaxWidth().background(headerBackground).then(headerDragModifier)) {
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
      onSelectSection = onSelectSection,
    )
  }
}

@Composable
private fun webQuestionCardBorder(
  isDragged: Boolean,
  hasIssues: Boolean,
  isSelected: Boolean,
  isHoverHighlighted: Boolean,
): BorderStroke {
  val colors = MaterialTheme.colorScheme
  val width =
    when {
      isDragged || hasIssues -> 2.dp
      isSelected || isHoverHighlighted -> 2.dp
      else -> 1.dp
    }
  val color =
    when {
      isDragged -> colors.outline
      hasIssues -> colors.error
      isSelected -> colors.primary
      isHoverHighlighted -> colors.primary.copy(alpha = 0.65f)
      else -> colors.outlineVariant
    }
  return BorderStroke(width = width, color = color)
}

@Composable
private fun WebQuestionCardBody(
  question: EditorQuestion,
  datasets: List<EditorDataset>,
  activeLanguage: String,
  defaultLanguage: String,
  isZoomedIn: Boolean,
  onToggleZoom: () -> Unit,
  editSession: MiniInlineEditSession?,
  onChoiceDraggingChange: (Boolean) -> Unit,
) {
  val displayLabel = question.displayLabel(activeLanguage, defaultLanguage)
  val displayHint = question.displayHint(activeLanguage, defaultLanguage)
  val hasManualChoiceAddSlot =
    editSession != null &&
      !question.usesDatasetChoices &&
      (question.type == EditorQuestionType.SELECT_ONE ||
        question.type == EditorQuestionType.SELECT_MULTIPLE)
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .padding(
          start = 12.dp,
          end = 12.dp,
          top = 10.dp,
          bottom = if (hasManualChoiceAddSlot) 4.dp else 10.dp,
        ),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (question.type.isReadOnly) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TonalBadge(
          text = stringResource(UiRes.string.forms_badge_read_only),
          tone = BadgeTone.NEUTRAL,
        )
      }
    }
    WebQuestionPromptFields(
      question = question,
      displayLabel = displayLabel,
      displayHint = displayHint,
      editSession = editSession,
    )
    WebQuestionWidget(
      question = question,
      datasets = datasets,
      activeLanguage = activeLanguage,
      defaultLanguage = defaultLanguage,
      isZoomedIn = isZoomedIn,
      onToggleZoom = onToggleZoom,
      editSession = editSession,
      onChoiceDraggingChange = onChoiceDraggingChange,
    )
  }
}

@Composable
private fun WebQuestionPromptFields(
  question: EditorQuestion,
  displayLabel: String,
  displayHint: String,
  editSession: MiniInlineEditSession?,
) {
  val colors = MaterialTheme.colorScheme
  val noLabelText = stringResource(Res.string.formeditor_no_label)
  val addHintPrompt = stringResource(Res.string.formeditor_add_hint)
  val rawLabel = displayLabel.ifBlank { noLabelText }
  val formattedLabel =
    if (question.required && !question.type.isReadOnly) {
      stringResource(UiRes.string.forms_required_label, rawLabel)
    } else {
      rawLabel
    }
  val editingLabel = editSession?.activeTarget == MiniInlineEditTarget.Label
  val labelHighlighted = editSession?.panelFocusedTarget == QuestionFieldTarget.Label
  val labelBringIntoView = remember(question.key) { BringIntoViewRequester() }
  LaunchedEffect(labelHighlighted) { if (labelHighlighted) labelBringIntoView.bringIntoView() }

  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    MiniInlineEditableText(
      value = displayLabel,
      displayText = formattedLabel,
      emptyPrompt = noLabelText,
      textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
      textColor = colors.onSurface,
      maxLines = 3,
      enabled = editSession != null,
      editing = editingLabel,
      highlighted = labelHighlighted,
      onStartEditing = { editSession?.onStartEdit(MiniInlineEditTarget.Label, false) },
      onValueChange = { editSession?.actions?.onUpdateLabel(it) },
      onStopEditing = { editSession?.onStopEdit(MiniInlineEditTarget.Label) },
      modifier =
        Modifier.fillMaxWidth()
          .bringIntoViewRequester(labelBringIntoView)
          .then(if (labelHighlighted) Modifier.testTag("synced-canvas-field-label") else Modifier),
    )
    WebQuestionHintField(
      questionKey = question.key,
      displayHint = displayHint,
      addHintPrompt = addHintPrompt,
      editSession = editSession,
    )
  }
}

@Composable
private fun WebQuestionHintField(
  questionKey: String,
  displayHint: String,
  addHintPrompt: String,
  editSession: MiniInlineEditSession?,
) {
  val colors = MaterialTheme.colorScheme
  val editingHint = editSession?.activeTarget == MiniInlineEditTarget.Hint
  val hintHighlighted = editSession?.panelFocusedTarget == QuestionFieldTarget.Hint
  val hintBringIntoView = remember(questionKey) { BringIntoViewRequester() }
  LaunchedEffect(hintHighlighted) { if (hintHighlighted) hintBringIntoView.bringIntoView() }
  val hintTagModifier =
    if (hintHighlighted) Modifier.testTag("synced-canvas-field-hint") else Modifier

  when {
    displayHint.isNotBlank() || editingHint ->
      MiniInlineEditableText(
        value = displayHint,
        displayText = displayHint.ifBlank { addHintPrompt },
        emptyPrompt = addHintPrompt,
        textStyle = MaterialTheme.typography.bodySmall,
        textColor =
          if (displayHint.isNotBlank()) colors.onSurfaceVariant
          else colors.onSurfaceVariant.copy(alpha = SurfaceAlphas.HIGH),
        maxLines = 2,
        enabled = editSession != null,
        editing = editingHint,
        highlighted = hintHighlighted,
        onStartEditing = { editSession?.onStartEdit(MiniInlineEditTarget.Hint, false) },
        onValueChange = { editSession?.actions?.onUpdateHint(it) },
        onStopEditing = { editSession?.onStopEdit(MiniInlineEditTarget.Hint) },
        modifier =
          Modifier.fillMaxWidth().bringIntoViewRequester(hintBringIntoView).then(hintTagModifier),
      )
    editSession != null ->
      // Fixed-height slot keeps widgets below from shifting when "Add hint…" appears on hover.
      Box(
        modifier = Modifier.fillMaxWidth().height(18.dp).bringIntoViewRequester(hintBringIntoView),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (editSession.isCardHovered || hintHighlighted) {
          MiniInlineEditableText(
            value = "",
            displayText = addHintPrompt,
            emptyPrompt = addHintPrompt,
            textStyle = MaterialTheme.typography.bodySmall,
            textColor = colors.onSurfaceVariant.copy(alpha = SurfaceAlphas.HIGH),
            maxLines = 1,
            enabled = true,
            editing = false,
            highlighted = hintHighlighted,
            onStartEditing = { editSession.onStartEdit(MiniInlineEditTarget.Hint, false) },
            onValueChange = { editSession.actions.onUpdateHint(it) },
            onStopEditing = { editSession.onStopEdit(MiniInlineEditTarget.Hint) },
            modifier = Modifier.fillMaxWidth().then(hintTagModifier),
          )
        }
      }
  }
}
