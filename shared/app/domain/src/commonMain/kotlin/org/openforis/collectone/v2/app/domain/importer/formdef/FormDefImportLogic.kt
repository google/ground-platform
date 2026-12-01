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
package org.openforis.collectone.v2.app.domain.importer.formdef

import openforis.collectone.v1.forms.FieldBinding
import org.openforis.collectone.v2.app.domain.importer.ConstraintImport
import org.openforis.collectone.v2.app.domain.importer.ImportXPath.COMPARISON
import org.openforis.collectone.v2.app.domain.importer.ImportXPath.JR_ITEXT
import org.openforis.collectone.v2.app.domain.importer.ImportXPath.OR_OPERATOR
import org.openforis.collectone.v2.app.domain.importer.ImportXPath.REF
import org.openforis.collectone.v2.app.domain.importer.ImportXPath.SELECTED_CALL
import org.openforis.collectone.v2.app.domain.importer.ImportXPath.isTrue
import org.openforis.collectone.v2.app.domain.importer.ImportXPath.stripOuterParens
import org.openforis.collectone.v2.app.domain.importer.ImportXPath.unquote
import org.openforis.collectone.v2.app.domain.importer.RelevanceImport
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.v2.app.domain.model.editor.EditorSection
import org.openforis.collectone.v2.app.domain.model.editor.EditorValidation

// Display logic, required conditions, validation, and cascading-choice filters of imported
// questions, resolved after the walk.

/**
 * Imports structured constraints (numeric range, text length/pattern, date, selection count,
 * cross-field comparison, distance, conditional wrapper) or custom XPath constraints; unparseable
 * constraints are reported in [notes].
 */
internal fun FormDefImporter.validationOf(
  question: EditorQuestion,
  binding: FieldBinding?,
  path: String,
): EditorValidation? {
  val constraint = stripOuterParens(binding?.constraint_expression.orEmpty())
  if (binding == null || constraint.isEmpty()) return null
  val maxIndex = questions.indexOfFirst { it.key == question.key }
  fun resolveAny(rawRef: String): EditorQuestion? {
    val resolvedPath = resolvePath(rawRef, path) ?: return null
    val targetKey = keyByPath[resolvedPath] ?: return null
    return questions.firstOrNull { it.key == targetKey && it.key != question.key }
  }
  fun resolveEarlier(rawRef: String): EditorQuestion? {
    val resolvedPath = resolvePath(rawRef, path) ?: return null
    val srcKey = keyByPath[resolvedPath] ?: return null
    val sourceIndex = questions.indexOfFirst { it.key == srcKey }
    return if (sourceIndex in 0 until maxIndex) questions[sourceIndex] else null
  }
  val validation =
    ConstraintImport.parse(
      type = question.type,
      constraint = constraint,
      message = constraintMessage(binding, path),
      resolveQuestion = ::resolveAny,
      resolveEarlierQuestion = ::resolveEarlier,
    )
  if (validation == null) {
    notes += "Constraint \"$constraint\" on \"${question.label}\" isn't supported by the editor."
  }
  return validation
}

internal fun FormDefImporter.requiredConditionOf(
  question: EditorQuestion,
  binding: FieldBinding?,
): EditorRelevance? {
  val raw = binding?.required_expression?.trim().orEmpty()
  if (raw.isEmpty() || isTrue(raw) || raw.lowercase() in setOf("false()", "false")) {
    return null
  }
  val contextPath = pathByKey[question.key].orEmpty()
  val maxIndex = questions.indexOfFirst { it.key == question.key }
  fun source(rawRef: String): EditorQuestion? {
    val resolvedPath = resolvePath(rawRef, contextPath) ?: return null
    val srcKey = keyByPath[resolvedPath] ?: return null
    val sourceIndex = questions.indexOfFirst { it.key == srcKey }
    return if (sourceIndex in 0 until maxIndex) questions[sourceIndex] else null
  }
  val cond = RelevanceImport.parse(stripOuterParens(raw), ::source)
  if (cond == null) {
    notes += "Required expression \"$raw\" on \"${question.label}\" isn't supported by the editor."
  }
  return cond
}

