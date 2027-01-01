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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.FlowEdge
import org.openforis.collectone.app.domain.model.editor.FlowEdgeKind
import org.openforis.collectone.app.domain.model.editor.FormFlowGraph
import org.openforis.collectone.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.ui.LocalInteractivePointerIcon
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.backdropClickable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_question_here
import org.openforis.collectone.web.resources.formeditor_collect_data
import org.openforis.collectone.web.resources.formeditor_untitled_form
import org.openforis.collectone.web.ui.common.WebFormPanelChrome
import org.openforis.collectone.web.ui.common.WebFormPanelWidth
import org.openforis.collectone.web.ui.common.showPlatformGrabbingCursor
import org.openforis.collectone.web.ui.formeditor.AddQuestionMenu
import org.openforis.collectone.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.web.ui.formeditor.FormSettingsActions
import org.openforis.collectone.web.ui.formeditor.GoogleEarthIncompatibleQuestionsBanner
import org.openforis.collectone.web.ui.formeditor.LocalDisabledQuestionTypes
import org.openforis.collectone.web.ui.formeditor.PlatformDisabledBanner
import org.openforis.collectone.web.ui.formeditor.QuestionActions
import org.openforis.collectone.web.ui.formeditor.SectionActions
import org.openforis.collectone.web.ui.formeditor.UnavailablePreviewArea
import org.openforis.collectone.web.ui.formeditor.activeLanguage
import org.openforis.collectone.web.ui.formeditor.canvas.buildScreenInlineEditActions
import org.openforis.collectone.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.web.ui.formeditor.form

internal val WebWireframeCardHeight = 140.dp

private val WebWireframeCardGap = 10.dp

private val WebPanelContentPadding = 14.dp

private val WebPanelTopMargin = 56.dp

internal val WebWireframeGhostHeight = 56.dp

internal val WebSkipRailWidth = 68.dp

private val WebPanelHeaderOffset = 68.dp

/**
 * The editor canvas in [FormPreviewTarget.WEB] mode: renders a minimalist skeleton-style wireframe
 * of the web dashboard behind the right-hand [WebFormPanelChrome]. Inside the panel, questions
 * mirror the web dashboard's `CompactQuestionCard` with in-place editing, vertical drag reordering,
 * bidirectional focus sync with the properties panel, external curved conditional skip arcs along
 * the left margin, and a dashed ghost card at the bottom.
 */
@Composable
internal fun WebLayoutCanvasPanel(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  settingsActions: FormSettingsActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  choiceActions: ChoiceActions,
  modifier: Modifier = Modifier,
) {
  val form = uiState.form
  var isZoomedIn by remember { mutableStateOf(false) }
  val scrollState = rememberScrollState()
  val layoutMetrics = remember { WebPanelLayoutMetrics() }
  val questionDrag = remember { WebCardDragReorderState() }
  var isChoiceDragging by remember { mutableStateOf(false) }
  val isAnyDragActive = questionDrag.isDragging || isChoiceDragging
  val skipRailAlpha by animateFloatAsState(if (questionDrag.isDragging) 0.15f else 1f)

  LaunchedEffect(form.questions.size) { layoutMetrics.trimCards(form.questions.size) }
  DisposableEffect(questionDrag.isDragging) {
    if (questionDrag.isDragging) showPlatformGrabbingCursor(true)
    onDispose { if (questionDrag.isDragging) showPlatformGrabbingCursor(false) }
  }

  CompositionLocalProvider(LocalDisabledQuestionTypes provides uiState.disabledQuestionTypes) {
    Column(modifier = modifier.fillMaxSize()) {
      PlatformDisabledBanner(uiState, settingsActions)
      GoogleEarthIncompatibleQuestionsBanner(uiState)
      UnavailablePreviewArea(uiState, Modifier.weight(1f).fillMaxWidth()) {
        WebLayoutCanvasBody(
          uiState = uiState,
          isZoomedIn = isZoomedIn,
          onToggleZoom = { isZoomedIn = !isZoomedIn },
          scrollState = scrollState,
          layoutMetrics = layoutMetrics,
          questionDrag = questionDrag,
          isAnyDragActive = isAnyDragActive,
          skipRailAlpha = skipRailAlpha,
          onChoiceDraggingChange = { isChoiceDragging = it },
          actions =
            WebPanelCardActions(
              selection = selectionActions,
              question = questionActions,
              section = sectionActions,
              choice = choiceActions,
            ),
        )
      }
    }
  }
}

