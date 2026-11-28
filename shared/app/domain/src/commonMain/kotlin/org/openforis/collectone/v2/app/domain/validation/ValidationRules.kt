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
package org.openforis.collectone.v2.app.domain.validation

import org.openforis.collectone.v2.app.domain.exporter.EditorXFormsGenerator
import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.editor.ComparisonOperator
import org.openforis.collectone.v2.app.domain.model.editor.DateRule
import org.openforis.collectone.v2.app.domain.model.editor.DefaultConstraintMessage
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorValidation
import org.openforis.collectone.v2.app.domain.model.editor.TextPattern
import org.openforis.collectone.v2.app.domain.model.editor.ValidationCondition
import org.openforis.collectone.v2.app.domain.model.editor.ValidationKind
import org.openforis.collectone.v2.app.domain.model.editor.isoDateToUtcMillis
import org.openforis.collectone.v2.app.domain.model.editor.xpathStringLiteral
import org.openforis.collectone.v2.app.domain.model.message
import org.openforis.collectone.v2.core.forms.xpath.XPathEngine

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
  ): Boolean = validation != null && parts(type, validation, form, questionKey).isNotEmpty()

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
    val activeParts = parts(type, validation, form, questionKey)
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
    validation?.let { parts(type, it, form, questionKey).map(Part::condition) }.orEmpty()

  /**
   * The `jr:constraintMsg` to export: the organizer's message, or a default generated from the rule
   * (e.g. "Must be between 0 and 120."). The default is form content, not editor text: it is
   * written in English, the forms' default language, whatever the editor's language.
   */
  fun message(
    type: EditorQuestionType,
    validation: EditorValidation?,
    form: EditorForm? = null,
    questionKey: String? = null,
  ): String? =
    validation?.message?.trim()?.ifEmpty { null }
      ?: DefaultConstraintMessage.of(conditions(type, validation, form, questionKey))

  /**
   * Adapts [validation] when a question changes from [oldType] to [newType]. Type-specific rules
   * are kept only when the [ValidationKind] matches; type-independent rules
   * ([EditorValidation.customExpression], [EditorValidation.condition], [EditorValidation.message])
   * are preserved for any non-read-only type.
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
        message = validation.message,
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
          numberRangeIssues(min, max, validation.minExclusive, validation.maxExclusive)
        ValidationKind.TEXT ->
          countIssues(isText = true, min, max) + customPatternIssues(validation)
        ValidationKind.SELECTION_COUNT ->
          countIssues(isText = false, min, max) + selectionsMoreThanChoicesIssues(question, min)
        ValidationKind.DATE ->
          dateIssues(validation, min, max, validation.minExclusive, validation.maxExclusive)
        ValidationKind.LOCATION -> distanceIssues(question, validation, min, max, form)
      }
    return typeIssues +
      comparisonIssues(question, validation, form) +
      customExpressionIssues(validation)
  }

  private fun <T : Comparable<T>> isInvertedRange(
    lo: T?,
    hi: T?,
    minExclusive: Boolean,
    maxExclusive: Boolean,
  ): Boolean {
    if (lo == null || hi == null) return false
    return lo > hi || (lo == hi && (minExclusive || maxExclusive))
  }

  private fun numberRangeIssues(
    min: String,
    max: String,
    minExclusive: Boolean,
    maxExclusive: Boolean,
  ): List<DomainMessage> = buildList {
    val lo = min.takeIf(::isValidNumber)?.toDoubleOrNull()
    val hi = max.takeIf(::isValidNumber)?.toDoubleOrNull()
    if (min.isNotEmpty() && lo == null) add(EditorIssueMessage.MIN_NOT_NUMBER.message())
    if (max.isNotEmpty() && hi == null) add(EditorIssueMessage.MAX_NOT_NUMBER.message())
    if (isInvertedRange(lo, hi, minExclusive, maxExclusive)) {
      add(EditorIssueMessage.MIN_MORE_THAN_MAX.message())
    }
  }

  /** Issues of a length ([isText]) or selection count range. */
  private fun countIssues(isText: Boolean, min: String, max: String): List<DomainMessage> =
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

  private fun selectionsMoreThanChoicesIssues(
    question: EditorQuestion,
    min: String,
  ): List<DomainMessage> {
    val lo = min.takeIf { it.isNotEmpty() }?.toIntOrNull()
    val tooMany = !question.usesDatasetChoices && lo != null && lo > question.choices.size
    return if (tooMany) listOf(EditorIssueMessage.MIN_SELECTIONS_MORE_THAN_CHOICES.message())
    else emptyList()
  }

  private fun customPatternIssues(validation: EditorValidation): List<DomainMessage> {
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

  private fun dateIssues(
    validation: EditorValidation,
    min: String,
    max: String,
    minExclusive: Boolean,
    maxExclusive: Boolean,
  ): List<DomainMessage> = buildList {
    // Dates are picked with a date picker, so they're always ISO `YYYY-MM-DD`.
    if (validation.dateRule != DateRule.BETWEEN) return@buildList
    if (min.isEmpty() && max.isEmpty()) add(EditorIssueMessage.DATE_RANGE_MISSING.message())
    val lo = min.takeIf(::isValidDate)
    val hi = max.takeIf(::isValidDate)
    if (isInvertedRange(lo, hi, minExclusive, maxExclusive)) {
      add(EditorIssueMessage.DATE_RANGE_REVERSED.message())
    }
  }

  private fun comparisonIssues(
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
    val lo = min.takeIf(::isValidNumber)?.toDoubleOrNull()?.takeIf { it >= 0.0 }
    val hi = max.takeIf(::isValidNumber)?.toDoubleOrNull()?.takeIf { it >= 0.0 }
    if (min.isNotEmpty() && lo == null) add(EditorIssueMessage.DISTANCE_MIN_INVALID.message())
    if (max.isNotEmpty() && hi == null) add(EditorIssueMessage.DISTANCE_MAX_INVALID.message())
    if (lo != null && hi != null && lo > hi) {
      add(EditorIssueMessage.DISTANCE_MIN_MORE_THAN_MAX.message())
    }
  }

  private fun distanceIssues(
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

  private fun customExpressionIssues(validation: EditorValidation): List<DomainMessage> {
    val expr = validation.customExpression.trim()
    if (expr.isEmpty()) return emptyList()
    return if (runCatching { XPathEngine.compile(expr) }.isFailure) {
      listOf(EditorIssueMessage.CUSTOM_EXPRESSION_INVALID.message())
    } else {
      emptyList()
    }
  }

  fun isValidDate(text: String): Boolean = isoDateToUtcMillis(text) != null

  private class Part(
    val xpath: String,
    val condition: ValidationCondition,
    val needsParensInConjunction: Boolean = false,
  )

  /** Valid, applicable pieces of [validation]; invalid inputs are skipped. */
  private fun parts(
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
    val lo = min.takeIf(::isValidNumber)
    val hi = max.takeIf(::isValidNumber)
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
          min.takeIf(::isValidDate)?.let {
            val op = if (minExclusive) ">" else ">="
            val cond =
              if (minExclusive) ValidationCondition.AfterDate(it)
              else ValidationCondition.OnOrAfter(it)
            add(Part(". $op date('$it')", cond))
          }
          max.takeIf(::isValidDate)?.let {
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
    val lo = min.takeIf(::isValidNumber)?.takeIf { (it.toDoubleOrNull() ?: -1.0) >= 0.0 }
    val hi = max.takeIf(::isValidNumber)?.takeIf { (it.toDoubleOrNull() ?: -1.0) >= 0.0 }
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
      else -> listOf(Part("$distCall <= $hi", ValidationCondition.DistanceAtMost(hi!!, refName)))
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
