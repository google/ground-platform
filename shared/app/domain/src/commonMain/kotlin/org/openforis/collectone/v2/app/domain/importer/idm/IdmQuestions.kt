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
package org.openforis.collectone.v2.app.domain.importer.idm

import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.v2.app.domain.model.editor.RelevanceOperator

/**
 * Parses the attributes of a Collect Earth / Open Foris IDM schema into the questions of a Form.
 */
internal object IdmQuestions {
  private val attributeRegex =
    Regex(
      """<(text|number|code|boolean|date|time|coordinate|range|taxon|file)\s+([^>]*?)(?:/>|>([\s\S]*?)</\1>)"""
    )

  private val nameAttrRegex = Regex("""\bname="([^"]+)"""")

  private val listAttrRegex = Regex("""\blist="([^"]+)"""")

  private val multipleAttrRegex = Regex("""\bmultiple="([^"]+)"""")

  private val requiredAttrRegex = Regex("""\brequired="([^"]+)"""")

  private val typeAttrRegex = Regex("""\btype="([^"]+)"""")

  private val relevantAttrRegex = Regex("""\brelevant="([^"]+)"""")

  private val uiHideAttrRegex = Regex("""\bui:hide="([^"]+)"""")

  private val calculatedAttrRegex = Regex("""\bcalculated="([^"]+)"""")

  private val fromCsvAttrRegex = Regex("""\bcollectearth:fromcsv="([^"]+)"""")

  private val keyAttrRegex = Regex("""\bkey="([^"]+)"""")

  private val descriptionRegex = Regex("""<description[^>]*>([^<]+)</description>""")

  private val SYSTEM_PLOT_ATTRIBUTES =
    setOf("actively_saved", "actively_saved_on", "plot_file", "operator")

  internal data class ParsedAttributeCandidate(
    val question: EditorQuestion,
    val rawRelevant: String,
    val isBoolean: Boolean,
    val isSystemOrCsvField: Boolean,
  )

  internal fun parseQuestions(
    schemaBody: String,
    codeLists: Map<String, List<EditorChoice>>,
  ): List<EditorQuestion> {
    val candidates = mutableListOf<ParsedAttributeCandidate>()
    var keyIdx = 1
    attributeRegex.findAll(schemaBody).forEach { match ->
      val tag = match.groupValues[1]
      val attrs = match.groupValues[2]
      val body = match.groupValues[3]
      val name = nameAttrRegex.find(attrs)?.groupValues?.get(1)?.trim().orEmpty()
      if (name.isBlank()) return@forEach

      val relevantExpr = relevantAttrRegex.find(attrs)?.groupValues?.get(1)?.trim().orEmpty()
      val isHidden =
        relevantExpr.equals("false()", ignoreCase = true) ||
          relevantExpr.equals("false", ignoreCase = true) ||
          uiHideAttrRegex.find(attrs)?.groupValues?.get(1)?.trim() == "true" ||
          calculatedAttrRegex.find(attrs)?.groupValues?.get(1)?.trim() == "true"
      if (isHidden) return@forEach

      val isFromCsv = fromCsvAttrRegex.find(attrs)?.groupValues?.get(1)?.trim() == "true"
      val isKey = keyAttrRegex.find(attrs)?.groupValues?.get(1)?.trim() == "true"
      val isSystemOrCsv =
        isFromCsv ||
          name in SYSTEM_PLOT_ATTRIBUTES ||
          (name == "id" && isKey) ||
          (name == "location" && tag == "coordinate")

      val (parsedLabel, labelTranslations) = IdmCodeLists.parseLabels(body)
      val label = parsedLabel.ifBlank { name }
      val hint = descriptionRegex.find(body)?.groupValues?.get(1)?.trim().orEmpty()
      val isRequired = requiredAttrRegex.find(attrs)?.groupValues?.get(1) == "true"
      val key = "cep_${keyIdx++}_$name"

      val question =
        when (tag) {
          "text",
          "time",
          "taxon" ->
            EditorQuestion(
              key = key,
              name = name,
              type = EditorQuestionType.TEXT,
              label = label,
              hint = hint,
              required = isRequired,
              labelTranslations = labelTranslations,
            )
          "number",
          "range" -> {
            val numType = typeAttrRegex.find(attrs)?.groupValues?.get(1).orEmpty()
            EditorQuestion(
              key = key,
              name = name,
              type = EditorQuestionType.NUMBER,
              label = label,
              hint = hint,
              required = isRequired,
              decimalPlaces =
                if (numType.equals("real", ignoreCase = true)) {
                  EditorQuestion.DEFAULT_DECIMAL_PLACES
                } else {
                  0
                },
              labelTranslations = labelTranslations,
            )
          }
          "code" -> {
            val listName = listAttrRegex.find(attrs)?.groupValues?.get(1).orEmpty()
            val isMultiple = multipleAttrRegex.find(attrs)?.groupValues?.get(1) == "true"
            val choices =
              codeLists[listName]
                ?: listOf(
                  EditorChoice(value = "option_1", label = "Option 1", code = "1"),
                  EditorChoice(value = "option_2", label = "Option 2", code = "2"),
                )
            EditorQuestion(
              key = key,
              name = name,
              type =
                if (isMultiple) EditorQuestionType.SELECT_MULTIPLE
                else EditorQuestionType.SELECT_ONE,
              label = label,
              hint = hint,
              required = isRequired,
              choices = choices,
              labelTranslations = labelTranslations,
            )
          }
          "boolean" ->
            EditorQuestion(
              key = key,
              name = name,
              type = EditorQuestionType.SELECT_ONE,
              label = label,
              hint = hint,
              required = isRequired,
              choices =
                listOf(
                  EditorChoice(value = "yes", label = "Yes", code = "yes"),
                  EditorChoice(value = "no", label = "No", code = "no"),
                ),
              labelTranslations = labelTranslations,
            )
          "date" ->
            EditorQuestion(
              key = key,
              name = name,
              type = EditorQuestionType.DATE,
              label = label,
              hint = hint,
              required = isRequired,
              labelTranslations = labelTranslations,
            )
          "coordinate" ->
            EditorQuestion(
              key = key,
              name = name,
              type = EditorQuestionType.LOCATION,
              label = label,
              hint = hint,
              required = isRequired,
              labelTranslations = labelTranslations,
            )
          "file" ->
            EditorQuestion(
              key = key,
              name = name,
              type = EditorQuestionType.PHOTO,
              label = label,
              hint = hint,
              required = isRequired,
              labelTranslations = labelTranslations,
            )
          else -> null
        }

      if (question != null) {
        candidates.add(
          ParsedAttributeCandidate(
            question = question,
            rawRelevant = relevantExpr,
            isBoolean = tag == "boolean",
            isSystemOrCsvField = isSystemOrCsv,
          )
        )
      }
    }

    val activeCandidates = candidates.filterNot { it.isSystemOrCsvField }.ifEmpty { candidates }
    val byName = mutableMapOf<String, ParsedAttributeCandidate>()
    return activeCandidates.map { candidate ->
      val resolvedRelevance = resolveIdmRelevance(candidate.rawRelevant, byName)
      val updated =
        if (resolvedRelevance != null) {
          candidate.question.copy(relevance = resolvedRelevance)
        } else {
          candidate.question
        }
      byName[updated.name] = candidate.copy(question = updated)
      updated
    }
  }

  private fun resolveIdmRelevance(
    rawExpr: String,
    earlierByName: Map<String, ParsedAttributeCandidate>,
  ): EditorRelevance? {
    val expr = rawExpr.trim()
    if (expr.isEmpty()) return null

    // Handle `not(field_name)`
    val notMatch = Regex("""^not\(\s*([A-Za-z_][A-Za-z0-9_]*)\s*\)$""").matchEntire(expr)
    if (notMatch != null) {
      val src = earlierByName[notMatch.groupValues[1]] ?: return null
      return if (src.isBoolean) {
        EditorRelevance(
          sourceQuestionKey = src.question.key,
          operator = RelevanceOperator.EQUALS,
          value = "no",
        )
      } else {
        null
      }
    }

    // Handle `field_name = 'val'` or `field_name != 'val'`
    val cmpMatch = Regex("""^([A-Za-z_][A-Za-z0-9_]*)\s*(!=|=)\s*(.+)$""").matchEntire(expr)
    if (cmpMatch != null) {
      val src = earlierByName[cmpMatch.groupValues[1]] ?: return null
      val opToken = cmpMatch.groupValues[2]
      val rawLiteral = cmpMatch.groupValues[3].trim().removeSurrounding("'").removeSurrounding("\"")
      val literal =
        when (rawLiteral.lowercase()) {
          "true()",
          "true",
          "1" -> if (src.isBoolean) "yes" else rawLiteral
          "false()",
          "false",
          "0" -> if (src.isBoolean) "no" else rawLiteral
          else -> rawLiteral
        }
      val operator = if (opToken == "!=") RelevanceOperator.NOT_EQUALS else RelevanceOperator.EQUALS
      return EditorRelevance(
        sourceQuestionKey = src.question.key,
        operator = operator,
        value = literal,
      )
    }

    // Handle bare identifier `forest_loss`
    val identMatch = Regex("""^([A-Za-z_][A-Za-z0-9_]*)$""").matchEntire(expr)
    if (identMatch != null) {
      val src = earlierByName[identMatch.groupValues[1]] ?: return null
      return if (src.isBoolean) {
        EditorRelevance(
          sourceQuestionKey = src.question.key,
          operator = RelevanceOperator.EQUALS,
          value = "yes",
        )
      } else {
        EditorRelevance(
          sourceQuestionKey = src.question.key,
          operator = RelevanceOperator.IS_ANSWERED,
        )
      }
    }
    return null
  }
}
