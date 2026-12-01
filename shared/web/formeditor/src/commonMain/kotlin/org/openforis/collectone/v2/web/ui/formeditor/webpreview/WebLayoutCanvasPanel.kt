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
package org.openforis.collectone.v2.web.ui.formeditor.webpreview

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.FlowEdge
import org.openforis.collectone.v2.app.domain.model.editor.FlowEdgeKind
import org.openforis.collectone.v2.app.domain.model.editor.FormFlowGraph
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.core.forms.ui.LocalInteractivePointerIcon
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.backdropClickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_add_question_here
import org.openforis.collectone.v2.web.resources.formeditor_collect_data
import org.openforis.collectone.v2.web.resources.formeditor_untitled_form
import org.openforis.collectone.v2.web.ui.common.WebFormPanelChrome
import org.openforis.collectone.v2.web.ui.common.WebFormPanelWidth
import org.openforis.collectone.v2.web.ui.formeditor.AddQuestionMenu
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.v2.web.ui.formeditor.FormSettingsActions
import org.openforis.collectone.v2.web.ui.formeditor.GoogleEarthIncompatibleQuestionsBanner
import org.openforis.collectone.v2.web.ui.formeditor.LocalDisabledQuestionTypes
import org.openforis.collectone.v2.web.ui.formeditor.PlatformDisabledBanner
import org.openforis.collectone.v2.web.ui.formeditor.QuestionActions
import org.openforis.collectone.v2.web.ui.formeditor.SectionActions
import org.openforis.collectone.v2.web.ui.formeditor.UnavailablePreviewArea
import org.openforis.collectone.v2.web.ui.formeditor.activeLanguage
import org.openforis.collectone.v2.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.v2.web.ui.formeditor.form

internal val WebWireframeCardHeight = 82.dp

private val WebWireframeCardGap = 10.dp

internal val WebWireframeGhostHeight = 56.dp

internal val WebSkipRailWidth = 68.dp

private val WebPanelHeaderOffset = 68.dp

/**
 * The editor canvas in [FormPreviewTarget.WEB] mode: renders a minimalist skeleton-style wireframe
 * of the web dashboard behind the right-hand [WebFormPanelChrome]. Inside the panel, questions are
 * shown as compact wireframe cards with external curved conditional skip arcs along the left margin
 * and a dashed ghost card at the bottom.
 */
