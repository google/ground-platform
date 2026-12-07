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
package org.openforis.collectone.app.domain.model.editor

import org.openforis.collectone.app.domain.model.message

/** Family of structured validation rules that applies to a question type. */
enum class ValidationKind {
  /** Integer / decimal: minimum and maximum value (inclusive or exclusive) and field comparison. */
  NUMBER_RANGE,
  /** Text: minimum / maximum length, optional pattern, and field comparison. */
  TEXT,
  /** Date: not in the future / past, between two dates, and field comparison. */
  DATE,
  /** Select multiple: minimum / maximum number of selected choices. */
  SELECTION_COUNT,
  /** Location (geopoint): minimum / maximum distance in meters from another location question. */
  LOCATION;

  companion object {
    /** Rule family for [type], or `null` if the type has no structured validation rules. */
    fun of(type: EditorQuestionType): ValidationKind? =
      when (type) {
        EditorQuestionType.NUMBER -> NUMBER_RANGE
        EditorQuestionType.TEXT,
        EditorQuestionType.LONG_TEXT -> TEXT
        EditorQuestionType.DATE -> DATE
        EditorQuestionType.SELECT_MULTIPLE -> SELECTION_COUNT
        EditorQuestionType.LOCATION -> LOCATION
        else -> null
      }
  }
}

/** Which dates a date question accepts. */
enum class DateRule {
  NOT_IN_FUTURE,
  NOT_IN_PAST,
  BETWEEN,
}

/** Preset text patterns, compiled to the XForms `regex()` function. */
enum class TextPattern(val regex: String?) {
  EMAIL("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"),
  DIGITS("^[0-9]+$"),
  LETTERS("^[A-Za-z]+$"),
  CUSTOM(null),
}

/** Operator for comparing a question's answer against another question's answer. */
enum class ComparisonOperator(val xpath: String) {
  EQUALS("="),
  NOT_EQUALS("!="),
  GREATER_THAN(">"),
  GREATER_THAN_OR_EQUAL(">="),
  LESS_THAN("<"),
  LESS_THAN_OR_EQUAL("<=");

  companion object {
    fun fromXpath(op: String): ComparisonOperator? = entries.firstOrNull { it.xpath == op }

    fun supportsType(type: EditorQuestionType): Boolean = availableFor(type).isNotEmpty()

    fun availableFor(type: EditorQuestionType): List<ComparisonOperator> =
      when (type) {
        EditorQuestionType.NUMBER,
        EditorQuestionType.DATE -> entries
        EditorQuestionType.TEXT,
        EditorQuestionType.LONG_TEXT -> listOf(EQUALS, NOT_EQUALS)
        else -> emptyList()
      }

    fun areCompatible(left: EditorQuestionType, right: EditorQuestionType): Boolean =
      when (left) {
        EditorQuestionType.NUMBER -> right == EditorQuestionType.NUMBER
        EditorQuestionType.DATE -> right == EditorQuestionType.DATE
        EditorQuestionType.TEXT,
        EditorQuestionType.LONG_TEXT ->
          right == EditorQuestionType.TEXT || right == EditorQuestionType.LONG_TEXT
        else -> false
      }
  }
}

/**
 * Cross-field comparison rule (`. <operator> <target>`), e.g. `end_date >= start_date` or
 * `harvested_area <= total_area`. The target is referenced by [EditorQuestion.key] so renaming a
 * question keeps the rule intact.
 */
data class EditorFieldComparison(
  val operator: ComparisonOperator = ComparisonOperator.GREATER_THAN_OR_EQUAL,
  val targetQuestionKey: String = "",
)

/**
 * One condition a valid answer meets, read from a question's [EditorValidation] by
 * [ValidationRules.conditions]. The editor describes each in the user's language; numbers are kept
 * as the organizer typed them, and dates are ISO `YYYY-MM-DD`.
 */
sealed interface ValidationCondition {
  data class NumberBetween(val min: String, val max: String) : ValidationCondition

