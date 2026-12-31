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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.ChoiceColors
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.FlowEdge
import org.openforis.collectone.app.domain.model.editor.FlowEdgeKind
import org.openforis.collectone.app.domain.model.editor.FormFlowGraph
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.ui.common.DragAxis
import org.openforis.collectone.app.ui.common.awaitDragPastSlop
import org.openforis.collectone.app.ui.common.dragSlopFor
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.backdropClickable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_review_and_submit
import org.openforis.collectone.web.resources.formeditor_untitled_form
import org.openforis.collectone.web.ui.common.GrabPointerIcon
import org.openforis.collectone.web.ui.common.GrabbingPointerIcon
import org.openforis.collectone.web.ui.common.showPlatformGrabCursor
import org.openforis.collectone.web.ui.common.showPlatformGrabbingCursor
import org.openforis.collectone.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.web.ui.formeditor.FormSettingsActions
import org.openforis.collectone.web.ui.formeditor.LocalDisabledQuestionTypes
import org.openforis.collectone.web.ui.formeditor.PlatformDisabledBanner
import org.openforis.collectone.web.ui.formeditor.QuestionActions
import org.openforis.collectone.web.ui.formeditor.SectionActions
import org.openforis.collectone.web.ui.formeditor.UnavailablePreviewArea
import org.openforis.collectone.web.ui.formeditor.activeLanguage
import org.openforis.collectone.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.web.ui.formeditor.form
import org.openforis.collectone.web.ui.formeditor.text

