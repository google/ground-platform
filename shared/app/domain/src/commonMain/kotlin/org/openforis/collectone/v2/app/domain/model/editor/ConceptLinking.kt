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
package org.openforis.collectone.v2.app.domain.model.editor

import org.openforis.collectone.v2.app.domain.model.editor.structure.defaultChoices
import org.openforis.collectone.v2.app.domain.model.editor.structure.uniqueName
import org.openforis.collectone.v2.app.domain.model.library.ConceptDataType
import org.openforis.collectone.v2.app.domain.model.library.ConceptLink
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.library.LibraryIds
import org.openforis.collectone.v2.app.domain.model.library.LibraryText
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator

/**
 * Linking a question to a concept: matching question types, the question's "default state" (which
 * decides whether linking also fills in its settings), and mapping choices to code-list values.
 */
object ConceptLinking {
  /** Question type created for a concept of [type]. */
  fun questionTypeFor(type: ConceptDataType): EditorQuestionType =
    when (type) {
      ConceptDataType.TEXT -> EditorQuestionType.TEXT
      ConceptDataType.INTEGER,
      ConceptDataType.DECIMAL -> EditorQuestionType.NUMBER
      ConceptDataType.DATE -> EditorQuestionType.DATE
      ConceptDataType.SELECT_ONE -> EditorQuestionType.SELECT_ONE
      ConceptDataType.SELECT_MULTIPLE -> EditorQuestionType.SELECT_MULTIPLE
      ConceptDataType.POINT -> EditorQuestionType.LOCATION
      ConceptDataType.LINE -> EditorQuestionType.LINE
      ConceptDataType.POLYGON -> EditorQuestionType.POLYGON
      ConceptDataType.MEDIA -> EditorQuestionType.PHOTO
    }

  /** Concept type matching a question of [type], or `null` for notes. */
  fun conceptTypeFor(type: EditorQuestionType, decimalPlaces: Int = 0): ConceptDataType? =
    when (type) {
      EditorQuestionType.NUMBER ->
        if (decimalPlaces > 0) ConceptDataType.DECIMAL else ConceptDataType.INTEGER
      else ->
        ConceptDataType.entries.firstOrNull { questionTypeFor(it) == type }
          ?: ConceptDataType.entries.firstOrNull { it.isCompatibleWith(type) }
    }

  private val DEFAULT_CHOICE_VALUES = listOf("option_1", "option_2")

  /**
   * Whether [question] is still as the editor created it (apart from its label, which is being
   * typed): default name, no hint, not required, default or no choices, no validation, display
   * logic, or link. Linking a concept to a question in this state also sets its settings.
   */
  fun isDefaultState(question: EditorQuestion): Boolean {
    val allowedPrefixes =
      if (question.type == EditorQuestionType.NUMBER) {
        setOf(question.type.defaultNamePrefix, "count", "amount")
      } else {
        setOf(question.type.defaultNamePrefix)
      }
    val defaultName = allowedPrefixes.any { prefix ->
      Regex("^${Regex.escape(prefix)}(_\\d+)?$").matches(question.name)
    }
    val defaultChoices =
      question.choices.isEmpty() ||
        (question.choices.map { it.value } == DEFAULT_CHOICE_VALUES &&
          question.choices.all { it.colorHex == null && it.image == null && it.code == null })
    return defaultName &&
      question.hint.isBlank() &&
      !question.required &&
      defaultChoices &&
      !question.usesDatasetChoices &&
      question.validation == null &&
      question.relevance == null &&
      question.conceptLink == null
  }