@Composable
internal fun WebLayoutCanvasPanel(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  settingsActions: FormSettingsActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
  modifier: Modifier = Modifier,
) {
  val form = uiState.form
  val colors = MaterialTheme.colorScheme
  var isZoomedIn by remember { mutableStateOf(false) }

  androidx.compose.runtime.CompositionLocalProvider(
    LocalDisabledQuestionTypes provides uiState.disabledQuestionTypes
  ) {
    Column(modifier = modifier.fillMaxSize()) {
      PlatformDisabledBanner(uiState, settingsActions)
      GoogleEarthIncompatibleQuestionsBanner(uiState)
      UnavailablePreviewArea(uiState, Modifier.weight(1f).fillMaxWidth()) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(colors.surfaceContainer)
              .backdropClickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = selectionActions::selectForm,
              )
        ) {
          WebDashboardWireframeBackdrop(
            isZoomedIn = isZoomedIn,
            modifier = Modifier.fillMaxSize(),
          )

          Row(
            modifier =
              Modifier.align(Alignment.TopEnd)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(top = 56.dp, end = 20.dp, bottom = 72.dp),
            verticalAlignment = Alignment.Top,
          ) {
            WebFlowSkipRail(
              questionCount = form.questions.size,
              edges = uiState.flowEdges,
              selectedIndex = uiState.selectedIndex,
              includeGhost = !uiState.isReadOnly,
            )
            WebFormPanelChrome(
              title = form.title.ifBlank { stringResource(Res.string.formeditor_untitled_form) },
              subtitle = stringResource(Res.string.formeditor_collect_data),
              modifier = Modifier.width(WebFormPanelWidth),
            ) {
              Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(WebWireframeCardGap),
                ) {
                  form.questions.forEachIndexed { index, question ->
                    key(question.key) {
                      WebWireframeQuestionCard(
                        index = index,
                        question = question,
                        form = form,
                        datasets = uiState.datasets,
                        isSelected = question.key == uiState.selectedKey,
                        hasIssues = uiState.issuesFor(question.key).isNotEmpty(),
                        isLinked = question.conceptLink != null,
                        activeLanguage = uiState.activeLanguage,
                        defaultLanguage = uiState.defaultLanguage,
                        isZoomedIn = isZoomedIn,
                        onToggleZoom = { isZoomedIn = !isZoomedIn },
                        onClick = { selectionActions.select(question.key) },
                        onSelectSection = selectionActions::selectSection,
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
                        onClick = { selectionActions.selectSection(emptySection.id) },
                      )
                    }
                  if (!uiState.isReadOnly) {
                    val lastEndSectionId = form.sections.lastOrNull()?.id
                    WebGhostQuestionCard(
                      atIndex = form.questions.size,
                      onAdd = { type, idx ->
                        questionActions.addQuestion(
                          type,
                          idx,
                          sectionId = "",
                          afterSectionId = lastEndSectionId,
                        )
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
                    )
                  }
                  WebWireframeSubmitFooter(
                    questionCount = form.questions.size,
                    isSelected = uiState.isFormSelected,
                    onClick = selectionActions::selectForm,
                  )
                }
                WebStepInsertOverlay(
                  form = form,
                  isReadOnly = uiState.isReadOnly,
                  selectionActions = selectionActions,
                  questionActions = questionActions,
                  sectionActions = sectionActions,
                )
              }
            }
          }
        }
      }
    }
  }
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
  includeGhost: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val selectedSlot = if (selectedIndex >= 0) FormFlowGraph.questionSlot(selectedIndex) else -1
  val stepPitch = WebWireframeCardHeight + WebWireframeCardGap
  val ghostExtra = if (includeGhost) WebWireframeGhostHeight + WebWireframeCardGap else 0.dp
  val totalCardsHeight = WebPanelHeaderOffset + stepPitch * questionCount + ghostExtra + 48.dp

  Canvas(modifier = modifier.width(WebSkipRailWidth).height(totalCardsHeight)) {
    val railRight = size.width - 4.dp.toPx()
    fun slotY(slot: Int): Float =
      when {
        slot <= 0 -> (WebPanelHeaderOffset - 18.dp).toPx()
        slot in 1..questionCount ->
          (WebPanelHeaderOffset + stepPitch * (slot - 1) + WebWireframeCardHeight / 2).toPx()
        else -> (WebPanelHeaderOffset + stepPitch * questionCount + ghostExtra + 20.dp).toPx()
      }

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
      val strokePx = (if (highlighted) 2.5.dp else 1.75.dp).toPx()
      val dash =
        if (edge.kind == FlowEdgeKind.NEXT) null
        else PathEffect.dashPathEffect(floatArrayOf(10f, 6f))

      val sy = slotY(edge.from)
      val ey = slotY(edge.to)
      if (edge.span <= 1) {
        val x = railRight - 8.dp.toPx()
        val start = Offset(x, sy + 14.dp.toPx())
        val end = Offset(x, ey - 14.dp.toPx())
        if (end.y > start.y) {
          drawLine(color, start, end, strokeWidth = strokePx, pathEffect = dash)
          drawWebArrowHead(tip = end, from = start, color = color)
        }
      } else {
        val depth = (18.dp + 10.dp * (edge.span - 2).coerceIn(0, 4)).toPx()
        val apexX = (railRight - depth).coerceAtLeast(6.dp.toPx())
        val path =
          Path().apply {
            moveTo(railRight, sy)
            cubicTo(apexX, sy, apexX, ey, railRight, ey)
          }
        drawPath(path, color, style = Stroke(width = strokePx, pathEffect = dash))
        drawWebArrowHead(tip = Offset(railRight, ey), from = Offset(apexX, ey), color = color)
      }
    }
  }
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
 * Hover-revealed `+` insertion buttons overlaid at the top and between stacked wireframe cards in
 * [WebLayoutCanvasPanel] without altering vertical layout metrics when idle.
 */
@Composable
private fun WebStepInsertOverlay(
  form: EditorForm,
  isReadOnly: Boolean,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  sectionActions: SectionActions,
) {
  if (isReadOnly) return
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
        if (insertIndex == 0) {
          7.dp
        } else {
          14.dp + cardStep * insertIndex - WebWireframeCardGap / 2
        }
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
      LocalInteractivePointerIcon provides
        if (visible) LocalInteractivePointerIcon.current else PointerIcon.Default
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
