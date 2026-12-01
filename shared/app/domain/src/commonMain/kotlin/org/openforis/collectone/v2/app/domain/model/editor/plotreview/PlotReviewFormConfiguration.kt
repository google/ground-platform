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
package org.openforis.collectone.v2.app.domain.model.editor.plotreview

import org.openforis.collectone.v2.app.domain.model.FormAvailability
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusConfig
import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusRule
import org.openforis.collectone.v2.app.domain.model.editor.EditorValidation
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.app.domain.model.editor.SaveToRules
import org.openforis.collectone.v2.app.domain.model.editor.StatusConditionSubject
import org.openforis.collectone.v2.app.domain.model.editor.form
import org.openforis.collectone.v2.app.domain.model.editor.structure.withoutQuestions

/**
 * Adds the plot review's questions, save-to mappings, and status rules to the desk and field Forms.
 */
internal object PlotReviewFormConfiguration {
  private fun EditorForm.keyOf(name: String): String? =
    questions.firstOrNull { it.name == name }?.key

  /** First unused `q<N>` question key of [questions]. */
  private fun nextQuestionKey(questions: List<EditorQuestion>): String {
    val used = questions.map { it.key }.toSet()
    var n = questions.size + 1
    while ("q$n" in used) n++
    return "q$n"
  }

  /** [questions] plus the question [create] builds (from a free key) if none is named [name]. */
  private fun ensure(
    questions: List<EditorQuestion>,
    name: String,
    create: (key: String) -> EditorQuestion,
  ): List<EditorQuestion> =
    if (questions.any { it.name == name }) questions
    else questions + create(nextQuestionKey(questions))

  /**
   * [form] as the web-only desk check for [options]: with the confidence question (and, with field
   * validation, the flagging questions), its answers saved to plot properties of the same names
   * (only the flag reason for blind field checks), and its status rules.
   */
  internal fun configureDesk(
    form: EditorForm,
    layer: EntityDataset,
    options: PlotReviewOptions,
  ): EditorForm {
    val field = options.fieldValidation
    var questions =
      ensure(form.questions, PlotReviewWorkflow.DESK_CONFIDENCE) { key ->
        EditorQuestion(
          key = key,
          name = PlotReviewWorkflow.DESK_CONFIDENCE,
          type = EditorQuestionType.NUMBER,
          label = "Confidence (0–100)",
          hint = "0 is a guess, 100 is certain.",
          required = true,
          validation = EditorValidation(min = "0", max = "100"),
        )
      }
    if (field) {
      questions =
        ensure(questions, PlotReviewWorkflow.NEEDS_FIELD_CHECK) { key ->
          EditorQuestion(
            key = key,
            name = PlotReviewWorkflow.NEEDS_FIELD_CHECK,
            type = EditorQuestionType.SELECT_ONE,
            label = "Does this plot need a field visit?",
            required = true,
            choices = PlotReviewWorkflow.YES_NO,
          )
        }
      val needsVisitKey = questions.first { it.name == PlotReviewWorkflow.NEEDS_FIELD_CHECK }.key
      questions =
        ensure(questions, PlotReviewWorkflow.FLAG_REASON) { key ->
          EditorQuestion(
            key = key,
            name = PlotReviewWorkflow.FLAG_REASON,
            type = EditorQuestionType.LONG_TEXT,
            label = "What should the field crew check?",
            required = true,
            relevance =
              EditorRelevance(needsVisitKey, RelevanceOperator.EQUALS, PlotReviewWorkflow.YES),
          )
        }
    }
    val (kept, removedKeys) =
      if (field) questions to emptySet()
      else
        PlotReviewWorkflow.withoutQuestions(
          questions,
          setOf(PlotReviewWorkflow.NEEDS_FIELD_CHECK, PlotReviewWorkflow.FLAG_REASON),
        )
    val updated =
      form.copy(
        questions = kept,
        availability = FormAvailability.WEB,
      )

    val showDeskAnswers = !field || options.showDeskAnswersInField
    val answers = PlotReviewWorkflow.deskAnswers(updated).map { it.key }.toSet()
    val mappings =
      SaveToRules.savableQuestions(updated).fold(
        removedKeys.fold(updated.saveTo, EditorSaveTo::withoutQuestion)
      ) { saveTo, q ->
        val property =
          when {
            q.name == PlotReviewWorkflow.FLAG_REASON -> PlotReviewWorkflow.FLAG_REASON
            q.key in answers && showDeskAnswers -> q.name.takeIf { isPlotProperty(it, layer) }
            // The flag question, geometry (plots keep their own), and hidden desk answers.
            else -> null
          }
        saveTo.withMapping(q.key, property)
      }
    return updated.copy(
      saveTo =
        mappings.copy(
          status = EditorStatusConfig(enabled = true, rules = deskRules(updated, layer, options))
        )
    )
  }