  /**
   * [question] linked to [concept]. When it's in its [isDefaultState], linking also sets its type
   * (unless already compatible), name (from the concept ID, unique among [takenNames]), choices
   * (the code list, labeled in [language]), unit hint, and a `≥ 0` minimum for numbers. The label
   * is kept either way; manual choices of a customized select question get codes where they match.
   */
  fun link(
    question: EditorQuestion,
    concept: LibraryConcept,
    takenNames: Set<String>,
    language: String,
    supportedLanguages: List<String> = emptyList(),
  ): EditorQuestion {
    val linked = question.copy(conceptLink = ConceptLink.to(concept))
    if (!isDefaultState(question)) {
      return linked.copy(choices = withCodes(linked.choices, concept))
    }
    val type =
      if (concept.dataType.isCompatibleWith(question.type)) question.type
      else questionTypeFor(concept.dataType)
    val decimalPlaces =
      when (concept.dataType) {
        ConceptDataType.DECIMAL ->
          if (question.decimalPlaces > 0) question.decimalPlaces
          else EditorQuestion.DEFAULT_DECIMAL_PLACES
        ConceptDataType.INTEGER -> 0
        else -> question.decimalPlaces
      }
    val name = uniqueName(LibraryIds.nameOf(concept.id), takenNames - question.name)
    val otherLanguages =
      supportedLanguages
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals(language, ignoreCase = true) }
        .distinct()
    val choices =
      if (type.hasChoices) {
        concept.codeList.map { item ->
          val translations =
            otherLanguages
              .mapNotNull { lang ->
                val raw =
                  item.label.values[lang]
                    ?: item.label.values[lang.substringBefore('-').substringBefore('_').lowercase()]
                raw?.takeIf { it.isNotBlank() }?.let { lang to it }
              }
              .toMap()
          EditorChoice(
            value = item.code,
            label = item.label.get(language),
            code = item.code,
            labelTranslations = translations,
          )
        }
      } else {
        emptyList()
      }
    val validation =
      if (type.isNumeric && concept.dataType != ConceptDataType.TEXT) EditorValidation(min = "0")
      else null
    return linked.copy(
      type = type,
      decimalPlaces = decimalPlaces,
      name = if (FormEditorValidator.isValidName(name)) name else question.name,
      choices = choices.ifEmpty { if (type.hasChoices) question.choices else emptyList() },
      hint = unitHint(concept.unit),
      validation = validation,
      capture = if (type.isGeometry) GeometryCapture.GPS_OR_MAP else question.capture,
    )
  }

  /** Hint naming the concept's unit (`"Unit: ha"`), or blank. */
  fun unitHint(unit: String): String =
    unitLabel(unit).takeIf { it.isNotEmpty() }?.let { "Unit: $it" }.orEmpty()

  /** Display form of a UCUM unit code (`har` → `ha`, `m3` → `m³`). */
  fun unitLabel(unit: String): String =
    when (unit) {
      "har" -> "ha"
      "m3" -> "m³"
      "m2" -> "m²"
      else -> unit
    }

  /**
   * [choices] with a code added to each unmapped choice whose value, code, or label (in any
   * language) matches a code-list value of [concept]. Existing codes are kept.
   */
  fun withCodes(choices: List<EditorChoice>, concept: LibraryConcept): List<EditorChoice> {
    if (concept.codeList.isEmpty()) return choices
    return choices.map { choice ->
      if (choice.code != null) choice else choice.copy(code = matchingCode(choice, concept))
    }
  }

  /** Code-list value of [concept] that [choice] matches by value or label, or `null`. */
  fun matchingCode(choice: EditorChoice, concept: LibraryConcept): String? {
    val value = LibraryText.fold(choice.value)
    val label = LibraryText.fold(choice.label)
    return concept.codeList
      .firstOrNull { item ->
        LibraryText.fold(item.code) == value ||
          LibraryText.fold(item.code) == label ||
          item.label.values.values.any { LibraryText.fold(it) == label }
      }
      ?.code
  }

  /** [question] without its concept link, and its choices without their code-list values. */
  fun unlink(question: EditorQuestion): EditorQuestion =
    question.copy(conceptLink = null, choices = question.choices.map { it.copy(code = null) })

  /**
   * [form] with the questions of [links] (question key to concept) linked as by [link], one after
   * the other, so each link sees the names the links before it gave. Keys of no question are
   * skipped.
   */
  fun linkAll(
    form: EditorForm,
    links: List<Pair<String, LibraryConcept>>,
    language: String,
    supportedLanguages: List<String> = emptyList(),
  ): EditorForm {
    var questions = form.questions
    for ((key, concept) in links) {
      val takenNames = questions.map { it.name }.toSet()
      questions = questions.map { q ->
        if (q.key == key) link(q, concept, takenNames, language, supportedLanguages) else q
      }
    }
    return form.copy(questions = questions)
  }

  /**
   * [question] linked to [concept], a concept that was made from it: its choices take the concept's
   * code-list values in order (a choice past the end of the list gets none), and stay as they are
   * when the concept has no code list.
   */
  fun linkToConceptMadeFrom(question: EditorQuestion, concept: LibraryConcept): EditorQuestion =
    question.copy(
      conceptLink = ConceptLink.to(concept),
      choices =
        if (concept.codeList.isEmpty()) {
          question.choices
        } else {
          question.choices.mapIndexed { i, c -> c.copy(code = concept.codeList.getOrNull(i)?.code) }
        },
    )

  private fun uniqueName(base: String, taken: Set<String>): String {
    if (base !in taken) return base
    var n = 2
    while ("${base}_$n" in taken) n++
    return "${base}_$n"
  }
}