@Composable
internal fun FlowCanvasPanel(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  settingsActions: FormSettingsActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  modifier: Modifier = Modifier,
) {
  val edges = uiState.flowEdges
  val horizontalScroll = rememberScrollState()
  Column(modifier = modifier.fillMaxSize()) {
    PlatformDisabledBanner(uiState, settingsActions)
    UnavailablePreviewArea(uiState, Modifier.weight(1f).fillMaxWidth()) {
      FlowCanvas(
        uiState = uiState,
        selectionActions = selectionActions,
        questionActions = questionActions,
        sectionActions = sectionActions,
        choiceActions = choiceActions,
        edges = edges,
        horizontalScroll = horizontalScroll,
        modifier = Modifier.fillMaxSize(),
      )
    }
    FlowHorizontalScrollBar(
      scrollState = horizontalScroll,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
  }
}

@Composable
private fun FlowCanvas(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  edges: List<FlowEdge>,
  horizontalScroll: androidx.compose.foundation.ScrollState,
  modifier: Modifier,
) {
  val form = uiState.form
  val layout =
    remember(form.questions, form.sections, edges, uiState.isReadOnly) {
      FlowLayout(form.questions.size, edges, form, includeGhostSlot = !uiState.isReadOnly)
    }
  val density = LocalDensity.current
  val selectedSlot =
    if (uiState.selectedIndex >= 0) FormFlowGraph.questionSlot(uiState.selectedIndex) else -1

  FlowCanvasScrollToSelectionEffect(selectedSlot, layout, horizontalScroll)

  val drag = remember { DragReorderState() }
  var isPanning by remember { mutableStateOf(false) }
  var isCanvasHovered by remember { mutableStateOf(false) }
  val isGrabbing = isPanning || drag.isDragging
  FlowCanvasCursorEffects(
    showGrab = isCanvasHovered && uiState.isEnabledOnPreviewTarget,
    isGrabbing = isGrabbing,
  )
  val cardWidthPx = with(density) { CardWidth.toPx() }
  val edgeAlpha by animateFloatAsState(if (drag.isDragging) 0.15f else 1f)
  val verticalScroll = rememberScrollState()

  val draggingSlot =
    remember(drag.draggingKey, form) {
      val idx = form.indexOf(drag.draggingKey ?: "")
      if (idx >= 0) FormFlowGraph.questionSlot(idx) else -1
    }
  val draggingSlotLeftPx =
    if (draggingSlot >= 0) with(density) { layout.x(draggingSlot).toPx() } else 0f
  val draggedCenterXDp =
    with(density) { (draggingSlotLeftPx + drag.offset + cardWidthPx / 2).toDp() }
  val hoveredSectionId: String? =
    if (drag.isDragging) layout.hoveredSectionId(drag.targetIndex, draggedCenterXDp) else null

  CompositionLocalProvider(LocalDisabledQuestionTypes provides uiState.disabledQuestionTypes) {
    Box(
      modifier =
        modifier.flowCanvasInteractions(
          isGrabbing = isGrabbing,
          isDragging = drag.isDragging,
          horizontalScroll = horizontalScroll,
          verticalScroll = verticalScroll,
          onHoveredChange = { isCanvasHovered = it },
          onPanningChange = { isPanning = it },
        )
    ) {
      // Clicking empty canvas selects the Form itself, showing Form properties.
      FlowCanvasBoard(
        uiState = uiState,
        edges = edges,
        layout = layout,
        selectedSlot = selectedSlot,
        edgeAlpha = edgeAlpha,
        drag = drag,
        hoveredSectionId = hoveredSectionId,
        horizontalScroll = horizontalScroll,
        selectionActions = selectionActions,
        questionActions = questionActions,
        sectionActions = sectionActions,
        choiceActions = choiceActions,
      )
    }
  }
}

@Composable
private fun FlowCanvasBoard(
  uiState: FormEditorUiState,
  edges: List<FlowEdge>,
  layout: FlowLayout,
  selectedSlot: Int,
  edgeAlpha: Float,
  drag: DragReorderState,
  hoveredSectionId: String?,
  horizontalScroll: androidx.compose.foundation.ScrollState,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
) {
  val form = uiState.form
  val colors = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.width(layout.totalWidth)
        .height(layout.totalHeight)
        .backdropClickable(
          indication = null,
          interactionSource = remember { MutableInteractionSource() },
          onClick = selectionActions::selectForm,
        )
  ) {
    FlowCanvasEdgesLayer(
      edges = edges,
      layout = layout,
      selectedSlot = selectedSlot,
      edgeAlpha = edgeAlpha,
    )
    FlowSectionFrames(
      uiState = uiState,
      layout = layout,
      hoveredSectionId = hoveredSectionId,
      selectionActions = selectionActions,
      questionActions = questionActions,
      sectionActions = sectionActions,
    )
    FlowConditionPills(uiState = uiState, edges = edges, layout = layout)
    LaunchButtonNode(
      text =
        form.effectiveCollectDataButtonLabel.ifBlank {
          stringResource(Res.string.formeditor_untitled_form)
        },
      modifier = Modifier.offset(layout.x(0), layout.top(0)),
      isSelected = uiState.isFormSelected,
      onClick = selectionActions::selectForm,
    )
    FlowCanvasQuestionCards(
      uiState = uiState,
      layout = layout,
      drag = drag,
      hoveredSectionId = hoveredSectionId,
      horizontalScroll = horizontalScroll,
      selectionActions = selectionActions,
      questionActions = questionActions,
      sectionActions = sectionActions,
      choiceActions = choiceActions,
    )
    FlowDropIndicator(uiState = uiState, drag = drag, layout = layout)
    TerminalNode(
      text = stringResource(Res.string.formeditor_review_and_submit),
      isSelected = uiState.isFormSelected,
      onClick = selectionActions::selectForm,
      modifier = Modifier.offset(layout.x(layout.endSlot), layout.top(layout.endSlot)),
    )
    Text(
      text = SaveToRules.outcome(form, uiState.saveTarget),
      style = MaterialTheme.typography.labelSmall,
      color = colors.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier =
        Modifier.offset(
            layout.x(layout.endSlot) - SlotGap / 2,
            layout.top(layout.endSlot) + TerminalHeight + 8.dp,
          )
          .width(TerminalWidth + SlotGap),
    )
  }
}

@Composable
private fun FlowCanvasScrollToSelectionEffect(
  selectedSlot: Int,
  layout: FlowLayout,
  horizontalScroll: androidx.compose.foundation.ScrollState,
) {
  val density = LocalDensity.current
  // Keep the selected screen in view (e.g. after adding or reordering). This jumps rather than
  // animating: while an animated scroll is in progress the scroll container consumes the next
  // pointer down to stop it, which swallowed the user's next click on a screen card.
  LaunchedEffect(selectedSlot, layout.slotCount) {
    if (selectedSlot < 0) return@LaunchedEffect
    val left = with(density) { (layout.x(selectedSlot) - SlotGap).roundToPx() }
    val right = with(density) { (layout.x(selectedSlot) + CardWidth + SlotGap).roundToPx() }
    val viewportEnd = horizontalScroll.value + horizontalScroll.viewportSize
    when {
      left < horizontalScroll.value -> horizontalScroll.scrollTo(left.coerceAtLeast(0))
      right > viewportEnd && horizontalScroll.viewportSize > 0 ->
        horizontalScroll.scrollTo(right - horizontalScroll.viewportSize)
    }
  }
}