  data class NumberAtLeast(val min: String) : ValidationCondition

  data class NumberGreaterThan(val min: String) : ValidationCondition

  data class NumberAtMost(val max: String) : ValidationCondition

  data class NumberLessThan(val max: String) : ValidationCondition

  data class LengthBetween(val min: Int, val max: Int) : ValidationCondition

  data class LengthAtLeast(val min: Int) : ValidationCondition

  data class LengthAtMost(val max: Int) : ValidationCondition

  data class MatchesPattern(val pattern: TextPattern) : ValidationCondition

  data object NotInFuture : ValidationCondition

  data object NotInPast : ValidationCondition

  data class OnOrAfter(val date: String) : ValidationCondition

  data class AfterDate(val date: String) : ValidationCondition

  data class OnOrBefore(val date: String) : ValidationCondition

  data class BeforeDate(val date: String) : ValidationCondition

  data class SelectionsBetween(val min: Int, val max: Int) : ValidationCondition

  data class SelectionsAtLeast(val min: Int) : ValidationCondition

  data class SelectionsAtMost(val max: Int) : ValidationCondition

  data class CompareToQuestion(val operator: ComparisonOperator, val targetName: String) :
    ValidationCondition

  data class DistanceBetween(
    val minMeters: String,
    val maxMeters: String,
    val referenceName: String,
  ) : ValidationCondition

  data class DistanceAtLeast(val minMeters: String, val referenceName: String) : ValidationCondition

  data class DistanceAtMost(val maxMeters: String, val referenceName: String) : ValidationCondition

  data object CustomExpression : ValidationCondition
}

/**
 * Structured validation for one question. Which fields are used depends on the question's
 * [ValidationKind]:
 * - [ValidationKind.NUMBER_RANGE]: [min] / [max] are numbers ([minExclusive] / [maxExclusive] for
 *   strict `>` / `<`); optional [comparison] against another number question.
 * - [ValidationKind.TEXT]: [min] / [max] are lengths; [pattern] / [customPattern]; optional
 *   [comparison] (`=` / `!=`) against another text question.
 * - [ValidationKind.DATE]: [dateRule]; for [DateRule.BETWEEN], [min] / [max] are `YYYY-MM-DD`
 *   ([minExclusive] / [maxExclusive] for strict `>` / `<`); optional [comparison] against another
 *   date question.
 * - [ValidationKind.SELECTION_COUNT]: [min] / [max] are selection counts.
 * - [ValidationKind.LOCATION]: [distanceReferenceQuestionKey] plus [min] / [max] distance in
 *   meters.
 *
 * Any non-read-only question also supports [customExpression] (arbitrary XPath constraint) and
 * [condition] (apply validation only when the condition holds: `not(<cond>) or (<rule>)`).
 *
 * [message] is the organizer's error message for the custom rules ([usesCustomRule]), shown to data
 * collectors (`jr:constraintMsg`); predefined rules use a message generated from them, as custom
 * rules do when [message] is blank ([ValidationRules.message]).
 */
data class EditorValidation(
  val min: String = "",
  val max: String = "",
  val minExclusive: Boolean = false,
  val maxExclusive: Boolean = false,
  val dateRule: DateRule? = null,
  val pattern: TextPattern? = null,
  val customPattern: String = "",
  val comparison: EditorFieldComparison? = null,
  val distanceReferenceQuestionKey: String = "",
  val customExpression: String = "",
  val condition: EditorRelevance? = null,
  val message: String = "",
) {
  /**
   * Whether a custom rule is set, valid or not: a custom [pattern] or a [customExpression]. These
   * are the only rules whose error [message] the organizer writes.
   */
  val usesCustomRule: Boolean
    get() = pattern == TextPattern.CUSTOM || customExpression.isNotBlank()
}

/**
 * The default `jr:constraintMsg` of [ValidationRules.message], in English: "Must " and the
 * conditions joined by "and" (e.g. "Must be 3–40 characters long and contain only digits."), or the
 * selection count as a sentence ("Select at least 2 options.").
 */