@Composable
private fun WebLayoutCanvasBody(
  uiState: FormEditorUiState,
  isZoomedIn: Boolean,
  onToggleZoom: () -> Unit,
  scrollState: ScrollState,
  layoutMetrics: WebPanelLayoutMetrics,
  questionDrag: WebCardDragReorderState,
  isAnyDragActive: Boolean,
  skipRailAlpha: Float,
  onChoiceDraggingChange: (Boolean) -> Unit,
  actions: WebPanelCardActions,
) {
  val form = uiState.form
  val colors = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(colors.surfaceContainer)
        .backdropClickable(
          indication = null,
          interactionSource = remember { MutableInteractionSource() },
          onClick = actions.selection::selectForm,
        )
  ) {
    WebDashboardWireframeBackdrop(isZoomedIn = isZoomedIn, modifier = Modifier.fillMaxSize())
    Row(
      modifier =
        Modifier.align(Alignment.TopEnd)
          .fillMaxHeight()
          .verticalScroll(scrollState, enabled = !isAnyDragActive)
          .padding(top = WebPanelTopMargin, end = 20.dp, bottom = 72.dp),
      verticalAlignment = Alignment.Top,
    ) {
      WebFlowSkipRail(
        questionCount = form.questions.size,
        edges = uiState.flowEdges,
        selectedIndex = uiState.selectedIndex,
        metrics = layoutMetrics,
        includeGhost = !uiState.isReadOnly,
        modifier = Modifier.graphicsLayer { alpha = skipRailAlpha },
      )
      WebFormPanelChrome(
        title = form.title.ifBlank { stringResource(Res.string.formeditor_untitled_form) },
        subtitle = stringResource(Res.string.formeditor_collect_data),
        modifier =
          Modifier.width(WebFormPanelWidth).onGloballyPositioned { coords ->
            layoutMetrics.recordPanelHeight(coords.size.height.toFloat())
          },
      ) {
        Box(
          modifier =
            Modifier.fillMaxWidth().onGloballyPositioned { coords ->
              layoutMetrics.recordCardsBoxTop(coords.positionInParent().y)
            }
        ) {
          WebFormPanelCardsColumn(
            uiState = uiState,
            isZoomedIn = isZoomedIn,
            onToggleZoom = onToggleZoom,
            scrollState = scrollState,
            metrics = layoutMetrics,
            questionDrag = questionDrag,
            onChoiceDraggingChange = onChoiceDraggingChange,
            actions = actions,
          )
          WebDropIndicator(questionDrag = questionDrag)
          WebStepInsertOverlay(
            form = form,
            isReadOnly = uiState.isReadOnly || questionDrag.isDragging,
            metrics = layoutMetrics,
            selectionActions = actions.selection,
            questionActions = actions.question,
            sectionActions = actions.section,
          )
        }
      }
    }
  }
}

private data class WebPanelCardActions(
  val selection: FormSelectionActions,
  val question: QuestionActions,
  val section: SectionActions,
  val choice: ChoiceActions,
)

private data class WebPanelDragContext(
  val scrollState: ScrollState,
  val metrics: WebPanelLayoutMetrics,
  val questionDrag: WebCardDragReorderState,
  val paddingPx: Float,
  val gapPx: Float,
  val fallbackHeightPx: Float,
  val onChoiceDraggingChange: (Boolean) -> Unit,
)

