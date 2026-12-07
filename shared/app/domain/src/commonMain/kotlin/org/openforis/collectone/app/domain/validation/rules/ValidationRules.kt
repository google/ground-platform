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
package org.openforis.collectone.app.domain.validation.rules

import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.editor.DefaultConstraintMessage
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.TextPattern
import org.openforis.collectone.app.domain.model.editor.ValidationCondition
import org.openforis.collectone.app.domain.model.editor.ValidationKind
import org.openforis.collectone.app.domain.model.editor.isoDateToUtcMillis
import org.openforis.collectone.app.domain.model.message

/**
 * Compiles [EditorValidation] to XForms, reads it as [ValidationCondition]s for the editor to
 * describe, and writes the default `jr:constraintMsg` exported with the form.
 */
object ValidationRules {
  // XPath 1.0 section 3.7 `Number` literal, with an optional leading minus (no exponents).
  private val NUMBER_PATTERN = Regex("^-?(\\d+(\\.\\d*)?|\\.\\d+)$")

  /** Whether [text] is a plain decimal number that can be written as an XPath literal. */
  fun isValidNumber(text: String): Boolean = NUMBER_PATTERN.matches(text)

  /** Whether [validation] constrains anything for a question of [type]. */
  fun isActive(
    type: EditorQuestionType,
    validation: EditorValidation?,
    form: EditorForm? = null,
    questionKey: String? = null,
  ): Boolean =
    validation != null &&
      ValidationConstraintParts.parts(type, validation, form, questionKey).isNotEmpty()

  /**
   * XPath `constraint` for a question of [type] (ODK XForms spec, "Bindings": `constraint` is
   * evaluated with `.` as the question's value), or `null` when no rule is set.
   */
  fun constraintExpression(
    type: EditorQuestionType,
    validation: EditorValidation?,
    form: EditorForm? = null,
    questionKey: String? = null,
  ): String? {
    if (validation == null) return null
    val activeParts = ValidationConstraintParts.parts(type, validation, form, questionKey)
    if (activeParts.isEmpty()) return null
    val core =
      if (activeParts.size == 1) {
        activeParts.single().xpath
      } else {
        activeParts.joinToString(" and ") { part ->
          if (part.needsParensInConjunction) "(${part.xpath})" else part.xpath
        }
      }
    val condExpr =
      if (validation.condition != null && form != null && questionKey != null) {
        val question = form.find(questionKey)
        if (question != null) {
          EditorXFormsGenerator.relevantExpression(
            form = form,
            relevance = validation.condition,
            targetQuestionIndex = form.indexOf(questionKey),
            contextSectionId = question.sectionId,
          )
        } else {
          null
        }
      } else {
        null
      }
    return if (condExpr != null) "not($condExpr) or ($core)" else core
  }

  /** The conditions [validation] sets for a question of [type]; invalid inputs are skipped. */
  fun conditions(
    type: EditorQuestionType,
    validation: EditorValidation?,
    form: EditorForm? = null,
    questionKey: String? = null,
  ): List<ValidationCondition> =
    validation
      ?.let {
        ValidationConstraintParts.parts(type, it, form, questionKey)
          .map(ValidationConstraintParts.Part::condition)
      }
      .orEmpty()

  /**
   * The `jr:constraintMsg` to export (ODK XForms spec, "Bindings": one message per bind, whichever
   * part of the `constraint` fails).
   * - Predefined rules (bounds, lengths, preset patterns, dates, counts, comparisons, distances)
   *   use the message generated from them (e.g. "Must be between 0 and 120."). It is form content,
   *   not editor text: it is written in English, the forms' default language, whatever the editor's
   *   language.
   * - Custom rules ([EditorValidation.usesCustomRule]) use the organizer's
   *   [EditorValidation.message], after the generated message of any predefined rules set with
   *   them; without one, the generated message covers them too.
   * - A stored message on predefined rules alone ([hasLegacyMessage]) comes from an imported form
   *   or an earlier version of the editor. It is still exported, so opening and saving a form never
   *   drops it; the editor offers no way to write one, only to remove it.
   */
  fun message(
    type: EditorQuestionType,
    validation: EditorValidation?,
    form: EditorForm? = null,
    questionKey: String? = null,
  ): String? {
    val custom = validation?.message?.trim().orEmpty()
    if (custom.isEmpty()) {
      return DefaultConstraintMessage.of(conditions(type, validation, form, questionKey))
    }
    if (validation?.usesCustomRule != true) return custom
    return listOfNotNull(predefinedMessage(type, validation, form, questionKey), custom)
      .joinToString(" ")
  }

  /**
   * The message generated from the predefined rules of [validation] alone, which collectors see for
   * them, or `null` when it sets none.
   */
  fun predefinedMessage(
    type: EditorQuestionType,
    validation: EditorValidation?,
    form: EditorForm? = null,
    questionKey: String? = null,
  ): String? =
    DefaultConstraintMessage.of(
      conditions(type, validation, form, questionKey).filterNot(::isCustomRule)
    )