internal object DefaultConstraintMessage {
  fun of(conditions: List<ValidationCondition>): String? {
    if (conditions.isEmpty()) return null
    val phrases = conditions.joinToString(" and ") { phrase(it) }
    return if (conditions.all(::isSelectionCount)) {
      phrases.replaceFirstChar { it.uppercase() } + "."
    } else {
      "Must $phrases."
    }
  }

  private fun isSelectionCount(condition: ValidationCondition): Boolean =
    condition is ValidationCondition.SelectionsBetween ||
      condition is ValidationCondition.SelectionsAtLeast ||
      condition is ValidationCondition.SelectionsAtMost

  private fun phrase(condition: ValidationCondition): String =
    when (condition) {
      is ValidationCondition.NumberBetween -> "be between ${condition.min} and ${condition.max}"
      is ValidationCondition.NumberAtLeast -> "be at least ${condition.min}"
      is ValidationCondition.NumberGreaterThan -> "be greater than ${condition.min}"
      is ValidationCondition.NumberAtMost -> "be at most ${condition.max}"
      is ValidationCondition.NumberLessThan -> "be less than ${condition.max}"
      is ValidationCondition.LengthBetween -> "be ${condition.min}–${condition.max} characters long"
      is ValidationCondition.LengthAtLeast ->
        "be at least ${count(condition.min, "character")} long"
      is ValidationCondition.LengthAtMost -> "be at most ${count(condition.max, "character")} long"
      is ValidationCondition.MatchesPattern ->
        when (condition.pattern) {
          TextPattern.EMAIL -> "be an email address"
          TextPattern.DIGITS -> "contain only digits"
          TextPattern.LETTERS -> "contain only letters A–Z"
          TextPattern.CUSTOM -> "match the pattern"
        }
      ValidationCondition.NotInFuture -> "not be in the future"
      ValidationCondition.NotInPast -> "not be in the past"
      is ValidationCondition.OnOrAfter -> "be on or after ${friendlyDate(condition.date)}"
      is ValidationCondition.AfterDate -> "be after ${friendlyDate(condition.date)}"
      is ValidationCondition.OnOrBefore -> "be on or before ${friendlyDate(condition.date)}"
      is ValidationCondition.BeforeDate -> "be before ${friendlyDate(condition.date)}"
      is ValidationCondition.SelectionsBetween ->
        "select between ${condition.min} and ${condition.max} options"
      is ValidationCondition.SelectionsAtLeast ->
        "select at least ${count(condition.min, "option")}"
      is ValidationCondition.SelectionsAtMost -> "select at most ${count(condition.max, "option")}"
      is ValidationCondition.CompareToQuestion -> {
        val opPhrase =
          when (condition.operator) {
            ComparisonOperator.EQUALS -> "equal"
            ComparisonOperator.NOT_EQUALS -> "not equal"
            ComparisonOperator.GREATER_THAN -> "be greater than"
            ComparisonOperator.GREATER_THAN_OR_EQUAL -> "be at least"
            ComparisonOperator.LESS_THAN -> "be less than"
            ComparisonOperator.LESS_THAN_OR_EQUAL -> "be at most"
          }
        "$opPhrase ${condition.targetName}"
      }
      is ValidationCondition.DistanceBetween ->
        "be between ${condition.minMeters} and ${condition.maxMeters} meters from ${condition.referenceName}"
      is ValidationCondition.DistanceAtLeast ->
        "be at least ${condition.minMeters} meters from ${condition.referenceName}"
      is ValidationCondition.DistanceAtMost ->
        "be within ${condition.maxMeters} meters of ${condition.referenceName}"
      ValidationCondition.CustomExpression -> "satisfy the validation rule"
    }

  private fun count(n: Int, noun: String): String = if (n == 1) "1 $noun" else "$n ${noun}s"
}
