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
package org.openforis.collectone.v2.app.domain.model.library

import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType

/** How dashboards roll up answers to a [LibraryConcept]. */
enum class ConceptAggregation {
  COUNT_DISTINCT_FEATURES,
  COUNT_BY_CODE,
  SUM,
  MEAN,
  SHARE_BY_CODE,
  NONE,
}

/** What may leave the owning organization and what is suppressed publicly. */
enum class PrivacyClass {
  AGGREGATE_PUBLIC,
  ORG_ONLY,
  SENSITIVE,
}

/**
 * Suggested answer type of a [LibraryConcept] (`ConceptDef.data_type`), with the Form editor
 * question types it can be linked to.
 */
enum class ConceptDataType(val compatibleQuestionTypes: Set<EditorQuestionType>) {
  TEXT(setOf(EditorQuestionType.TEXT, EditorQuestionType.LONG_TEXT)),
  INTEGER(setOf(EditorQuestionType.NUMBER)),
  /** Whole-number answers are valid decimals, so number questions can link to decimal concepts. */
  DECIMAL(setOf(EditorQuestionType.NUMBER)),
  DATE(setOf(EditorQuestionType.DATE)),
  SELECT_ONE(setOf(EditorQuestionType.SELECT_ONE)),
  SELECT_MULTIPLE(setOf(EditorQuestionType.SELECT_MULTIPLE)),
  POINT(setOf(EditorQuestionType.LOCATION)),
  LINE(setOf(EditorQuestionType.LINE)),
  POLYGON(setOf(EditorQuestionType.POLYGON)),
  MEDIA(setOf(EditorQuestionType.PHOTO, EditorQuestionType.VIDEO, EditorQuestionType.AUDIO));

  /** Whether a question of [type] can be linked to a concept of this data type. */
  fun isCompatibleWith(type: EditorQuestionType): Boolean = type in compatibleQuestionTypes

  /**
   * Whether [question] can be linked to a concept of this data type; for [INTEGER], requires a
   * [EditorQuestionType.NUMBER] question with `0` decimal places.
   */
  fun isCompatibleWith(question: EditorQuestion): Boolean =
    when (this) {
      INTEGER -> question.type == EditorQuestionType.NUMBER && question.decimalPlaces <= 0
      else -> isCompatibleWith(question.type)
    }

  /** Whether concepts of this type carry a code list. */
  val hasCodeList: Boolean
    get() = this == SELECT_ONE || this == SELECT_MULTIPLE
}

/**
 * A link from a form question or entity property to a [LibraryConcept]
 * (`openforis.collectone.v1.library.ConceptRef`): the concept ID and the version it was linked
 * against.
 */
data class ConceptLink(val conceptId: String, val version: Int = 1) {
  /**
   * The `collectone:concept` attribute value, `<conceptId>@<version>` (e.g. `eudr.commodity@1`).
   */
  val encoded: String
    get() = "$conceptId@$version"

  companion object {
    /** A link to [concept]'s current version. */
    fun to(concept: LibraryConcept): ConceptLink = ConceptLink(concept.id, concept.version)

    /**
     * Parses a `collectone:concept` value (`<conceptId>@<version>`, or a bare ID meaning version
     * 1). Returns `null` for blank values, malformed versions, or IDs with whitespace.
     */
    fun parse(value: String): ConceptLink? {
      val trimmed = value.trim()
      val id = trimmed.substringBefore('@')
      if (id.isEmpty() || id.any { it.isWhitespace() }) return null
      val version =
        if ('@' in trimmed)
          trimmed.substringAfter('@').toIntOrNull()?.takeIf { it > 0 } ?: return null
        else 1
      return ConceptLink(id, version)
    }
  }
}

/** One allowed value of a select [LibraryConcept]. */
data class CodeListItem(
  /** Language-independent value (e.g. `"coffee"`). */
  val code: String,
  val label: LocalizedText,
  /** External identifiers keyed by scheme (e.g. `"hs"` to `"0901"`). */
  val externalIds: Map<String, String> = emptyMap(),
)

/**
 * A concept (dictionary entry): a standard field definition in an organization's library. Mirrors
 * `openforis.collectone.v1.library.ConceptDef`; see `docs/technical/model/library/01-concepts.md`.
 *
 * Global concepts (owned by `"All users"`) use `<vocabulary>.<name>` IDs; organization concepts use
 * `org.<organizationId>.<name>` (see [LibraryIds]).
 */
data class LibraryConcept(
  val id: String,
  val organizationId: String,
  val label: LocalizedText,
  val dataType: ConceptDataType,
  val version: Int = 1,
  val description: LocalizedText = LocalizedText(),
  /** Localized synonyms used by search. */
  val keywords: List<LocalizedText> = emptyList(),
  /** UCUM unit code (e.g. `"ha"`, `"m3"`, `"kg"`), or blank. */
  val unit: String = "",
  val codeList: List<CodeListItem> = emptyList(),
  val aggregation: ConceptAggregation = ConceptAggregation.NONE,
  val privacyClass: PrivacyClass = PrivacyClass.ORG_ONLY,
  /**
   * Goal IDs (e.g. `"deforestation_free_supply_chains"`); suggestions for organization concepts.
   */
  val goals: List<String> = emptyList(),
  val pillar: ImpactPillar? = null,
  /** Source framework references (e.g. regulation URLs). */
  val references: List<String> = emptyList(),
  val status: LibraryStatus = LibraryStatus.DRAFT,
  /** Previous organization concept IDs that now resolve to this (promoted) concept. */
  val aliases: List<String> = emptyList(),
) {
  val isGlobal: Boolean
    get() = LibraryIds.isGlobalId(id)

  val isDeprecated: Boolean
    get() = status == LibraryStatus.DEPRECATED
}