@Composable
private fun FlowCanvasCursorEffects(showGrab: Boolean, isGrabbing: Boolean) {
  DisposableEffect(showGrab) {
    if (showGrab) showPlatformGrabCursor(true)
    onDispose { if (showGrab) showPlatformGrabCursor(false) }
  }
  DisposableEffect(isGrabbing) {
    if (isGrabbing) showPlatformGrabbingCursor(true)
    onDispose { if (isGrabbing) showPlatformGrabbingCursor(false) }
  }
}

private fun Modifier.flowCanvasInteractions(
  isGrabbing: Boolean,
  isDragging: Boolean,
  horizontalScroll: androidx.compose.foundation.ScrollState,
  verticalScroll: androidx.compose.foundation.ScrollState,
  onHoveredChange: (Boolean) -> Unit,
  onPanningChange: (Boolean) -> Unit,
): Modifier =
  this.pointerHoverIcon(
      icon = if (isGrabbing) GrabbingPointerIcon else GrabPointerIcon,
      overrideDescendants = isGrabbing,
    )
    .pointerInput(Unit) {
      awaitPointerEventScope {
        while (true) {
          when (awaitPointerEvent().type) {
            PointerEventType.Enter -> onHoveredChange(true)
            PointerEventType.Exit -> onHoveredChange(false)
          }
        }
      }
    }
    .horizontalScroll(horizontalScroll)
    .verticalScroll(verticalScroll)
    .pointerInput(isDragging) {
      // Pans the canvas. Like screen reordering, a pan only starts past [MouseDragSlop]:
      // Compose's default mouse slop (0.125 dp) turned slightly-moving clicks on screen cards
      // into pans that cancelled the click.
      if (isDragging) return@pointerInput
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val (start, travel) =
          awaitDragPastSlop(down, dragSlopFor(down), DragAxis.HORIZONTAL) ?: return@awaitEachGesture
        onPanningChange(true)
        try {
          horizontalScroll.dispatchRawDelta(-travel.x)
          verticalScroll.dispatchRawDelta(-travel.y)
          horizontalDrag(start.id) { change ->
            val delta = change.positionChange()
            horizontalScroll.dispatchRawDelta(-delta.x)
            verticalScroll.dispatchRawDelta(-delta.y)
            change.consume()
          }
        } finally {
          onPanningChange(false)
        }
      }
    }

@Composable
private fun FlowCanvasEdgesLayer(
  edges: List<FlowEdge>,
  layout: FlowLayout,
  selectedSlot: Int,
  edgeAlpha: Float,
) {
  val colors = MaterialTheme.colorScheme
  Canvas(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = edgeAlpha }) {
    edges.forEach { edge ->
      val highlighted = selectedSlot >= 0 && (edge.from == selectedSlot || edge.to == selectedSlot)
      val baseColor =
        when (edge.kind) {
          FlowEdgeKind.NEXT -> colors.outline
          FlowEdgeKind.CONDITIONAL -> colors.primary
          FlowEdgeKind.SKIP -> colors.tertiary
        }
      val color =
        if (selectedSlot >= 0 && !highlighted) baseColor.copy(alpha = 0.45f) else baseColor
      drawFlowEdge(edge, layout, color, strokeWidthDp = if (highlighted) 3.dp else 2.dp)
    }
  }
}

@Composable
private fun FlowCanvasQuestionCards(
  uiState: FormEditorUiState,
  layout: FlowLayout,
  drag: DragReorderState,
  hoveredSectionId: String?,
  horizontalScroll: androidx.compose.foundation.ScrollState,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
) {
  val form = uiState.form
  val density = LocalDensity.current
  val pitchPx = with(density) { (CardWidth + SlotGap).toPx() }
  val cardWidthPx = with(density) { CardWidth.toPx() }
  val edgeZonePx = with(density) { 56.dp.toPx() }
  val handleAddSection: (Int?) -> Unit = { idx ->
    selectionActions.selectSection(sectionActions.addSection("Section", false, atIndex = idx))
  }
  val handleAddRepeatedSection: (Int?) -> Unit = { idx ->
    selectionActions.selectSection(sectionActions.addSection("Section", true, atIndex = idx))
  }

  // Hoverable "+" between Start and Q1 (or Q0)
  if (!uiState.isReadOnly) {
    AddQuestionAffordance(
      centerX = layout.x(0) + layout.width(0) + SlotGap / 2,
      centerY = layout.midY,
      atIndex = 0,
      onAdd = { type, idx -> questionActions.addQuestion(type, idx, sectionId = "") },
      onAddSection = handleAddSection,
      onAddRepeatedSection = handleAddRepeatedSection,
      alwaysVisible = false,
    )
  }

  val dragContext =
    FlowCardDragContext(
      drag = drag,
      hoveredSectionId = hoveredSectionId,
      horizontalScroll = horizontalScroll,
      pitchPx = pitchPx,
      cardWidthPx = cardWidthPx,
      edgeZonePx = edgeZonePx,
    )
  val cardActions =
    FlowCardActions(
      selection = selectionActions,
      question = questionActions,
      choice = choiceActions,
      onAddSection = handleAddSection,
      onAddRepeatedSection = handleAddRepeatedSection,
    )

  form.questions.forEachIndexed { index, question ->
    val slot = FormFlowGraph.questionSlot(index)
    key(question.key) {
      FlowCanvasQuestionCardItem(
        index = index,
        slot = slot,
        question = question,
        uiState = uiState,
        layout = layout,
        dragContext = dragContext,
        actions = cardActions,
      )
    }
  }
  if (!uiState.isReadOnly) {
    FlowCanvasGhostCard(form, layout, selectionActions, questionActions, sectionActions)
  }
}

