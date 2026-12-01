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
package org.openforis.collectone.v2.app.domain.validation.rules

import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.editor.ComparisonOperator
import org.openforis.collectone.v2.app.domain.model.editor.DateRule
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorValidation
import org.openforis.collectone.v2.app.domain.model.editor.TextPattern
import org.openforis.collectone.v2.app.domain.model.message
import org.openforis.collectone.v2.core.forms.xpath.XPathEngine

/**
 * Finds what is wrong with a question's validation rules as configured: bad bounds, counts,
 * patterns, dates, and references.
 */
internal object ValidationRuleIssues {
  internal fun numberRangeIssues(
    min: String,
    max: String,
    minExclusive: Boolean,
    maxExclusive: Boolean,
  ): List<DomainMessage> = buildList {
    val lo = min.takeIf(ValidationRules::isValidNumber)?.toDoubleOrNull()
    val hi = max.takeIf(ValidationRules::isValidNumber)?.toDoubleOrNull()
    if (min.isNotEmpty() && lo == null) add(EditorIssueMessage.MIN_NOT_NUMBER.message())
    if (max.isNotEmpty() && hi == null) add(EditorIssueMessage.MAX_NOT_NUMBER.message())
    if (ValidationRules.isInvertedRange(lo, hi, minExclusive, maxExclusive)) {
      add(EditorIssueMessage.MIN_MORE_THAN_MAX.message())
    }
  }

  /** Issues of a length ([isText]) or selection count range. */
  internal fun countIssues(isText: Boolean, min: String, max: String): List<DomainMessage> =
    buildList {
      val lo = min.takeIf { it.isNotEmpty() }?.toIntOrNull()
      val hi = max.takeIf { it.isNotEmpty() }?.toIntOrNull()
      if (min.isNotEmpty() && (lo == null || lo < 0)) {
        add(
          if (isText) {
            EditorIssueMessage.MIN_LENGTH_INVALID.message()
          } else {
            EditorIssueMessage.MIN_SELECTIONS_INVALID.message()
          }
        )
      }
      if (max.isNotEmpty() && (hi == null || hi < 0)) {
        add(
          if (isText) {
            EditorIssueMessage.MAX_LENGTH_INVALID.message()
          } else {
            EditorIssueMessage.MAX_SELECTIONS_INVALID.message()
          }
        )
      }
      if (lo != null && hi != null && lo > hi) {
        add(
          if (isText) {
            EditorIssueMessage.MIN_LENGTH_MORE_THAN_MAX.message()
          } else {
            EditorIssueMessage.MIN_SELECTIONS_MORE_THAN_MAX.message()
          }
        )
      }
    }

  internal fun selectionsMoreThanChoicesIssues(
    question: EditorQuestion,
    min: String,
  ): List<DomainMessage> {
    val lo = min.takeIf { it.isNotEmpty() }?.toIntOrNull()
    val tooMany = !question.usesDatasetChoices && lo != null && lo > question.choices.size
    return if (tooMany) listOf(EditorIssueMessage.MIN_SELECTIONS_MORE_THAN_CHOICES.message())
    else emptyList()
  }

  internal fun customPatternIssues(validation: EditorValidation): List<DomainMessage> {
    if (validation.pattern != TextPattern.CUSTOM) return emptyList()
    val pattern = validation.customPattern
    val issue =
      when {
        pattern.isBlank() -> EditorIssueMessage.CUSTOM_PATTERN_MISSING
        runCatching { Regex(pattern) }.isFailure -> EditorIssueMessage.CUSTOM_PATTERN_INVALID
        '\'' in pattern && '"' in pattern -> EditorIssueMessage.CUSTOM_PATTERN_QUOTES
        else -> null
      }
    return listOfNotNull(issue?.message())
  }

  internal fun dateIssues(
    validation: EditorValidation,
    min: String,
    max: String,
    minExclusive: Boolean,
    maxExclusive: Boolean,
  ): List<DomainMessage> = buildList {
    // Dates are picked with a date picker, so they're always ISO `YYYY-MM-DD`.
    if (validation.dateRule != DateRule.BETWEEN) return@buildList
    if (min.isEmpty() && max.isEmpty()) add(EditorIssueMessage.DATE_RANGE_MISSING.message())
    val lo = min.takeIf(ValidationRules::isValidDate)
    val hi = max.takeIf(ValidationRules::isValidDate)
    if (ValidationRules.isInvertedRange(lo, hi, minExclusive, maxExclusive)) {
      add(EditorIssueMessage.DATE_RANGE_REVERSED.message())
    }
  }

