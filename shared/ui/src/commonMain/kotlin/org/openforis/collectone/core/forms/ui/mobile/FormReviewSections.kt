/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.ui.mobile

import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.ui.FormUiText
import org.openforis.collectone.core.forms.ui.FormWizardStep
import org.openforis.collectone.core.forms.ui.breadcrumbsWithinEntry
import org.openforis.collectone.core.forms.ui.questionLabel

/**
 * One question on the review screen: its [control], its [label], and the groups ([context]) between
 * it and the card it is listed in.
 */
internal data class ReviewQuestion(
  val control: ComponentState.ControlState,
  val label: String,
  val context: List<String>,
)

/**
 * One card on the review screen.
 *
 * A question outside any repeat or page group is a card of its own, without a [title]. Each entry
 * of a repeat is one card titled with the entry and holding all the entry's questions, and so is
 * each page group (a `field-list` group, whose questions share a screen) outside a repeat.
 * [context] names the groups (and, for a nested repeat, the entries) the card sits in.
 */
internal data class ReviewSection(
  val key: String,
  val title: FormUiText?,
  val context: List<String>,
  val questions: List<ReviewQuestion>,
)

/**
 * The review screen's cards for [steps], in form order. A repeat entry's questions stay in the
 * entry's one card even when the screens of a nested repeat come between them; the nested repeat's
 * entries get their own cards, with the outer entry in their [ReviewSection.context].
 */
internal fun buildReviewSections(steps: List<FormWizardStep>): List<ReviewSection> {
  val sections = LinkedHashMap<String, ReviewSection>()

  fun add(key: String, title: FormUiText?, context: List<String>, questions: List<ReviewQuestion>) {
    val existing = sections[key]
    sections[key] =
      existing?.copy(questions = existing.questions + questions)
        ?: ReviewSection(key = key, title = title, context = context, questions = questions)
  }

  for (step in steps) {
    val controlsWithContext: List<Pair<ComponentState.ControlState, List<String>>> =
      when (step) {
        is FormWizardStep.QuestionStep -> listOf(step.control to step.breadcrumbs)
        is FormWizardStep.FieldListGroupStep ->
          step.controls.map { it to step.breadcrumbs + listOfNotNull(step.groupLabel) }
        is FormWizardStep.RepeatHubStep,
        is FormWizardStep.SummaryStep -> emptyList()
      }
    if (controlsWithContext.isEmpty()) continue

    val repeatContext = step.repeatContext
    when {
      repeatContext != null -> {
        val entryCrumb = step.breadcrumbs.lastIndexOf(repeatContext.instanceLabel)
        add(
          key = "entry:${repeatContext.instancePath}",
          title = FormUiText.Verbatim(repeatContext.instanceLabel),
          context = if (entryCrumb >= 0) step.breadcrumbs.take(entryCrumb) else emptyList(),
          questions =
            controlsWithContext.map { (control, breadcrumbs) ->
              ReviewQuestion(
                control = control,
                label = control.questionLabel(),
                context = breadcrumbsWithinEntry(breadcrumbs, repeatContext),
              )
            },
        )
      }
      step is FormWizardStep.FieldListGroupStep ->
        add(
          key = step.stepKey,
          title = step.title,
          context = step.breadcrumbs,
          questions =
            step.controls.map {
              ReviewQuestion(control = it, label = it.questionLabel(), context = emptyList())
            },
        )
      else ->
        controlsWithContext.forEach { (control, breadcrumbs) ->
          add(
            key = control.canonicalPath,
            title = null,
            context = emptyList(),
            questions =
              listOf(
                ReviewQuestion(
                  control = control,
                  label = control.questionLabel(),
                  context = breadcrumbs,
                )
              ),
          )
        }
    }
  }
  return sections.values.toList()
}
