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
package org.openforis.collectone.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.ui.compact.CompactFocusRequest
import org.openforis.collectone.ui.compact.CompactFormBlock
import org.openforis.collectone.ui.compact.CompactFormFooter
import org.openforis.collectone.ui.compact.CompactFormHeader
import org.openforis.collectone.ui.compact.CompactFormItem
import org.openforis.collectone.ui.compact.CompactFormLayoutState
import org.openforis.collectone.ui.compact.CompactQuestionCard
import org.openforis.collectone.ui.compact.CompactRepeatSection
import org.openforis.collectone.ui.compact.buildCompactFormBlocks
import org.openforis.collectone.ui.compact.buildCompactFormItems
import org.openforis.collectone.ui.compact.compactFormProgress
import org.openforis.collectone.ui.compact.compactQuestionNumbers
import org.openforis.collectone.ui.compact.compactQuestionStatus
import org.openforis.collectone.ui.compact.rememberCompactFormLayoutState
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_untitled_form

/** How long a card stays highlighted after a [CompactFocusRequest] brought it into view. */
internal const val FOCUS_FLASH_MILLIS = 1500L

/**
 * Compact form runner for web: every relevant question of [controller]'s form, vertically stacked
 * as collapsible cards ([CompactQuestionCard]) so a whole form fits a side panel, with a progress
 * footer and a Submit button. Questions use the same widgets as the mobile one-question-per-screen
 * runner ([ControlWidget]); only the chrome differs. The widgets render at [FormDensity.COMPACT]
 * (provided through [LocalFormDensity] around the whole stack, in both interactive and [readOnly]
 * mode), which hides the numeric stepper buttons and makes free-text fields slightly shorter; the
 * mobile runner keeps the default [FormDensity.COMFORTABLE].
 *
 * - Each card shows its [CompactQuestionStatus] icon at the left and expands or collapses on click.
 * - Every card starts expanded. In interactive mode a card collapses on its own once its question
 *   becomes answered (see [CompactFormLayoutState.onStatusChanged]); while the collector is still
 *   typing in it, the collapse waits until focus leaves the card. Manual toggles, **Expand all**
 *   and **Collapse all** always win afterwards.
 * - Optional questions have a **Skip** action that marks them [CompactQuestionStatus.SKIPPED] and
 *   collapses the card.
 * - The wizard's final "Review & Submit" step is not rendered as a card; the footer's Submit button
 *   and validation banner cover it, and the header's `n of m answered` counts questions only.
 * - With [readOnly] (used by the Form designer's web preview), inputs are shown but don't react,
 *   all cards stay expanded (no auto-collapse), and the footer is hidden.
 * - [onSelectQuestion] is called with the question's canonical path when a card header is clicked,
 *   so hosts can sync a selection (e.g. the Form designer's properties panel); [selectedPath]
 *   highlights that card.
 * - [questionFilter] drops questions the host answers elsewhere (e.g. the web dashboard fills the
 *   target map feature from a map click rather than a card).
 * - [geometryInput] chooses how `geopoint` / `geotrace` / `geoshape` questions are answered: the
 *   device GPS widgets, or a request to draw on the host's map ([CompactGeometryInput.MapDrawing],
 *   what the web dashboard uses). A card whose geometry is being drawn doesn't auto-collapse until
 *   the collector finishes drawing. With a host that asks for it
 *   ([CompactMapDrawingHost.blocksSubmitWhileUnfinished]), **Submit** is held back while a drawing
 *   is unfinished ([unfinishedMapDrawing]): nothing is finalized, the drawing goes on, and its card
 *   comes into view with an error asking to finish or cancel it.
 * - [focusRequest] brings a question into view on the host's behalf (e.g. after its geometry was
 *   clicked on the web dashboard's map): the card expands, scrolls into view through the enclosing
 *   scroll container, and is highlighted for a moment. A new [CompactFocusRequest.token] re-fires
 *   the same path.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactFormRunner(
  controller: FormRunnerViewModel,
  modifier: Modifier = Modifier,
  readOnly: Boolean = false,
  layoutState: CompactFormLayoutState =
    rememberCompactFormLayoutState(controller, autoCollapseOnAnswer = !readOnly),
  showHeader: Boolean = true,
  showFooter: Boolean = !readOnly,
  selectedPath: String? = null,
  onSelectQuestion: ((String) -> Unit)? = null,
  onCancel: (() -> Unit)? = null,
  onSubmitted: ((FinalizationResult.Success) -> Unit)? = null,
  contentPadding: PaddingValues = PaddingValues(0.dp),
  questionFilter: (FormWizardStep.QuestionStep) -> Boolean = { true },
  geometryInput: CompactGeometryInput = CompactGeometryInput.Device,
  focusRequest: CompactFocusRequest? = null,
  variant: FormVariant = FormVariant.WEB,
) {
  remember(controller, variant) {
    controller.updateVariant(variant)
    variant
  }
  val uiState by controller.uiState.collectAsState()
  val state = uiState.formState
  val drawingHost = (geometryInput as? CompactGeometryInput.MapDrawing)?.host
  val derived = rememberCompactFormData(uiState.steps, questionFilter, layoutState, variant)
  val submitState = remember(controller) { CompactFormSubmitState() }
  val cardGeometryInput =
    rememberCardGeometryInput(geometryInput, drawingHost, state.fieldStates, submitState)
  val formDensity =
    if (variant == FormVariant.GOOGLE_EARTH) FormDensity.DENSE else FormDensity.COMPACT
  val itemSpacing = if (formDensity == FormDensity.DENSE) 10.dp else 8.dp

  CompositionLocalProvider(
    LocalFormDensity provides formDensity,
    LocalFormVariant provides variant,
  ) {
    Column(
      modifier = modifier.padding(contentPadding),
      verticalArrangement = Arrangement.spacedBy(itemSpacing),
    ) {
      if (showHeader) {
        CompactFormHeaderSection(state, derived, readOnly, controller, layoutState)
      }
      val itemPresentation =
        CompactItemPresentation(
          selectedPath = selectedPath,
          onSelectQuestion = onSelectQuestion,
          readOnly = readOnly,
          submitAttempted = submitState.submitAttempted,
          cardGeometryInput = cardGeometryInput,
          focusRequest = focusRequest,
          heldBackByDrawing = submitState.heldBackByDrawing,
          variant = variant,
        )
      CompactFormBody(derived, controller, layoutState, drawingHost, itemPresentation)
      if (showFooter) {
        CompactFormFooter(
          progress = derived.progress,
          isValid = state.isValid,
          submissionResult = uiState.submissionResult,
          onCancel = onCancel,
          onSubmit = {
            handleCompactFormSubmit(controller, layoutState, drawingHost, submitState, onSubmitted)
          },
        )
      }
    }
  }
}

private class CompactFormSubmitState {
  var submitAttempted by mutableStateOf(false)
  var heldBackByDrawing by mutableStateOf<CompactFocusRequest?>(null)
}

@Composable
private fun CompactFormHeaderSection(
  state: FormState,
  derived: CompactFormDerivedData,
  readOnly: Boolean,
  controller: FormRunnerViewModel,
  layoutState: CompactFormLayoutState,
) {
  CompactFormHeader(
    title = formDisplayTitle(state.formDef, untitled = Res.string.forms_untitled_form),
    progress = derived.progress,
    languages = state.availableLanguages,
    activeLanguage = state.activeLanguage,
    onLanguage = if (readOnly) null else controller::setLanguage,
    onExpandAll = { layoutState.expandAll(derived.questionPaths) },
    onCollapseAll = { layoutState.collapseAll(derived.questionPaths) },
  )
}

@Composable
private fun CompactFormBody(
  derived: CompactFormDerivedData,
  controller: FormRunnerViewModel,
  layoutState: CompactFormLayoutState,
  drawingHost: CompactMapDrawingHost?,
  presentation: CompactItemPresentation,
) {
  CompactBlocks(
    blocks = derived.blocks,
    controller = controller,
    layoutState = layoutState,
    readOnly = presentation.readOnly,
    renderItem = { item ->
      CompactFormItemRenderer(
        item = item,
        controller = controller,
        layoutState = layoutState,
        drawingHost = drawingHost,
        questionNumbers = derived.questionNumbers,
        presentation = presentation,
      )
    },
  )
}

@Composable
private fun rememberCardGeometryInput(
  geometryInput: CompactGeometryInput,
  drawingHost: CompactMapDrawingHost?,
  fieldStates: Map<String, org.openforis.collectone.core.forms.model.FieldState>,
  submitState: CompactFormSubmitState,
): CompactGeometryInput {
  val unfinishedDrawing = unfinishedMapDrawing(drawingHost, fieldStates)
  LaunchedEffect(unfinishedDrawing) {
    if (unfinishedDrawing?.path != submitState.heldBackByDrawing?.path) {
      submitState.heldBackByDrawing = null
    }
  }
  return (geometryInput as? CompactGeometryInput.MapDrawing)?.copy(
    submitHeldBackPath =
      submitState.heldBackByDrawing?.path?.takeIf { it == unfinishedDrawing?.path }
  ) ?: geometryInput
}

private data class CompactFormDerivedData(
  val blocks: List<CompactFormBlock>,
  val questionNumbers: Map<String, Int>,
  val questionPaths: List<String>,
  val progress: org.openforis.collectone.ui.compact.CompactFormProgress,
)

private fun rememberCompactFormData(
  steps: List<FormWizardStep>,
  questionFilter: (FormWizardStep.QuestionStep) -> Boolean,
  layoutState: CompactFormLayoutState,
  variant: FormVariant,
): CompactFormDerivedData {
  val items =
    buildCompactFormItems(steps).filter {
      it !is CompactFormItem.Question || questionFilter(it.step)
    }
  val blocks = buildCompactFormBlocks(items)
  return CompactFormDerivedData(
    blocks = blocks,
    questionNumbers = compactQuestionNumbers(blocks),
    questionPaths = items.filterIsInstance<CompactFormItem.Question>().map { it.step.stepKey },
    progress = compactFormProgress(items, layoutState::isSkipped, variant),
  )
}

private data class CompactItemPresentation(
  val selectedPath: String?,
  val onSelectQuestion: ((String) -> Unit)?,
  val readOnly: Boolean,
  val submitAttempted: Boolean,
  val cardGeometryInput: CompactGeometryInput,
  val focusRequest: CompactFocusRequest?,
  val heldBackByDrawing: CompactFocusRequest?,
  val variant: FormVariant,
)

@Composable
private fun CompactFormItemRenderer(
  item: CompactFormItem,
  controller: FormRunnerViewModel,
  layoutState: CompactFormLayoutState,
  drawingHost: CompactMapDrawingHost?,
  questionNumbers: Map<String, Int>,
  presentation: CompactItemPresentation,
) {
  when (item) {
    is CompactFormItem.GroupHeading ->
      CompactSectionHeading(
        text = item.step.title.resolve(),
        breadcrumbs = breadcrumbsWithinEntry(item.step.breadcrumbs, item.step.repeatContext),
      )
    // Hubs are folded into their CompactFormBlock.RepeatSection.
    is CompactFormItem.RepeatHub -> Unit
    is CompactFormItem.Question ->
      CompactQuestionItem(
        step = item.step,
        controller = controller,
        layoutState = layoutState,
        drawingHost = drawingHost,
        questionNumber = questionNumbers[item.step.stepKey],
        presentation = presentation,
      )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactQuestionItem(
  step: FormWizardStep.QuestionStep,
  controller: FormRunnerViewModel,
  layoutState: CompactFormLayoutState,
  drawingHost: CompactMapDrawingHost?,
  questionNumber: Int?,
  presentation: CompactItemPresentation,
) {
  val path = step.stepKey
  val control = step.control
  val status = compactQuestionStatus(control, layoutState.isSkipped(path), presentation.variant)
  val isIncompatible = incompatibleQuestionTypeForVariant(control, presentation.variant) != null
  key(path) {
    var hasFocus by remember { mutableStateOf(false) }
    var hasBlurred by remember { mutableStateOf(false) }
    val isDrawing = drawingHost?.activeDrawingPath == path
    LaunchedEffect(status, hasFocus, isDrawing) {
      if (!hasFocus && !isDrawing) layoutState.onStatusChanged(path, status)
    }
    val bringIntoView = remember { BringIntoViewRequester() }
    val isFlashing =
      rememberQuestionRevealFlash(
        path = path,
        layoutState = layoutState,
        bringIntoView = bringIntoView,
        focusRequest = presentation.focusRequest,
        heldBackByDrawing = presentation.heldBackByDrawing,
      )
    val canSkip = !presentation.readOnly && !isIncompatible && isStepOptional(step)
    val onSkip: (() -> Unit)? =
      if (canSkip && control.fieldState.isEmpty) {
        { layoutState.skip(path) }
      } else {
        null
      }
    CompactQuestionCard(
      step = step,
      controller = controller,
      status = status,
      expanded = layoutState.isExpanded(path),
      onToggle = { layoutState.toggle(path) },
      modifier =
        Modifier.bringIntoViewRequester(bringIntoView)
          .onFocusChanged {
            if (hasFocus && !it.hasFocus) hasBlurred = true
            hasFocus = it.hasFocus
          }
          .focusGroup(),
      questionNumber = questionNumber,
      onHeaderClick = {
        val select = presentation.onSelectQuestion
        if (select != null) select(path) else layoutState.toggle(path)
      },
      onSkip = onSkip,
      readOnly = presentation.readOnly,
      isSelected = presentation.selectedPath == path || isFlashing,
      showValidationErrors =
        presentation.submitAttempted || (hasBlurred && !hasFocus && !control.fieldState.isEmpty),
      geometryInput = presentation.cardGeometryInput,
      variant = presentation.variant,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rememberQuestionRevealFlash(
  path: String,
  layoutState: CompactFormLayoutState,
  bringIntoView: BringIntoViewRequester,
  focusRequest: CompactFocusRequest?,
  heldBackByDrawing: CompactFocusRequest?,
): Boolean {
  var flashToken by remember { mutableStateOf<Long?>(null) }
  val reveal: suspend (CompactFocusRequest?) -> Unit = { candidate ->
    val request = candidate?.takeIf { it.targets(path) }
    if (request != null) {
      layoutState.setExpanded(path, true)
      flashToken = request.token
      // Let the expanded card lay out before measuring where to scroll to.
      withFrameNanos {}
      withFrameNanos {}
      bringIntoView.bringIntoView()
      delay(FOCUS_FLASH_MILLIS)
      if (flashToken == request.token) flashToken = null
    }
  }
  LaunchedEffect(focusRequest) { reveal(focusRequest) }
  LaunchedEffect(heldBackByDrawing) { reveal(heldBackByDrawing) }
  return flashToken != null
}

private fun handleCompactFormSubmit(
  controller: FormRunnerViewModel,
  layoutState: CompactFormLayoutState,
  drawingHost: CompactMapDrawingHost?,
  submitState: CompactFormSubmitState,
  onSubmitted: ((FinalizationResult.Success) -> Unit)?,
) {
  val unfinished = unfinishedMapDrawing(drawingHost, controller.formState.fieldStates)
  if (unfinished != null) {
    // A shape still being drawn would be lost by submitting now. Keep drawing it and point the
    // collector at its question, which asks to finish or cancel the drawing.
    submitState.heldBackByDrawing =
      CompactFocusRequest(unfinished.path, (submitState.heldBackByDrawing?.token ?: 0L) - 1)
    return
  }
  submitState.submitAttempted = true
  // Submitting ends a finished drawing the collector hasn't clicked Done on, keeping it (and, for
  // hosts that don't hold back submitting, ends an unfinished one too).
  drawingHost?.takeIf { it.activeDrawingPath != null }?.stopDrawing()
  val result = controller.finalizeForm()
  if (result is FinalizationResult.Success) {
    onSubmitted?.invoke(result)
  } else if (result is FinalizationResult.ValidationFailure) {
    // Open the offending cards so the errors are visible.
    result.errors.forEach { layoutState.setExpanded(it.fieldPath, true) }
  }
}

/**
 * Renders [blocks] in order: lone items through [renderItem], repeat groups as a
 * [CompactRepeatSection] whose entries recurse into their own blocks (nested repeats included).
 * Deleting an entry also forgets the expand / collapse state of its cards, since later entries
 * shift into its paths.
 */