@Composable
private fun WebFormPanelCardsColumn(
  uiState: FormEditorUiState,
  isZoomedIn: Boolean,
  onToggleZoom: () -> Unit,
  scrollState: ScrollState,
  metrics: WebPanelLayoutMetrics,
  questionDrag: WebCardDragReorderState,
  onChoiceDraggingChange: (Boolean) -> Unit,
  actions: WebPanelCardActions,
) {
  val form = uiState.form
  val density = LocalDensity.current
  val dragContext =
    WebPanelDragContext(
      scrollState = scrollState,
      metrics = metrics,
      questionDrag = questionDrag,
      paddingPx = with(density) { WebPanelContentPadding.toPx() },
      gapPx = with(density) { WebWireframeCardGap.toPx() },
      fallbackHeightPx = with(density) { WebWireframeCardHeight.toPx() },
      onChoiceDraggingChange = onChoiceDraggingChange,
    )

  Column(
    modifier = Modifier.fillMaxWidth().padding(WebPanelContentPadding),
    verticalArrangement = Arrangement.spacedBy(WebWireframeCardGap),
  ) {
    form.questions.forEachIndexed { index, question ->
      key(question.key) {
        WebPanelQuestionCardItem(
          index = index,
          question = question,
          uiState = uiState,
          isZoomedIn = isZoomedIn,
          onToggleZoom = onToggleZoom,
          dragContext = dragContext,
          actions = actions,
        )
      }
    }
    form.sections
      .filter { form.questionsIn(it.id).isEmpty() }
      .forEach { emptySection ->
        WebEmptySectionCard(
          section = emptySection,
          form = form,
          datasets = uiState.datasets,
          isSelected = uiState.selectedSectionId == emptySection.id,
          hasIssues = uiState.issuesForSection(emptySection.id).isNotEmpty(),
          onClick = { actions.selection.selectSection(emptySection.id) },
        )
      }
    if (!uiState.isReadOnly) {
      WebPanelGhostItem(form = form, actions = actions)
    }
    Box(
      modifier =
        Modifier.fillMaxWidth().onGloballyPositioned { coords ->
          metrics.recordFooter(
            dragContext.paddingPx + coords.positionInParent().y + coords.size.height / 2f
          )
        }
    ) {
      WebWireframeSubmitFooter(
        questionCount = form.questions.size,
        isSelected = uiState.isFormSelected,
        onClick = actions.selection::selectForm,
      )
    }
  }
}

@Composable
private fun WebPanelQuestionCardItem(
  index: Int,
  question: EditorQuestion,
  uiState: FormEditorUiState,
  isZoomedIn: Boolean,
  onToggleZoom: () -> Unit,
  dragContext: WebPanelDragContext,
  actions: WebPanelCardActions,
) {
  val form = uiState.form
  val questionDrag = dragContext.questionDrag
  val metrics = dragContext.metrics
  val isDragged = questionDrag.draggingKey == question.key
  val shift by
    animateFloatAsState(
      targetValue = questionDrag.shiftPxFor(index),
      animationSpec = if (questionDrag.isDragging) spring() else snap(),
    )
  val inlineEdit =
    buildScreenInlineEditActions(
      question = question,
      isReadOnly = uiState.isReadOnly,
      selectionActions = actions.selection,
      questionActions = actions.question,
      choiceActions = actions.choice,
    )
  val headerDragModifier =
    webPanelCardHeaderDragModifier(
      index = index,
      question = question,
      questionCount = form.questions.size,
      isReadOnly = uiState.isReadOnly,
      dragContext = dragContext,
      actions = actions,
    )

  WebWireframeQuestionCard(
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
    isZoomedIn = isZoomedIn,
    onToggleZoom = onToggleZoom,
    onClick = { actions.selection.select(question.key) },
    onSelectSection = actions.selection::selectSection,
    inlineEdit = inlineEdit,
    headerDragModifier = headerDragModifier,
    onChoiceDraggingChange = dragContext.onChoiceDraggingChange,
    modifier =
      Modifier.onGloballyPositioned { coords ->
          if (!questionDrag.isDragging) {
            metrics.recordCard(
              index = index,
              topInBoxPx = dragContext.paddingPx + coords.positionInParent().y,
              heightPx = coords.size.height.toFloat(),
            )
          }
        }
        .zIndex(if (isDragged) 1f else 0f)
        .graphicsLayer {
          translationY = if (isDragged) questionDrag.offset else shift
          shadowElevation = if (isDragged) 8.dp.toPx() else 0f
        },
  )
}

