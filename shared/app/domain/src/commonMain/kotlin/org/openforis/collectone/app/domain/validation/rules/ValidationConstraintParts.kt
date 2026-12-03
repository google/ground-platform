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

import org.openforis.collectone.app.domain.model.editor.ComparisonOperator
import org.openforis.collectone.app.domain.model.editor.DateRule
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.TextPattern
import org.openforis.collectone.app.domain.model.editor.ValidationCondition
import org.openforis.collectone.app.domain.model.editor.ValidationKind
import org.openforis.collectone.app.domain.model.editor.xpathStringLiteral
import org.openforis.collectone.core.forms.xpath.XPathEngine

/**
 * Builds the parts of a question's XForms constraint, one per active validation rule, each with its
 * expression and message.
 */
internal object ValidationConstraintParts {
  internal class Part(
    val xpath: String,
    val condition: ValidationCondition,
    val needsParensInConjunction: Boolean = false,
  )

  /** Valid, applicable pieces of [validation]; invalid inputs are skipped. */
  internal fun parts(
    type: EditorQuestionType,
    validation: EditorValidation,
    form: EditorForm?,
    questionKey: String?,
  ): List<Part> {
    if (type.isReadOnly) return emptyList()
    val min = validation.min.trim()
    val max = validation.max.trim()
    val structured =
      when (ValidationKind.of(type)) {
        null -> emptyList()
        ValidationKind.NUMBER_RANGE ->
          numberRangeParts(min, max, validation.minExclusive, validation.maxExclusive)
        ValidationKind.TEXT -> lengthParts(min, max) + patternParts(validation)
        ValidationKind.DATE ->
          dateParts(validation, min, max, validation.minExclusive, validation.maxExclusive)
        ValidationKind.SELECTION_COUNT -> selectionCountParts(min, max)
        ValidationKind.LOCATION -> distanceParts(validation, min, max, form, questionKey)
      }
    return structured +
      comparisonParts(type, validation, form, questionKey) +
      customExpressionParts(validation)
  }

  private fun numberRangeParts(
    min: String,
    max: String,
    minExclusive: Boolean,
    maxExclusive: Boolean,
  ): List<Part> {
    val lo = min.takeIf(ValidationRules::isValidNumber)
    val hi = max.takeIf(ValidationRules::isValidNumber)
    val minOp = if (minExclusive) ">" else ">="
    val maxOp = if (maxExclusive) "<" else "<="
    return when {
      lo != null && hi != null && !minExclusive && !maxExclusive ->
        listOf(Part(". >= $lo and . <= $hi", ValidationCondition.NumberBetween(lo, hi)))
      else ->
        buildList {
          lo?.let {
            val cond =
              if (minExclusive) ValidationCondition.NumberGreaterThan(it)
              else ValidationCondition.NumberAtLeast(it)
            add(Part(". $minOp $it", cond))
          }
          hi?.let {
            val cond =
              if (maxExclusive) ValidationCondition.NumberLessThan(it)
              else ValidationCondition.NumberAtMost(it)
            add(Part(". $maxOp $it", cond))
          }
        }
    }
  }

  private fun lengthParts(min: String, max: String): List<Part> {
    val lo = min.toIntOrNull()?.takeIf { it >= 0 }
    val hi = max.toIntOrNull()?.takeIf { it >= 0 }
    return when {
      lo != null && hi != null ->
        listOf(
          Part(
            "string-length(.) >= $lo and string-length(.) <= $hi",
            ValidationCondition.LengthBetween(lo, hi),
          )
        )
      lo != null -> listOf(Part("string-length(.) >= $lo", ValidationCondition.LengthAtLeast(lo)))
      hi != null -> listOf(Part("string-length(.) <= $hi", ValidationCondition.LengthAtMost(hi)))
      else -> emptyList()
    }
  }

  private fun patternParts(validation: EditorValidation): List<Part> {
    val pattern = validation.pattern ?: return emptyList()
    val regex =
      (if (pattern == TextPattern.CUSTOM) validation.customPattern else pattern.regex)?.takeIf(
        ::isUsableRegex
      ) ?: return emptyList()
    // ODK XForms spec, "XPath functions": regex(string value, string expression).
    return listOf(
      Part("regex(., ${xpathStringLiteral(regex)})", ValidationCondition.MatchesPattern(pattern))
    )
  }

  /** Whether [regex] compiles and can be written as one XPath string literal. */
  private fun isUsableRegex(regex: String): Boolean =
    regex.isNotBlank() && runCatching { Regex(regex) }.isSuccess && !('\'' in regex && '"' in regex)

  private fun dateParts(
    validation: EditorValidation,
    min: String,
    max: String,
    minExclusive: Boolean,
    maxExclusive: Boolean,
  ): List<Part> =
    when (validation.dateRule) {
      null -> emptyList()
      DateRule.NOT_IN_FUTURE -> listOf(Part(". <= today()", ValidationCondition.NotInFuture))
      DateRule.NOT_IN_PAST -> listOf(Part(". >= today()", ValidationCondition.NotInPast))
      DateRule.BETWEEN ->
        buildList {
          min.takeIf(ValidationRules::isValidDate)?.let {
            val op = if (minExclusive) ">" else ">="
            val cond =
              if (minExclusive) ValidationCondition.AfterDate(it)
              else ValidationCondition.OnOrAfter(it)
            add(Part(". $op date('$it')", cond))
          }
          max.takeIf(ValidationRules::isValidDate)?.let {
            val op = if (maxExclusive) "<" else "<="
            val cond =
              if (maxExclusive) ValidationCondition.BeforeDate(it)
              else ValidationCondition.OnOrBefore(it)
            add(Part(". $op date('$it')", cond))
          }
        }
    }