@Composable
private fun CompactBlocks(
  blocks: List<CompactFormBlock>,
  controller: FormRunnerViewModel,
  layoutState: CompactFormLayoutState,
  readOnly: Boolean,
  renderItem: @Composable (CompactFormItem) -> Unit,
) {
  blocks.forEach { block ->
    when (block) {
      is CompactFormBlock.Single -> renderItem(block.item)
      is CompactFormBlock.RepeatSection ->
        key(block.repeatPath) {
          CompactRepeatSection(
            section = block,
            onAddEntry = { controller.addRepeatInstanceAndOpen(block.repeatPath) },
            onRemoveEntry = { index ->
              controller.removeRepeatInstance(block.repeatPath, index)
              layoutState.forgetRepeatEntries(block.repeatPath)
            },
            readOnly = readOnly,
          ) { entry ->
            val entrySpacing = if (isDenseDensity()) 6.dp else 8.dp
            Column(verticalArrangement = Arrangement.spacedBy(entrySpacing)) {
              CompactBlocks(entry.blocks, controller, layoutState, readOnly, renderItem)
            }
          }
        }
    }
  }
}

/**
 * [breadcrumbs] below the repeat entry [repeatContext] points at: the entry's frame already shows
 * its title (and everything above it), so cards inside only need the groups within the entry.
 */
internal fun breadcrumbsWithinEntry(
  breadcrumbs: List<String>,
  repeatContext: RepeatStepContext?,
): List<String> {
  if (repeatContext == null) return breadcrumbs
  val entryCrumb = breadcrumbs.lastIndexOf(repeatContext.instanceLabel)
  return if (entryCrumb >= 0) breadcrumbs.drop(entryCrumb + 1) else breadcrumbs
}

@Composable
private fun CompactSectionHeading(text: String, breadcrumbs: List<String>) {
  val colors = MaterialTheme.colorScheme
  val dense = isDenseDensity()
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .focusProperties { canFocus = false }
        .padding(top = if (dense) 2.dp else 6.dp)
  ) {
    if (breadcrumbs.isNotEmpty()) {
      Text(
        text = breadcrumbs.joinToString(" › "),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
      )
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      color = colors.primary,
      modifier = Modifier.semantics { heading() },
    )
    HorizontalDivider(
      color = colors.outlineVariant,
      modifier = Modifier.padding(top = if (dense) 2.dp else 4.dp),
    )
  }
}