@Composable
private fun webPanelCardHeaderDragModifier(
  index: Int,
  question: EditorQuestion,
  questionCount: Int,
  isReadOnly: Boolean,
  dragContext: WebPanelDragContext,
  actions: WebPanelCardActions,
): Modifier {
  if (isReadOnly) return Modifier
  val density = LocalDensity.current
  val panelTopMarginPx = with(density) { WebPanelTopMargin.toPx() }
  val headerHeightPx = with(density) { 44.dp.toPx() }
  val edgeZonePx = with(density) { 56.dp.toPx() }
  val metrics = dragContext.metrics
  val questionDrag = dragContext.questionDrag
  return Modifier.webCardDragToReorder(
    state = questionDrag,
    key = question.key,
    index = index,
    count = questionCount,
    gapPx = dragContext.gapPx,
    boundsSnapshot = {
      metrics.resolvedBounds(
        count = questionCount,
        topPaddingPx = dragContext.paddingPx,
        fallbackHeightPx = dragContext.fallbackHeightPx,
        gapPx = dragContext.gapPx,
      )
    },
    onMove = { key, toIndex ->
      actions.question.moveQuestionTo(key, toIndex)
      actions.selection.select(key)
    },
    autoScroll = {
      val cardTop =
        metrics.cardBoundsInBox[index]?.first
          ?: (dragContext.paddingPx + index * dragContext.fallbackHeightPx)
      dispatchVerticalAutoScroll(
        cardTopInBoxPx = cardTop,
        cardsBoxTopInPanelPx = metrics.cardsBoxTopInPanelPx,
        panelTopMarginPx = panelTopMarginPx,
        dragOffset = questionDrag.offset,
        headerHeightPx = headerHeightPx,
        edgeZonePx = edgeZonePx,
        verticalScroll = dragContext.scrollState,
      )
    },
  )
}

@Composable
private fun WebPanelGhostItem(form: EditorForm, actions: WebPanelCardActions) {
  val lastEndSectionId = form.sections.lastOrNull()?.id
  WebGhostQuestionCard(
    atIndex = form.questions.size,
    onAdd = { type, idx ->
      actions.question.addQuestion(type, idx, sectionId = "", afterSectionId = lastEndSectionId)
    },
    onAddSection = { idx ->
      val secId =
        actions.section.addSection(
          "Section",
          repeatable = false,
          atIndex = idx,
          afterSectionId = lastEndSectionId,
        )
      actions.selection.selectSection(secId)
    },
    onAddRepeatedSection = { idx ->
      val secId =
        actions.section.addSection(
          "Section",
          repeatable = true,
          atIndex = idx,
          afterSectionId = lastEndSectionId,
        )
      actions.selection.selectSection(secId)
    },
  )
}

private fun dispatchVerticalAutoScroll(
  cardTopInBoxPx: Float,
  cardsBoxTopInPanelPx: Float,
  panelTopMarginPx: Float,
  dragOffset: Float,
  headerHeightPx: Float,
  edgeZonePx: Float,
  verticalScroll: ScrollState,
): Float {
  val viewport = verticalScroll.viewportSize.toFloat()
  if (viewport <= 0f) return 0f
  val topInViewport =
    panelTopMarginPx + cardsBoxTopInPanelPx + cardTopInBoxPx + dragOffset - verticalScroll.value
  val step =
    when {
      topInViewport < edgeZonePx -> -24f
      topInViewport + headerHeightPx > viewport - edgeZonePx -> 24f
      else -> 0f
    }
  return if (step == 0f) 0f else verticalScroll.dispatchRawDelta(step)
}

@Composable
private fun WebDropIndicator(questionDrag: WebCardDragReorderState) {
  val dropYPx = questionDrag.dropIndicatorYInBoxPx() ?: return
  val density = LocalDensity.current
  val dropY = with(density) { dropYPx.toDp() }
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = WebPanelContentPadding)
        .offset(y = (dropY - 2.dp).coerceAtLeast(0.dp))
        .height(4.dp)
        .zIndex(10f),
    color = MaterialTheme.colorScheme.primary,
    shape = RoundedCornerShape(2.dp),
    shadowElevation = 4.dp,
  ) {}
}

/**
 * Curved vertical flow & conditional skip lines drawn along the outside left edge of the web form
 * panel so authors can see sequential transitions and conditional skips in Web layout mode.
 */