private data class FlowCardDragContext(
  val drag: DragReorderState,
  val hoveredSectionId: String?,
  val horizontalScroll: androidx.compose.foundation.ScrollState,
  val pitchPx: Float,
  val cardWidthPx: Float,
  val edgeZonePx: Float,
)

private data class FlowCardActions(
  val selection: FormSelectionActions,
  val question: QuestionActions,
  val choice: ChoiceActions,
  val onAddSection: (Int?) -> Unit,
  val onAddRepeatedSection: (Int?) -> Unit,
)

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

@Composable
private fun FlowCanvasQuestionCardItem(
  index: Int,
  slot: Int,
  question: EditorQuestion,
  uiState: FormEditorUiState,
  layout: FlowLayout,
  dragContext: FlowCardDragContext,
  actions: FlowCardActions,
) {
  val form = uiState.form
  val isDragged = dragContext.drag.draggingKey == question.key
  val inlineEdit =
    if (uiState.isReadOnly) {
      null
    } else {
      ScreenInlineEditActions(
        onChangeType = { type ->
          actions.selection.select(question.key)
          actions.question.changeType(question.key, type)
        },
        onUpdateLabel = { label -> actions.question.updateQuestionLabel(question.key, label) },
        onUpdateHint = { hint -> actions.question.updateQuestionHint(question.key, hint) },
        onUpdateChoiceLabel = { idx, label ->
          actions.choice.updateChoiceLabel(question.key, idx, label)
        },
        onAddChoice = {
          actions.selection.select(question.key)
          addInlineChoice(question, actions.choice, actions.question)
        },
        onRemoveChoice = { idx ->
          actions.selection.select(question.key)
          actions.choice.removeChoice(question.key, idx)
        },
        onMoveChoice = { from, to ->
          actions.selection.select(question.key)
          actions.choice.moveChoice(question.key, from, to)
        },
      )
    }
  val cardModifier =
    flowCanvasQuestionCardModifier(
      index = index,
      slot = slot,
      question = question,
      uiState = uiState,
      layout = layout,
      dragContext = dragContext,
      actions = actions,
    )
  ScreenPreviewCard(
    index = index,
    question = question,
    form = form,
    datasets = uiState.datasets,
    isSelected = question.key == uiState.selectedKey,
    hasIssues = uiState.issuesFor(question.key).isNotEmpty(),
    isLinked = question.conceptLink != null,
    isDragged = isDragged,
    showDragHandle = !uiState.isReadOnly,
    activeLanguage = uiState.activeLanguage,
    defaultLanguage = uiState.defaultLanguage,
    onClick = { actions.selection.select(question.key) },
    inlineEdit = inlineEdit,
    modifier = cardModifier,
  )
  if (!uiState.isReadOnly) {
    AddQuestionAffordance(
      centerX = layout.x(slot) + layout.width(slot) + SlotGap / 2,
      centerY = layout.top(slot) + layout.height(slot) / 2,
      atIndex = index + 1,
      onAdd = { type, idx ->
        actions.question.addQuestion(type, idx, sectionId = question.sectionId)
      },
      onAddSection = actions.onAddSection,
      onAddRepeatedSection = actions.onAddRepeatedSection,
      alwaysVisible = false,
    )
  }
}