  internal fun comparisonIssues(
    question: EditorQuestion,
    validation: EditorValidation,
    form: EditorForm?,
  ): List<DomainMessage> {
    val cmp = validation.comparison ?: return emptyList()
    val availableOps = ComparisonOperator.availableFor(question.type)
    if (availableOps.isEmpty()) return emptyList()
    return buildList {
      if (cmp.operator !in availableOps) {
        add(
          EditorIssueMessage.COMPARISON_OPERATOR_NOT_APPLICABLE.message(
            DomainMessage.Label(cmp.operator),
            DomainMessage.Label(question.type),
          )
        )
      }
      if (cmp.targetQuestionKey.isBlank()) {
        add(EditorIssueMessage.COMPARISON_TARGET_MISSING.message())
      } else if (form != null) {
        val target = form.find(cmp.targetQuestionKey)
        when {
          target == null || target.key == question.key ->
            add(EditorIssueMessage.COMPARISON_TARGET_DELETED.message())
          !form.canReferTo(target, question.sectionId) &&
            form.sectionOf(target)?.repeatable == true ->
            add(EditorIssueMessage.COMPARISON_TARGET_IN_REPEAT.message(target.name))
          !ComparisonOperator.areCompatible(question.type, target.type) ->
            add(EditorIssueMessage.COMPARISON_TARGET_WRONG_TYPE.message(target.name))
        }
      }
    }
  }

  private fun distanceReferenceIssue(
    question: EditorQuestion,
    refKey: String,
    form: EditorForm?,
  ): DomainMessage? =
    when {
      refKey.isEmpty() -> EditorIssueMessage.DISTANCE_REFERENCE_MISSING.message()
      form == null -> null
      else -> {
        val ref = form.find(refKey)
        when {
          ref == null || ref.key == question.key ->
            EditorIssueMessage.DISTANCE_REFERENCE_DELETED.message()
          !form.canReferTo(ref, question.sectionId) && form.sectionOf(ref)?.repeatable == true ->
            EditorIssueMessage.DISTANCE_REFERENCE_IN_REPEAT.message(ref.name)
          ref.type != EditorQuestionType.LOCATION ->
            EditorIssueMessage.DISTANCE_REFERENCE_NOT_LOCATION.message(ref.name)
          else -> null
        }
      }
    }

  private fun distanceBoundsIssues(min: String, max: String): List<DomainMessage> = buildList {
    val lo = min.takeIf(ValidationRules::isValidNumber)?.toDoubleOrNull()?.takeIf { it >= 0.0 }
    val hi = max.takeIf(ValidationRules::isValidNumber)?.toDoubleOrNull()?.takeIf { it >= 0.0 }
    if (min.isNotEmpty() && lo == null) add(EditorIssueMessage.DISTANCE_MIN_INVALID.message())
    if (max.isNotEmpty() && hi == null) add(EditorIssueMessage.DISTANCE_MAX_INVALID.message())
    if (lo != null && hi != null && lo > hi) {
      add(EditorIssueMessage.DISTANCE_MIN_MORE_THAN_MAX.message())
    }
  }

  internal fun distanceIssues(
    question: EditorQuestion,
    validation: EditorValidation,
    min: String,
    max: String,
    form: EditorForm?,
  ): List<DomainMessage> {
    val refKey = validation.distanceReferenceQuestionKey.trim()
    if (refKey.isEmpty() && min.isEmpty() && max.isEmpty()) return emptyList()
    return buildList {
      distanceReferenceIssue(question, refKey, form)?.let(::add)
      addAll(distanceBoundsIssues(min, max))
    }
  }

  internal fun customExpressionIssues(validation: EditorValidation): List<DomainMessage> {
    val expr = validation.customExpression.trim()
    if (expr.isEmpty()) return emptyList()
    return if (runCatching { XPathEngine.compile(expr) }.isFailure) {
      listOf(EditorIssueMessage.CUSTOM_EXPRESSION_INVALID.message())
    } else {
      emptyList()
    }
  }
}