@Composable
private fun WebFlowSkipRail(
  questionCount: Int,
  edges: List<FlowEdge>,
  selectedIndex: Int,
  metrics: WebPanelLayoutMetrics,
  includeGhost: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val density = LocalDensity.current
  val selectedSlot = if (selectedIndex >= 0) FormFlowGraph.questionSlot(selectedIndex) else -1
  val stepPitch = WebWireframeCardHeight + WebWireframeCardGap
  val ghostExtra = if (includeGhost) WebWireframeGhostHeight + WebWireframeCardGap else 0.dp
  val fallbackHeight = WebPanelHeaderOffset + stepPitch * questionCount + ghostExtra + 48.dp
  val totalHeight =
    if (metrics.panelTotalHeightPx > 0f) {
      with(density) { metrics.panelTotalHeightPx.toDp() }
    } else {
      fallbackHeight
    }

  Canvas(modifier = modifier.width(WebSkipRailWidth).height(totalHeight)) {
    val railRight = size.width - 4.dp.toPx()
    val headerOffsetPx =
      if (metrics.cardsBoxTopInPanelPx > 0f) metrics.cardsBoxTopInPanelPx
      else WebPanelHeaderOffset.toPx()
    val slotY: (Int) -> Float = { slot ->
      when {
        slot <= 0 ->
          if (metrics.cardsBoxTopInPanelPx > 0f) metrics.cardsBoxTopInPanelPx / 2f
          else (WebPanelHeaderOffset - 18.dp).toPx()
        slot in 1..questionCount -> {
          val measured = metrics.cardBoundsInBox[slot - 1]
          if (measured != null) {
            headerOffsetPx + (measured.first + measured.second) / 2f
          } else {
            (WebPanelHeaderOffset + stepPitch * (slot - 1) + WebWireframeCardHeight / 2).toPx()
          }
        }
        else ->
          if (metrics.footerCenterYInBoxPx >= 0f) {
            headerOffsetPx + metrics.footerCenterYInBoxPx
          } else {
            (WebPanelHeaderOffset + stepPitch * questionCount + ghostExtra + 20.dp).toPx()
          }
      }
    }
    edges.forEach { edge ->
      drawWebSkipRailEdge(
        edge = edge,
        selectedSlot = selectedSlot,
        railRight = railRight,
        startY = slotY(edge.from),
        endY = slotY(edge.to),
        colors = colors,
      )
    }
  }
}

private fun DrawScope.drawWebSkipRailEdge(
  edge: FlowEdge,
  selectedSlot: Int,
  railRight: Float,
  startY: Float,
  endY: Float,
  colors: ColorScheme,
) {
  val highlighted = selectedSlot >= 0 && (edge.from == selectedSlot || edge.to == selectedSlot)
  val baseColor =
    when (edge.kind) {
      FlowEdgeKind.NEXT -> colors.outline
      FlowEdgeKind.CONDITIONAL -> colors.primary
      FlowEdgeKind.SKIP -> colors.tertiary
    }
  val color = if (selectedSlot >= 0 && !highlighted) baseColor.copy(alpha = 0.45f) else baseColor
  val strokePx = (if (highlighted) 2.5.dp else 1.75.dp).toPx()
  val dash =
    if (edge.kind == FlowEdgeKind.NEXT) null else PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
  if (edge.span <= 1) {
    val x = railRight - 8.dp.toPx()
    val start = Offset(x, startY + 14.dp.toPx())
    val end = Offset(x, endY - 14.dp.toPx())
    if (end.y > start.y) {
      drawLine(color, start, end, strokeWidth = strokePx, pathEffect = dash)
      drawWebArrowHead(tip = end, from = start, color = color)
    }
    return
  }
  val depth = (18.dp + 10.dp * (edge.span - 2).coerceIn(0, 4)).toPx()
  val apexX = (railRight - depth).coerceAtLeast(6.dp.toPx())
  val path =
    Path().apply {
      moveTo(railRight, startY)
      cubicTo(apexX, startY, apexX, endY, railRight, endY)
    }
  drawPath(path, color, style = Stroke(width = strokePx, pathEffect = dash))
  drawWebArrowHead(tip = Offset(railRight, endY), from = Offset(apexX, endY), color = color)
}

private fun DrawScope.drawWebArrowHead(tip: Offset, from: Offset, color: Color) {
  val angle = atan2(tip.y - from.y, tip.x - from.x)
  val length = 7.dp.toPx()
  val spread = 0.45f
  val path =
    Path().apply {
      moveTo(tip.x, tip.y)
      lineTo(tip.x - length * cos(angle - spread), tip.y - length * sin(angle - spread))
      lineTo(tip.x - length * cos(angle + spread), tip.y - length * sin(angle + spread))
      close()
    }
  drawPath(path, color)
}

/**
 * Hover-revealed `+` insertion buttons overlaid at the top and between stacked question cards in
 * [WebLayoutCanvasPanel] without altering vertical layout metrics when idle.
 */