internal fun FormDefImporter.constraintMessage(binding: FieldBinding, path: String): String {
  val raw = binding.constraint_message.trim()
  if (raw.isNotEmpty()) {
    val itextMatch = JR_ITEXT.matchEntire(raw)
    if (itextMatch != null) {
      val id = unquote(itextMatch.groupValues[1])
      return strings[id]?.trim() ?: raw
    }
    return raw
  }
  return strings["/$rootName/$path:jr:constraintMsg"]?.trim()
    ?: strings["/data/$path:jr:constraintMsg"]?.trim()
    ?: strings["$path:jr:constraintMsg"]?.trim()
    ?: ""
}

internal fun FormDefImporter.parseRelevance(
  key: String,
  maxIndex: Int,
  labelForNote: String,
): EditorRelevance? {
  val rawExpression = relevanceByKey[key] ?: return null
  val contextPath = relevanceContextByKey[key] ?: pathByKey[key].orEmpty()
  // Display logic may only depend on questions asked before ([maxIndex]).
  fun source(rawRef: String): EditorQuestion? {
    val resolvedPath = resolvePath(rawRef, contextPath) ?: return null
    val srcKey = keyByPath[resolvedPath] ?: return null
    val sourceIndex = questions.indexOfFirst { it.key == srcKey }
    return if (sourceIndex in 0 until maxIndex) questions[sourceIndex] else null
  }
  val relevance = RelevanceImport.parse(stripOuterParens(rawExpression), ::source)
  if (relevance == null) {
    notes += "Display logic \"$rawExpression\" on \"$labelForNote\" isn't supported by the editor."
  }
  return relevance
}

internal fun FormDefImporter.relevanceOf(question: EditorQuestion): EditorRelevance? {
  val index = questions.indexOfFirst { it.key == question.key }
  return parseRelevance(question.key, index, question.label)
}

internal fun FormDefImporter.relevanceOfSection(section: EditorSection): EditorRelevance? {
  val firstQuestionIndex = questions.indexOfFirst { it.sectionId == section.id }
  val maxIndex = if (firstQuestionIndex >= 0) firstQuestionIndex else questions.size
  return parseRelevance(section.id, maxIndex, section.title)
}

/**
 * The `(choice column, parent question key)` of a cascading select's itemset predicate (XLSForm
 * `choice_filter`), or `null` when [filter] isn't one. Recognizes, in any of its `or` clauses,
 * `<column> = <parent ref>` (either way round) and `selected(<parent ref>, <column>)`
 * (select-multiple parents, and what the editor writes). Other clauses, such as the editor's
 * `string-length(parent_value) = 0` (formerly `parent_value = ''`) for choices shown under every
 * parent value, are skipped.
 */
internal fun FormDefImporter.parseItemsetParentFilter(
  filter: String,
  contextPath: String,
): Pair<String, String>? =
  stripOuterParens(filter)
    .takeIf { it.isNotEmpty() }
    ?.split(OR_OPERATOR)
    ?.firstNotNullOfOrNull { rawClause ->
      val clause = stripOuterParens(rawClause)
      val selected = SELECTED_CALL.matchEntire(clause)
      val comparison = COMPARISON.matchEntire(clause)?.takeIf { it.groupValues[2] == "=" }
      when {
        selected != null ->
          cascadeColumnAndParent(selected.groupValues[2], selected.groupValues[1], contextPath)
        comparison != null -> {
          val lhs = comparison.groupValues[1].trim()
          val rhs = comparison.groupValues[3].trim()
          cascadeColumnAndParent(lhs, rhs, contextPath)
            ?: cascadeColumnAndParent(rhs, lhs, contextPath)
        }
        else -> null
      }
    }

/**
 * `(column, parent question key)` when [column] is a bare choice column name and [parentRef] a
 * field reference (not a literal); the key falls back to the reference's last step when it doesn't
 * resolve to an imported question.
 */
internal fun FormDefImporter.cascadeColumnAndParent(
  column: String,
  parentRef: String,
  contextPath: String,
): Pair<String, String>? {
  val ref = parentRef.trim()
  val isFieldRef =
    ref.isNotEmpty() &&
      ref.first() !in "'\"" &&
      ref.toDoubleOrNull() == null &&
      ref.none(Char::isWhitespace)
  if (!isFieldRef || !REF.matches(column) || column.contains('/')) return null
  val parentKey =
    resolvePath(ref, contextPath)?.let { keyByPath[it] }
      ?: ref.removePrefix("\${").removeSuffix("}").substringAfterLast('/')
  return parentKey.takeIf { it.isNotBlank() }?.let { column to it }
}