  private fun selectionCountParts(min: String, max: String): List<Part> {
    val lo = min.toIntOrNull()?.takeIf { it >= 0 }
    val hi = max.toIntOrNull()?.takeIf { it >= 0 }
    // ODK XForms spec, "XPath functions": count-selected(node) for `select` answers.
    return when {
      lo != null && hi != null ->
        listOf(
          Part(
            "count-selected(.) >= $lo and count-selected(.) <= $hi",
            ValidationCondition.SelectionsBetween(lo, hi),
          )
        )
      lo != null ->
        listOf(Part("count-selected(.) >= $lo", ValidationCondition.SelectionsAtLeast(lo)))
      hi != null ->
        listOf(Part("count-selected(.) <= $hi", ValidationCondition.SelectionsAtMost(hi)))
      else -> emptyList()
    }
  }

  private fun comparisonParts(
    type: EditorQuestionType,
    validation: EditorValidation,
    form: EditorForm?,
    questionKey: String?,
  ): List<Part> {
    val cmp = validation.comparison ?: return emptyList()
    if (cmp.operator !in ComparisonOperator.availableFor(type)) return emptyList()
    if (cmp.targetQuestionKey.isBlank() || form == null) return emptyList()
    val target = form.find(cmp.targetQuestionKey) ?: return emptyList()
    if (target.key == questionKey) return emptyList()
    if (!ComparisonOperator.areCompatible(type, target.type)) return emptyList()
    val contextSectionId = questionKey?.let { form.find(it)?.sectionId }.orEmpty()
    if (!form.canReferTo(target, contextSectionId)) return emptyList()
    val ref = xpathQuestionRef(form, target, contextSectionId)
    val targetName = target.label.ifBlank { target.name }
    return listOf(
      Part(
        ". ${cmp.operator.xpath} $ref",
        ValidationCondition.CompareToQuestion(cmp.operator, targetName),
      )
    )
  }

  private fun validDistanceRef(
    form: EditorForm?,
    refKey: String,
    questionKey: String?,
    contextSectionId: String,
  ): EditorQuestion? =
    form?.find(refKey)?.takeIf {
      refKey.isNotEmpty() &&
        it.key != questionKey &&
        it.type == EditorQuestionType.LOCATION &&
        form.canReferTo(it, contextSectionId)
    }

  private fun distanceParts(
    validation: EditorValidation,
    min: String,
    max: String,
    form: EditorForm?,
    questionKey: String?,
  ): List<Part> {
    val refKey = validation.distanceReferenceQuestionKey.trim()
    val contextSectionId = questionKey?.let { form?.find(it)?.sectionId }.orEmpty()
    val refQuestion = validDistanceRef(form, refKey, questionKey, contextSectionId)
    val lo =
      min.takeIf(ValidationRules::isValidNumber)?.takeIf { (it.toDoubleOrNull() ?: -1.0) >= 0.0 }
    val hi =
      max.takeIf(ValidationRules::isValidNumber)?.takeIf { (it.toDoubleOrNull() ?: -1.0) >= 0.0 }
    val hasRef = form != null && refQuestion != null
    val hasBounds = lo != null || hi != null
    if (!hasRef || !hasBounds) return emptyList()
    val refPath = xpathQuestionRef(form, refQuestion, contextSectionId)
    val refName = refQuestion.label.ifBlank { refQuestion.name }
    val distCall = "distance(., $refPath)"
    return when {
      lo != null && hi != null ->
        listOf(
          Part(
            "$distCall >= $lo and $distCall <= $hi",
            ValidationCondition.DistanceBetween(lo, hi, refName),
          )
        )
      lo != null ->
        listOf(Part("$distCall >= $lo", ValidationCondition.DistanceAtLeast(lo, refName)))
      hi != null ->
        listOf(Part("$distCall <= $hi", ValidationCondition.DistanceAtMost(hi, refName)))
      else -> emptyList()
    }
  }

  private fun customExpressionParts(validation: EditorValidation): List<Part> {
    val expr = validation.customExpression.trim()
    if (expr.isEmpty()) return emptyList()
    if (runCatching { XPathEngine.compile(expr) }.isFailure) return emptyList()
    return listOf(Part(expr, ValidationCondition.CustomExpression, needsParensInConjunction = true))
  }

  private fun xpathQuestionRef(
    form: EditorForm,
    target: EditorQuestion,
    contextSectionId: String,
  ): String {
    val targetSection = form.sectionOf(target)
    return if (targetSection?.repeatable == true && targetSection.id == contextSectionId) {
      "../${target.name}"
    } else {
      form.instancePath(target)
    }
  }
}