@Composable
private fun WebStepInsertOverlay(
  form: EditorForm,
  isReadOnly: Boolean,
  metrics: WebPanelLayoutMetrics,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
) {
  if (isReadOnly) return
  val density = LocalDensity.current
  val gapPx = with(density) { WebWireframeCardGap.toPx() }
  val handleAddSection: (Int?) -> Unit = { idx ->
    val secId = sectionActions.addSection("Section", repeatable = false, atIndex = idx)
    selectionActions.selectSection(secId)
  }
  val handleAddRepeatedSection: (Int?) -> Unit = { idx ->
    val secId = sectionActions.addSection("Section", repeatable = true, atIndex = idx)
    selectionActions.selectSection(secId)
  }
  val cardStep = WebWireframeCardHeight + WebWireframeCardGap
  Box(modifier = Modifier.fillMaxWidth().zIndex(2f)) {
    for (insertIndex in 0..form.questions.size) {
      val centerY =
        insertAffordanceCenterY(
          insertIndex = insertIndex,
          questionCount = form.questions.size,
          metrics = metrics,
          gapPx = gapPx,
          cardStep = cardStep,
          pxToDp = { with(density) { it.toDp() } },
        )
      val inheritedSectionId =
        when {
          insertIndex == 0 -> ""
          insertIndex in form.questions.indices &&
            form.questions[insertIndex - 1].sectionId == form.questions[insertIndex].sectionId ->
            form.questions[insertIndex].sectionId
          else -> ""
        }
      WebInsertStepAffordance(
        centerY = centerY,
        atIndex = insertIndex,
        onAdd = { type, idx ->
          questionActions.addQuestion(type, idx, sectionId = inheritedSectionId)
        },
        onAddSection = handleAddSection,
        onAddRepeatedSection = handleAddRepeatedSection,
        modifier = Modifier.align(Alignment.TopCenter),
      )
    }
  }
}

private fun insertAffordanceCenterY(
  insertIndex: Int,
  questionCount: Int,
  metrics: WebPanelLayoutMetrics,
  gapPx: Float,
  cardStep: Dp,
  pxToDp: (Float) -> Dp,
): Dp {
  val measuredPx =
    when {
      insertIndex == 0 -> metrics.cardBoundsInBox[0]?.first?.div(2f)
      insertIndex < questionCount -> {
        val prevBottom = metrics.cardBoundsInBox[insertIndex - 1]?.second
        val nextTop = metrics.cardBoundsInBox[insertIndex]?.first
        if (prevBottom != null && nextTop != null) (prevBottom + nextTop) / 2f else null
      }
      questionCount > 0 -> metrics.cardBoundsInBox[questionCount - 1]?.second?.plus(gapPx / 2f)
      else -> null
    }
  if (measuredPx != null) return pxToDp(measuredPx)
  return if (insertIndex == 0) {
    WebPanelContentPadding / 2
  } else {
    WebPanelContentPadding + cardStep * insertIndex - WebWireframeCardGap / 2
  }
}

@Composable
private fun WebInsertStepAffordance(
  centerY: Dp,
  atIndex: Int,
  onAdd: (EditorQuestionType, Int?) -> Unit,
  onAddSection: (Int?) -> Unit,
  onAddRepeatedSection: ((Int?) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isHovered by interactionSource.collectIsHoveredAsState()
  var menuExpanded by remember { mutableStateOf(false) }
  val colors = MaterialTheme.colorScheme
  val visible = isHovered || menuExpanded
  val hitHeight = 20.dp
  val buttonSize = 22.dp

  Box(
    modifier =
      modifier
        .offset(y = (centerY - hitHeight / 2).coerceAtLeast(0.dp))
        .size(width = 72.dp, height = hitHeight)
        .hoverable(interactionSource),
    contentAlignment = Alignment.Center,
  ) {
    CompositionLocalProvider(
      LocalMinimumInteractiveComponentSize provides Dp.Unspecified,
      LocalInteractivePointerIcon provides
        if (visible) LocalInteractivePointerIcon.current else PointerIcon.Default,
    ) {
      Surface(
        onClick = { menuExpanded = true },
        shape = CircleShape,
        color = colors.secondary,
        contentColor = colors.onSecondary,
        shadowElevation = if (visible) 3.dp else 0.dp,
        modifier = Modifier.size(buttonSize).graphicsLayer { alpha = if (visible) 1f else 0f },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Outlined.Add,
            contentDescription = stringResource(Res.string.formeditor_add_question_here),
            modifier = Modifier.size(14.dp),
          )
        }
      }
    }
    AddQuestionMenu(
      expanded = menuExpanded,
      onDismiss = { menuExpanded = false },
      onAdd = onAdd,
      atIndex = atIndex,
      onAddSection = onAddSection,
      onAddRepeatedSection = onAddRepeatedSection,
    )
  }
}
