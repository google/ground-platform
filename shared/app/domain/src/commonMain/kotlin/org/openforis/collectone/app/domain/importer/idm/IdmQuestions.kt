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
package org.openforis.collectone.app.domain.importer.idm

import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator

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
    var keyIdx = 1
    val candidates =
      attributeRegex
        .findAll(schemaBody)
        .mapNotNull { match ->
          parseAttributeCandidate(
            tag = match.groupValues[1],
            attrs = match.groupValues[2],
            body = match.groupValues[3],
            codeLists = codeLists,
            nextKey = { name -> "cep_${keyIdx++}_$name" },
          )
        }
        .toList()

    val activeCandidates = candidates.filterNot { it.isSystemOrCsvField }.ifEmpty { candidates }
    val byName = mutableMapOf<String, ParsedAttributeCandidate>()
    return activeCandidates.map { candidate ->
      val resolvedRelevance = resolveIdmRelevance(candidate.rawRelevant, byName)
      val updated =
        resolvedRelevance?.let { candidate.question.copy(relevance = it) } ?: candidate.question
      byName[updated.name] = candidate.copy(question = updated)
      updated
    }
  }

  private fun parseAttributeCandidate(
    tag: String,
    attrs: String,
    body: String,
    codeLists: Map<String, List<EditorChoice>>,
    nextKey: (String) -> String,
  ): ParsedAttributeCandidate? {
    val name = nameAttrRegex.find(attrs)?.groupValues?.get(1)?.trim().orEmpty()
    val relevantExpr = relevantAttrRegex.find(attrs)?.groupValues?.get(1)?.trim().orEmpty()
    if (name.isBlank() || isHiddenAttribute(attrs, relevantExpr)) return null

    val isSystemOrCsv = isSystemOrCsvAttribute(name, tag, attrs)
    val (parsedLabel, labelTranslations) = IdmCodeLists.parseLabels(body)
    val base =
      EditorQuestion(
        key = nextKey(name),
        name = name,
        type = EditorQuestionType.TEXT,
        label = parsedLabel.ifBlank { name },
        hint = descriptionRegex.find(body)?.groupValues?.get(1)?.trim().orEmpty(),
        required = requiredAttrRegex.find(attrs)?.groupValues?.get(1) == "true",
        labelTranslations = labelTranslations,
      )
    val question = buildEditorQuestion(tag, attrs, base, codeLists) ?: return null
    return ParsedAttributeCandidate(
      question = question,
      rawRelevant = relevantExpr,
      isBoolean = tag == "boolean",
      isSystemOrCsvField = isSystemOrCsv,
    )
  }

  private fun isHiddenAttribute(attrs: String, relevantExpr: String): Boolean =
    relevantExpr.equals("false()", ignoreCase = true) ||
      relevantExpr.equals("false", ignoreCase = true) ||
      uiHideAttrRegex.find(attrs)?.groupValues?.get(1)?.trim() == "true" ||
      calculatedAttrRegex.find(attrs)?.groupValues?.get(1)?.trim() == "true"

  private fun isSystemOrCsvAttribute(name: String, tag: String, attrs: String): Boolean {
    val isFromCsv = fromCsvAttrRegex.find(attrs)?.groupValues?.get(1)?.trim() == "true"
    val isKey = keyAttrRegex.find(attrs)?.groupValues?.get(1)?.trim() == "true"
    return isFromCsv ||
      name in SYSTEM_PLOT_ATTRIBUTES ||
      (name == "id" && isKey) ||
      (name == "location" && tag == "coordinate")
  }

  private fun buildEditorQuestion(
    tag: String,
    attrs: String,
    base: EditorQuestion,
    codeLists: Map<String, List<EditorChoice>>,
  ): EditorQuestion? =
    when (tag) {
      "text",
      "time",
      "taxon" -> base
      "number",
      "range" -> {
        val isReal =
          typeAttrRegex.find(attrs)?.groupValues?.get(1).equals("real", ignoreCase = true)
        base.copy(
          type = EditorQuestionType.NUMBER,
          decimalPlaces = if (isReal) EditorQuestion.DEFAULT_DECIMAL_PLACES else 0,
        )
      }
      "code" -> buildCodeQuestion(base, attrs, codeLists)
      "boolean" ->
        base.copy(
          type = EditorQuestionType.SELECT_ONE,
          choices =
            listOf(
              EditorChoice(value = "yes", label = "Yes", code = "yes"),
              EditorChoice(value = "no", label = "No", code = "no"),
            ),
        )
      "date" -> base.copy(type = EditorQuestionType.DATE)
      "coordinate" -> base.copy(type = EditorQuestionType.LOCATION)
      "file" -> base.copy(type = EditorQuestionType.PHOTO)
      else -> null
    }

  private fun buildCodeQuestion(
    base: EditorQuestion,
    attrs: String,
    codeLists: Map<String, List<EditorChoice>>,
  ): EditorQuestion {
    val listName = listAttrRegex.find(attrs)?.groupValues?.get(1).orEmpty()
    val isMultiple = multipleAttrRegex.find(attrs)?.groupValues?.get(1) == "true"
    val choices =
      codeLists[listName]
        ?: listOf(
          EditorChoice(value = "option_1", label = "Option 1", code = "1"),
          EditorChoice(value = "option_2", label = "Option 2", code = "2"),
        )
    return base.copy(
      type = if (isMultiple) EditorQuestionType.SELECT_MULTIPLE else EditorQuestionType.SELECT_ONE,
      choices = choices,
    )
  }

  private fun resolveIdmRelevance(
    rawExpr: String,
    earlierByName: Map<String, ParsedAttributeCandidate>,
  ): EditorRelevance? {
    val expr = rawExpr.trim()
    if (expr.isEmpty()) return null
    return resolveNotRelevance(expr, earlierByName)
      ?: resolveComparisonRelevance(expr, earlierByName)
      ?: resolveIdentifierRelevance(expr, earlierByName)
  }

  private fun resolveNotRelevance(
    expr: String,
    earlierByName: Map<String, ParsedAttributeCandidate>,
  ): EditorRelevance? {
    val match = NOT_EXPR_REGEX.matchEntire(expr) ?: return null
    val src = earlierByName[match.groupValues[1]]?.takeIf { it.isBoolean } ?: return null
    return EditorRelevance(
      sourceQuestionKey = src.question.key,
      operator = RelevanceOperator.EQUALS,
      value = "no",
    )
  }

  private fun resolveComparisonRelevance(
    expr: String,
    earlierByName: Map<String, ParsedAttributeCandidate>,
  ): EditorRelevance? {
    val match = CMP_EXPR_REGEX.matchEntire(expr) ?: return null
    val src = earlierByName[match.groupValues[1]] ?: return null
    val opToken = match.groupValues[2]
    val rawLiteral = match.groupValues[3].trim().removeSurrounding("'").removeSurrounding("\"")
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

  private fun resolveIdentifierRelevance(
    expr: String,
    earlierByName: Map<String, ParsedAttributeCandidate>,
  ): EditorRelevance? {
    val match = IDENT_EXPR_REGEX.matchEntire(expr) ?: return null
    val src = earlierByName[match.groupValues[1]] ?: return null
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

  private val NOT_EXPR_REGEX = Regex("""^not\(\s*([A-Za-z_][A-Za-z0-9_]*)\s*\)$""")
  private val CMP_EXPR_REGEX = Regex("""^([A-Za-z_][A-Za-z0-9_]*)\s*(!=|=)\s*(.+)$""")
  private val IDENT_EXPR_REGEX = Regex("""^([A-Za-z_][A-Za-z0-9_]*)$""")
}