@Composable
private fun flowCanvasQuestionCardModifier(
  index: Int,
  slot: Int,
  question: org.openforis.collectone.app.domain.model.editor.EditorQuestion,
  uiState: FormEditorUiState,
  layout: FlowLayout,
  dragContext: FlowCardDragContext,
  actions: FlowCardActions,
): Modifier {
  val density = LocalDensity.current
  val drag = dragContext.drag
  val isDragged = drag.draggingKey == question.key
  val shift by
    animateFloatAsState(
      targetValue = drag.shiftFor(index) * dragContext.pitchPx,
      animationSpec = if (drag.isDragging) spring() else snap(),
    )
  val slotLeftPx = with(density) { layout.x(slot).toPx() }
  val baseCardModifier =
    Modifier.offset(layout.x(slot), layout.top(slot))
      .zIndex(if (isDragged) 1f else 0f)
      .graphicsLayer {
        translationX = if (isDragged) drag.offset else shift
        val lift = if (isDragged) 1.04f else 1f
        scaleX = lift
        scaleY = lift
        shadowElevation = if (isDragged) 12.dp.toPx() else 0f
      }
  if (uiState.isReadOnly) return baseCardModifier
  return baseCardModifier.dragToReorder(
    state = drag,
    key = question.key,
    index = index,
    count = uiState.form.questions.size,
    pitchPx = dragContext.pitchPx,
    axis = DragAxis.HORIZONTAL,
    onMove = { key, to ->
      actions.question.moveQuestionTo(key, to, targetSectionId = dragContext.hoveredSectionId ?: "")
      actions.selection.select(key)
    },
    autoScroll = {
      dispatchHorizontalAutoScroll(
        slotLeftPx = slotLeftPx,
        dragOffset = drag.offset,
        cardWidthPx = dragContext.cardWidthPx,
        edgeZonePx = dragContext.edgeZonePx,
        horizontalScroll = dragContext.horizontalScroll,
      )
    },
  )
}

private fun dispatchHorizontalAutoScroll(
  slotLeftPx: Float,
  dragOffset: Float,
  cardWidthPx: Float,
  edgeZonePx: Float,
  horizontalScroll: androidx.compose.foundation.ScrollState,
): Float {
  val left = slotLeftPx + dragOffset - horizontalScroll.value
  val viewport = horizontalScroll.viewportSize.toFloat()
  val step =
    when {
      left < edgeZonePx -> -24f
      left + cardWidthPx > viewport - edgeZonePx -> 24f
      else -> 0f
    }
  return if (step == 0f) 0f else horizontalScroll.dispatchRawDelta(step)
}

@Composable
private fun FlowCanvasGhostCard(
  form: org.openforis.collectone.app.domain.model.editor.EditorForm,
  layout: FlowLayout,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
) {
  val lastEndSectionId = form.sections.lastOrNull()?.id
  GhostQuestionCard(
    atIndex = form.questions.size,
    onAdd = { type, idx ->
      questionActions.addQuestion(type, idx, sectionId = "", afterSectionId = lastEndSectionId)
    },
    onAddSection = { idx ->
      val secId =
        sectionActions.addSection(
          "Section",
          repeatable = false,
          atIndex = idx,
          afterSectionId = lastEndSectionId,
        )
      selectionActions.selectSection(secId)
    },
    onAddRepeatedSection = { idx ->
      val secId =
        sectionActions.addSection(
          "Section",
          repeatable = true,
          atIndex = idx,
          afterSectionId = lastEndSectionId,
        )
      selectionActions.selectSection(secId)
    },
    modifier = Modifier.offset(layout.ghostX, layout.cardTop),
  )
}

/** Marks where the dragged question would be dropped. */
@Composable
private fun FlowDropIndicator(
  uiState: FormEditorUiState,
  drag: DragReorderState,
  layout: FlowLayout,
) {
  val form = uiState.form
  val colors = MaterialTheme.colorScheme
  if (
    drag.isDragging && drag.targetIndex in 0..form.questions.size && form.questions.isNotEmpty()
  ) {
    val dropSlot =
      if (drag.targetIndex < form.questions.size) {
        FormFlowGraph.questionSlot(drag.targetIndex)
      } else {
        FormFlowGraph.questionSlot(form.questions.size - 1)
      }
    val dropIndicatorX =
      if (drag.targetIndex < form.questions.size) {
        layout.x(dropSlot) - SlotGap / 2
      } else {
        layout.x(dropSlot) + CardWidth + SlotGap / 2
      }
    Surface(
      modifier =
        Modifier.offset(dropIndicatorX - 2.dp, layout.cardTop)
          .width(4.dp)
          .height(CardHeight)
          .zIndex(10f),
      color = colors.primary,
      shape = RoundedCornerShape(2.dp),
      shadowElevation = 4.dp,
    ) {}
  }
}
