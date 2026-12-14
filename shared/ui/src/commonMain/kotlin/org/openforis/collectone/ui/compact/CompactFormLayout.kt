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
package org.openforis.collectone.ui.compact

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import org.openforis.collectone.core.forms.model.ControlState
import org.openforis.collectone.core.forms.model.ValidationStatus
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.FormVariant
import org.openforis.collectone.ui.FormWizardStep
import org.openforis.collectone.ui.incompatibleQuestionTypeForVariant

/**
 * A host's request that [CompactFormRunner] bring the question at [path] into view (see its
 * `focusRequest` parameter). [token] must change between requests, so asking for the same question
 * twice in a row works; hosts typically count up.
 */
data class CompactFocusRequest(val path: String, val token: Long) {
  /** True when this request is for the card at [cardPath]. */
  fun targets(cardPath: String): Boolean = path == cardPath
}

/**
 * Completion state of one question in the compact (web) form layout, shown as the icon at the left
 * of its collapsible card.
 */
enum class CompactQuestionStatus {
  /** The question has a value (or is calculated / read-only and so needs no input). */
  ANSWERED,

  /** The collector explicitly skipped this optional question without answering it. */
  SKIPPED,

  /** The question has no value yet. */
  PENDING,

  /** The question has a value that fails validation, or is required and was left empty. */
  INVALID,
}

/**
 * Layout state of a [CompactFormRunner]: which question cards are expanded and which optional
 * questions were explicitly skipped. Neither is part of the form data, so it lives beside the
 * [FormRunnerViewModel] rather than in it. Create one per form session with
 * [rememberCompactFormLayoutState].
 *
 * Every card starts expanded (see [expandAllByDefault]). With [autoCollapseOnAnswer], the runner
 * reports each card's [CompactQuestionStatus] through [onStatusChanged] and a card collapses by
 * itself the moment it goes from not answered to [CompactQuestionStatus.ANSWERED]; that happens
 * once per such transition, so a collector who re-opens the card afterwards keeps it open.
 */
class CompactFormLayoutState(
  initiallyExpandAll: Boolean = true,
  /** Whether a card collapses on its own once its question becomes answered. */
  val autoCollapseOnAnswer: Boolean = false,
) {
  private val expanded = mutableStateMapOf<String, Boolean>()
  private val skipped = mutableStateMapOf<String, Boolean>()

  /** Last status reported for each card via [onStatusChanged]; not observed by the UI. */
  private val lastStatus = mutableMapOf<String, CompactQuestionStatus>()

  /**
   * Whether cards that haven't been toggled yet (by the collector, a skip, or an auto-collapse) are
   * expanded. True for both the read-only designer preview and interactive sessions, which then
   * rely on [autoCollapseOnAnswer] to tidy answered cards away.
   */
  private val expandAllByDefault: Boolean = initiallyExpandAll

  fun isExpanded(path: String): Boolean = expanded[path] ?: expandAllByDefault

  fun setExpanded(path: String, value: Boolean) {
    expanded[path] = value
  }

  fun toggle(path: String) = setExpanded(path, !isExpanded(path))

  /**
   * Records the latest [status] of the card at [path]. Returns true when this call auto-collapsed
   * the card, i.e. [autoCollapseOnAnswer] is on and the status just changed from a previously seen
   * non-answered status to [CompactQuestionStatus.ANSWERED]. The first status seen for a path never
   * collapses it, so questions that are already answered when the form opens (defaults, calculated
   * values) stay expanded like the rest; nor does a status that stays answered, so manual expands
   * after the collapse are respected. Conversely, when an answered card's value is cleared or
   * invalidated (for example, when changing a cascading-select parent prunes a child's stale
   * selection), the card re-expands so the collector sees the updated options right away.
   */
  fun onStatusChanged(path: String, status: CompactQuestionStatus): Boolean {
    val previous = lastStatus.put(path, status)
    val shouldCollapse =
      autoCollapseOnAnswer &&
        previous != null &&
        previous != CompactQuestionStatus.ANSWERED &&
        status == CompactQuestionStatus.ANSWERED
    if (shouldCollapse) {
      expanded[path] = false
    } else if (shouldAutoReexpand(previous, status)) {
      expanded[path] = true
    }
    return shouldCollapse
  }

  private fun shouldAutoReexpand(
    previous: CompactQuestionStatus?,
    status: CompactQuestionStatus,
  ): Boolean {
    if (!autoCollapseOnAnswer || previous != CompactQuestionStatus.ANSWERED) return false
    return status == CompactQuestionStatus.PENDING || status == CompactQuestionStatus.INVALID
  }

  fun isSkipped(path: String): Boolean = skipped[path] == true

  /** Marks [path] as skipped and collapses its card. */
  fun skip(path: String) {
    skipped[path] = true
    expanded[path] = false
  }

  fun expandAll(paths: List<String>) = paths.forEach { expanded[it] = true }

  fun collapseAll(paths: List<String>) = paths.forEach { expanded[it] = false }
}