  /** Whether [name] can be a plot property that a review Form writes. */
  private fun isPlotProperty(name: String, layer: EntityDataset): Boolean =
    !SaveToRules.isReservedProperty(name) &&
      name != layer.keyProperty &&
      name != layer.labelProperty &&
      name !in SamplePlotProperties.all

  private fun deskRules(
    form: EditorForm,
    layer: EntityDataset,
    options: PlotReviewOptions,
  ): List<EditorStatusRule> = buildList {
    if (options.fieldValidation) {
      form.keyOf(PlotReviewWorkflow.NEEDS_FIELD_CHECK)?.let { key ->
        add(
          EditorStatusRule(
            subject = StatusConditionSubject.QUESTION,
            questionKey = key,
            operator = RelevanceOperator.EQUALS,
            value = PlotReviewWorkflow.YES,
            badge = PlotReviewWorkflow.NEEDS_FIELD_VALIDATION,
          )
        )
      }
      val threshold = options.autoFlagBelowConfidence.coerceIn(0, 100)
      val confidenceKey = form.keyOf(PlotReviewWorkflow.DESK_CONFIDENCE)
      if (threshold > 0 && confidenceKey != null) {
        add(
          EditorStatusRule(
            subject = StatusConditionSubject.QUESTION,
            questionKey = confidenceKey,
            operator = RelevanceOperator.LESS_THAN,
            value = threshold.toString(),
            badge = PlotReviewWorkflow.NEEDS_FIELD_VALIDATION,
          )
        )
      }
      // Published Forms embed the layer's plots, so `sample_order` (fixed when plots are
      // generated) can be read from the plot being checked.
      if (options.spotCheckCount > 0 && layer.property(SamplePlotProperties.SAMPLE_ORDER) != null) {
        add(
          EditorStatusRule(
            subject = StatusConditionSubject.ENTITY_PROPERTY,
            property = SamplePlotProperties.SAMPLE_ORDER,
            operator = RelevanceOperator.LESS_THAN,
            value = (options.spotCheckCount + 1).toString(),
            badge = PlotReviewWorkflow.NEEDS_FIELD_VALIDATION,
          )
        )
      }
    }
    add(
      EditorStatusRule(
        subject = StatusConditionSubject.SUBMISSIONS,
        badge = PlotReviewWorkflow.DESK_VERIFIED,
      )
    )
  }

  /** [form] as the mobile-only field check: its questions, their mappings, and status rules. */
  internal fun configureField(form: EditorForm): EditorForm {
    val updated =
      form.copy(
        questions =
          ensure(
            form.questions,
            PlotReviewWorkflow.PLOT_REACHED,
            PlotReviewFormTemplates::reachedQuestion,
          ),
        availability = FormAvailability.MOBILE,
      )
    val mapped =
      mapOf(
          PlotReviewWorkflow.PLOT_REACHED to PlotReviewWorkflow.PLOT_REACHED,
          PlotReviewWorkflow.FIELD_LOCATION to null,
          PlotReviewWorkflow.FIELD_LAND_COVER to PlotReviewWorkflow.FIELD_LAND_COVER,
          PlotReviewWorkflow.FIELD_PHOTO to null,
          PlotReviewWorkflow.FIELD_NOTES to PlotReviewWorkflow.FIELD_NOTES,
        )
        .entries
        .fold(updated.saveTo) { s, (name, prop) ->
          updated.keyOf(name)?.let { s.withMapping(it, prop) } ?: s
        }
    val notReached =
      updated.keyOf(PlotReviewWorkflow.PLOT_REACHED)?.let { key ->
        EditorStatusRule(
          subject = StatusConditionSubject.QUESTION,
          questionKey = key,
          operator = RelevanceOperator.EQUALS,
          value = PlotReviewWorkflow.NO,
          badge = PlotReviewWorkflow.NOT_REACHABLE,
        )
      }
    val submitted =
      EditorStatusRule(
        subject = StatusConditionSubject.SUBMISSIONS,
        badge = PlotReviewWorkflow.FIELD_VERIFIED,
      )
    return updated.copy(
      saveTo =
        mapped.copy(
          status = EditorStatusConfig(enabled = true, rules = listOfNotNull(notReached, submitted))
        )
    )
  }
}
