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
package org.openforis.collectone.v2.core.forms.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.model.FinalizationResult
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.resources.Res
import org.openforis.collectone.v2.core.forms.ui.resources.forms_cancel
import org.openforis.collectone.v2.core.forms.ui.resources.forms_collapse_all
import org.openforis.collectone.v2.core.forms.ui.resources.forms_expand_all
import org.openforis.collectone.v2.core.forms.ui.resources.forms_progress_answered_count
import org.openforis.collectone.v2.core.forms.ui.resources.forms_progress_answered_of_total
import org.openforis.collectone.v2.core.forms.ui.resources.forms_progress_pending_count
import org.openforis.collectone.v2.core.forms.ui.resources.forms_progress_skipped_count
import org.openforis.collectone.v2.core.forms.ui.resources.forms_questions_need_attention
import org.openforis.collectone.v2.core.forms.ui.resources.forms_review_and_submit
import org.openforis.collectone.v2.core.forms.ui.resources.forms_submit
import org.openforis.collectone.v2.core.forms.ui.resources.forms_untitled_form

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
 *   the collector finishes drawing.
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
  val items =
    buildCompactFormItems(uiState.steps).filter {
      it !is CompactFormItem.Question || questionFilter(it.step)
    }
  val blocks = buildCompactFormBlocks(items)
  val questionNumbers = compactQuestionNumbers(blocks)
  val questionPaths = items.filterIsInstance<CompactFormItem.Question>().map { it.step.stepKey }
  val progress = compactFormProgress(items, layoutState::isSkipped, variant)
  var submitAttempted by remember(controller) { mutableStateOf(false) }
  val submissionResult = uiState.submissionResult
  val formTitle = formDisplayTitle(state.formDef, untitled = Res.string.forms_untitled_form)

  // Both the live web form and the designer's read-only preview render at compact density (no
  // numeric steppers, slightly shorter text fields), so the preview matches what collectors get.
  CompositionLocalProvider(
    LocalFormDensity provides FormDensity.COMPACT,
    LocalFormVariant provides variant,
  ) {
    Column(
      modifier = modifier.padding(contentPadding),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (showHeader) {
        CompactFormHeader(
          title = formTitle,
          progress = progress,
          languages = state.availableLanguages,
          activeLanguage = state.activeLanguage,
          onLanguage = if (readOnly) null else controller::setLanguage,
          onExpandAll = { layoutState.expandAll(questionPaths) },
          onCollapseAll = { layoutState.collapseAll(questionPaths) },
        )
      }

      // Each item renders the same wherever it sits; repeat entries only add a frame around theirs.
      val renderItem: @Composable (CompactFormItem) -> Unit = { item ->
        when (item) {
          is CompactFormItem.GroupHeading ->
            CompactSectionHeading(
              text = item.step.title.resolve(),
              breadcrumbs = breadcrumbsWithinEntry(item.step.breadcrumbs, item.step.repeatContext),
            )
          // Hubs are folded into their CompactFormBlock.RepeatSection.
          is CompactFormItem.RepeatHub -> Unit
          is CompactFormItem.Question -> {
            val path = item.step.stepKey
            val control = item.step.control
            val status = compactQuestionStatus(control, layoutState.isSkipped(path), variant)
            val isIncompatible = incompatibleQuestionTypeForVariant(control, variant) != null
            key(path) {
              // Whether an input inside the card has keyboard focus. Status changes are reported
              // to the layout state only while the card is not being edited, so a text answer
              // auto-collapses once the collector moves on rather than at the first keystroke. A
              // geometry being drawn on the host's map counts as being edited too.
              var hasFocus by remember { mutableStateOf(false) }
              var hasBlurred by remember { mutableStateOf(false) }
              val isDrawing = drawingHost?.activeDrawingPath == path
              LaunchedEffect(status, hasFocus, isDrawing) {
                if (!hasFocus && !isDrawing) layoutState.onStatusChanged(path, status)
              }
              // A host focus request for this card: expand, scroll into view, flash the border.
              val bringIntoView = remember { BringIntoViewRequester() }
              var flashToken by remember { mutableStateOf<Long?>(null) }
              LaunchedEffect(focusRequest) {
                val request = focusRequest?.takeIf { it.targets(path) } ?: return@LaunchedEffect
                layoutState.setExpanded(path, true)
                flashToken = request.token
                // Let the expanded card lay out before measuring where to scroll to.
                withFrameNanos {}
                withFrameNanos {}
                bringIntoView.bringIntoView()
                delay(FOCUS_FLASH_MILLIS)
                if (flashToken == request.token) flashToken = null
              }
              CompactQuestionCard(
                step = item.step,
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
                questionNumber = questionNumbers[path],
                // With a selection host, a header click selects the question instead of
                // collapsing it.
                onHeaderClick = {
                  if (onSelectQuestion != null) onSelectQuestion(path) else layoutState.toggle(path)
                },
                onSkip =
                  if (
                    !readOnly &&
                      !isIncompatible &&
                      isStepOptional(item.step) &&
                      control.fieldState.isEmpty
                  ) {
                    { layoutState.skip(path) }
                  } else {
                    null
                  },
                readOnly = readOnly,
                isSelected = selectedPath == path || flashToken != null,
                showValidationErrors =
                  submitAttempted || (hasBlurred && !hasFocus && !control.fieldState.isEmpty),
                geometryInput = geometryInput,
                variant = variant,
              )
            }
          }
        }
      }

      CompactBlocks(
        blocks = blocks,
        controller = controller,
        layoutState = layoutState,
        readOnly = readOnly,
        renderItem = renderItem,
      )

      if (showFooter) {
        CompactFormFooter(
          progress = progress,
          isValid = state.isValid,
          submissionResult = submissionResult,
          onCancel = onCancel,
          onSubmit = {
            submitAttempted = true
            val result = controller.finalizeForm()
            if (result is FinalizationResult.Success) {
              onSubmitted?.invoke(result)
            } else if (result is FinalizationResult.ValidationFailure) {
              // Open the offending cards so the errors are visible.
              result.errors.forEach { layoutState.setExpanded(it.fieldPath, true) }
            }
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactFormHeader(
  title: String,
  progress: CompactFormProgress,
  languages: List<String>,
  activeLanguage: String,
  onLanguage: ((String) -> Unit)?,
  onExpandAll: () -> Unit,
  onCollapseAll: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FormHeaderTitle(
        title = title,
        subtitle =
          stringResource(
            Res.string.forms_progress_answered_of_total,
            progress.settled,
            progress.total,
          ),
        titleColor = colors.onSurface,
        subtitleColor = colors.onSurfaceVariant,
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = onExpandAll, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(
          stringResource(Res.string.forms_expand_all),
          style = MaterialTheme.typography.labelSmall,
          softWrap = false,
        )
      }
      TextButton(onClick = onCollapseAll, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(
          stringResource(Res.string.forms_collapse_all),
          style = MaterialTheme.typography.labelSmall,
          softWrap = false,
        )
      }
    }
    LinearProgressIndicator(
      progress = { progress.fraction.coerceIn(0f, 1f) },
      modifier = Modifier.fillMaxWidth().height(4.dp),
      color = colors.primary,
      trackColor = colors.surfaceContainerHighest,
    )
    if (languages.size > 1 && onLanguage != null) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        languages.forEach { lang ->
          val active = lang == activeLanguage
          Surface(
            onClick = { onLanguage(lang) },
            shape = CircleShape,
            color = if (active) colors.primary else colors.surfaceContainerHigh,
            contentColor = if (active) colors.onPrimary else colors.onSurfaceVariant,
          ) {
            Text(
              text = lang,
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
      }
    }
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
  Column(
    modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false }.padding(top = 6.dp)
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
    HorizontalDivider(color = colors.outlineVariant, modifier = Modifier.padding(top = 4.dp))
  }
}

@Composable
private fun CompactFormFooter(
  progress: CompactFormProgress,
  isValid: Boolean,
  submissionResult: FinalizationResult?,
  onCancel: (() -> Unit)?,
  onSubmit: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    HorizontalDivider(color = colors.outlineVariant)
    if (submissionResult is FinalizationResult.ValidationFailure) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
      ) {
        Text(
          text =
            pluralStringResource(
              Res.plurals.forms_questions_need_attention,
              submissionResult.errors.size,
              submissionResult.errors.size,
            ),
          style = MaterialTheme.typography.labelMedium,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text =
          buildList {
              add(stringResource(Res.string.forms_progress_answered_count, progress.answered))
              if (progress.skipped > 0) {
                add(stringResource(Res.string.forms_progress_skipped_count, progress.skipped))
              }
              if (progress.pending > 0) {
                add(stringResource(Res.string.forms_progress_pending_count, progress.pending))
              }
            }
            .joinToString(" • "),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
        modifier = Modifier.weight(1f),
        maxLines = 2,
      )
      if (onCancel != null) {
        OutlinedButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 14.dp)) {
          Text(stringResource(Res.string.forms_cancel), softWrap = false)
        }
      }
      Button(onClick = onSubmit, contentPadding = PaddingValues(horizontal = 18.dp)) {
        Text(
          stringResource(
            if (isValid) Res.string.forms_submit else Res.string.forms_review_and_submit
          ),
          softWrap = false,
        )
      }
    }
  }
}