/** Remembers a [CompactFormLayoutState] for the lifetime of [controller]. */
@Composable
fun rememberCompactFormLayoutState(
  controller: FormRunnerViewModel,
  initiallyExpandAll: Boolean = true,
  autoCollapseOnAnswer: Boolean = false,
): CompactFormLayoutState =
  remember(controller) {
    CompactFormLayoutState(
      initiallyExpandAll = initiallyExpandAll,
      autoCollapseOnAnswer = autoCollapseOnAnswer,
    )
  }

/**
 * Resolves the [CompactQuestionStatus] of [control]. A value always wins over a stale skip mark;
 * read-only and calculated questions count as answered since the collector can't act on them.
 */
fun compactQuestionStatus(
  control: ControlState,
  isSkipped: Boolean,
  variant: FormVariant = FormVariant.WEB,
): CompactQuestionStatus {
  if (incompatibleQuestionTypeForVariant(control, variant) != null) {
    return CompactQuestionStatus.SKIPPED
  }
  val fs = control.fieldState
  return when {
    fs.validationStatus is ValidationStatus.Invalid && !fs.isEmpty -> CompactQuestionStatus.INVALID
    !fs.isEmpty -> CompactQuestionStatus.ANSWERED
    fs.isReadOnly || fs.isCalculated -> CompactQuestionStatus.ANSWERED
    isSkipped && !fs.isRequired -> CompactQuestionStatus.SKIPPED
    else -> CompactQuestionStatus.PENDING
  }
}

/**
 * The compact layout's vertical stack for [steps]: one card per relevant question. The wizard's
 * final "Review & Submit" step ([FormWizardStep.SummaryStep]) is never a card: the compact runner's
 * footer owns submission and validation feedback, so the step is left to the controller only.
 * Progress tallies ([compactFormProgress]) therefore exclude it too.
 */
fun compactFormQuestions(steps: List<FormWizardStep>): List<FormWizardStep.QuestionStep> =
  steps.filterIsInstance<FormWizardStep.QuestionStep>()

/**
 * Assigns 1-based display numbers to each rendered question card in [questions], matching the
 * top-to-bottom order shown by [CompactFormRunner]. Every visible question receives a stable index
 * regardless of its [CompactQuestionStatus], so answering an earlier question does not renumber
 * later ones.
 */
fun compactQuestionNumbers(questions: List<FormWizardStep.QuestionStep>): Map<String, Int> =
  questions.withIndex().associate { (index, step) -> step.stepKey to index + 1 }

/** Progress of a compact form: how many question cards are settled (answered or skipped). */
data class CompactFormProgress(
  val answered: Int,
  val skipped: Int,
  val pending: Int,
  val invalid: Int,
) {
  val total: Int
    get() = answered + skipped + pending + invalid

  val settled: Int
    get() = answered + skipped

  val fraction: Float
    get() = if (total == 0) 0f else settled.toFloat() / total.toFloat()
}

/** Tallies the statuses of every question card in [questions]. */
fun compactFormProgress(
  questions: List<FormWizardStep.QuestionStep>,
  isSkipped: (String) -> Boolean,
  variant: FormVariant = FormVariant.WEB,
): CompactFormProgress {
  var answered = 0
  var skipped = 0
  var pending = 0
  var invalid = 0
  questions.forEach { step ->
    val control = step.control
    when (compactQuestionStatus(control, isSkipped(control.canonicalPath), variant)) {
      CompactQuestionStatus.ANSWERED -> answered++
      CompactQuestionStatus.SKIPPED -> skipped++
      CompactQuestionStatus.PENDING -> pending++
      CompactQuestionStatus.INVALID -> invalid++
    }
  }
  return CompactFormProgress(answered, skipped, pending, invalid)
}