  /**
   * The message collectors see when [validation] has no message of its own: [message] without
   * [EditorValidation.message], generated from all its rules, or `null` when it sets none. The
   * editor shows it as a hint wherever the organizer's message is used in its place.
   */
  fun standardMessage(
    type: EditorQuestionType,
    validation: EditorValidation?,
    form: EditorForm? = null,
    questionKey: String? = null,
  ): String? = message(type, validation?.copy(message = ""), form, questionKey)

  /**
   * Whether [validation] carries a message of its own although it has no custom rule: one from an
   * imported form, or written before custom messages were limited to custom rules.
   */
  fun hasLegacyMessage(validation: EditorValidation?): Boolean =
    validation != null && validation.message.isNotBlank() && !validation.usesCustomRule

  /**
   * [validation] as read from an exported form, with [EditorValidation.message] reduced to what the
   * organizer wrote: blank when the stored `jr:constraintMsg` is the one [message] generates, and
   * without the generated message of the predefined rules when a custom rule's message follows it.
   * Any other message is kept as it is.
   */
  fun withImportedMessage(
    type: EditorQuestionType,
    validation: EditorValidation,
    form: EditorForm? = null,
    questionKey: String? = null,
  ): EditorValidation {
    val stored = validation.message.trim()
    if (stored.isEmpty()) return validation
    val conditions = conditions(type, validation, form, questionKey)
    if (stored == DefaultConstraintMessage.of(conditions)) return validation.copy(message = "")
    val prefix =
      DefaultConstraintMessage.of(conditions.filterNot(::isCustomRule))?.takeIf {
        validation.usesCustomRule
      }
    return if (prefix != null && stored.startsWith("$prefix ")) {
      validation.copy(message = stored.removePrefix("$prefix ").trim())
    } else {
      validation
    }
  }

  private fun isCustomRule(condition: ValidationCondition): Boolean =
    condition == ValidationCondition.CustomExpression ||
      (condition is ValidationCondition.MatchesPattern && condition.pattern == TextPattern.CUSTOM)

  /**
   * Adapts [validation] when a question changes from [oldType] to [newType]. Type-specific rules
   * are kept only when the [ValidationKind] matches; type-independent rules
   * ([EditorValidation.customExpression], [EditorValidation.condition]) are preserved for any
   * non-read-only type, and [EditorValidation.message] with the custom rule it was written for.
   */
  fun adaptToType(
    oldType: EditorQuestionType,
    newType: EditorQuestionType,
    validation: EditorValidation?,
  ): EditorValidation? {
    if (validation == null || newType.isReadOnly) return null
    val oldKind = ValidationKind.of(oldType)
    val newKind = ValidationKind.of(newType)
    if (oldKind != null && oldKind == newKind) return validation
    val kept =
      EditorValidation(
        customExpression = validation.customExpression,
        condition = validation.condition,
        message = validation.message.takeIf { validation.customExpression.isNotBlank() }.orEmpty(),
      )
    return kept.takeIf { it != EditorValidation() }
  }

  /** Problems that prevent the question's validation from compiling to a meaningful constraint. */
  fun issues(question: EditorQuestion, form: EditorForm? = null): List<DomainMessage> {
    val validation = question.validation ?: return emptyList()
    if (question.type.isReadOnly) return emptyList()
    val min = validation.min.trim()
    val max = validation.max.trim()
    val typeIssues =
      when (ValidationKind.of(question.type)) {
        null -> emptyList()
        ValidationKind.NUMBER_RANGE ->
          ValidationRuleIssues.numberRangeIssues(
            min,
            max,
            validation.minExclusive,
            validation.maxExclusive,
          )
        ValidationKind.TEXT ->
          ValidationRuleIssues.countIssues(isText = true, min, max) +
            ValidationRuleIssues.customPatternIssues(validation)
        ValidationKind.SELECTION_COUNT ->
          ValidationRuleIssues.countIssues(isText = false, min, max) +
            ValidationRuleIssues.selectionsMoreThanChoicesIssues(question, min)
        ValidationKind.DATE ->
          ValidationRuleIssues.dateIssues(
            validation,
            min,
            max,
            validation.minExclusive,
            validation.maxExclusive,
          )
        ValidationKind.LOCATION ->
          ValidationRuleIssues.distanceIssues(question, validation, min, max, form)
      }
    return typeIssues +
      ValidationRuleIssues.comparisonIssues(question, validation, form) +
      ValidationRuleIssues.customExpressionIssues(validation)
  }

  /**
   * The [issues] of [question]'s validation by the input each is about, for the editor to show the
   * error on that input.
   */
  fun fieldIssues(
    question: EditorQuestion,
    form: EditorForm? = null,
  ): Map<ValidationField, List<DomainMessage>> =
    issues(question, form)
      .mapNotNull { issue -> ValidationField.of(issue)?.let { it to issue } }
      .groupBy({ it.first }, { it.second })

  internal fun <T : Comparable<T>> isInvertedRange(
    lo: T?,
    hi: T?,
    minExclusive: Boolean,
    maxExclusive: Boolean,
  ): Boolean {
    if (lo == null || hi == null) return false
    return lo > hi || (lo == hi && (minExclusive || maxExclusive))
  }

  fun isValidDate(text: String): Boolean = isoDateToUtcMillis(text) != null
}
