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

import org.openforis.collectone.app.domain.model.library.ConceptLink
import org.openforis.collectone.core.forms.model.WebHintAttribute

/** One screen (question) in the editor. */
data class EditorQuestion(
  /** Stable editor-only identity; never emitted to XForms. */
  val key: String,
  /** XForms instance node name (`/data/<name>`). */
  val name: String,
  val type: EditorQuestionType,
  val label: String,
  val hint: String = "",
  val required: Boolean = false,
  /**
   * Whether this question's answer is persisted as the ODK entity `label` for map features created
   * or updated by this Form. At most one [EditorQuestionType.canLabelMapFeature] question per Form
   * has this set.
   */
  val useAsLabel: Boolean = false,
  /**
   * Optional condition under which this question is required, exported as the bind `required` XPath
   * expression. When non-null, overrides static [required].
   */
  val requiredCondition: EditorRelevance? = null,
  val choices: List<EditorChoice> = emptyList(),
  /**
   * Dataset ID (`<instance id="…" src="jr://file-csv/….csv">`) supplying dynamic options for a
   * [EditorQuestionType.SELECT_ONE] or [EditorQuestionType.SELECT_MULTIPLE] question, or `null`
   * when the question uses its manual [choices] list.
   */
  val choiceDatasetId: String? = null,
  /** Where this question's choices come from when [EditorQuestionType.hasChoices] is true. */
  val choiceSource: ChoiceSource =
    if (choiceDatasetId != null) ChoiceSource.MAP_LAYER else ChoiceSource.MANUAL,
  /**
   * Whether data collectors may add a new map feature or table row inline while answering this
   * question, using the dataset's creation Form.
   */
  val allowAddEntity: Boolean = false,
  val relevance: EditorRelevance? = null,
  /** Answer validation, exported as the bind `constraint` / `jr:constraintMsg`. */
  val validation: EditorValidation? = null,
  /**
   * Number of decimal places allowed for a [EditorQuestionType.NUMBER] question (`0` means whole
   * numbers / integer; `> 0` means decimal). Ignored for non-numeric question types.
   */
  val decimalPlaces: Int = 0,
  /**
   * How collectors record the answer of a geometry question ([EditorQuestionType.isGeometry]);
   * ignored for other types. Exported as the body `appearance`.
   */
  val capture: GeometryCapture = GeometryCapture.GPS_ONLY,
  /**
   * How collectors provide the answer of a media question ([EditorQuestionType.isMedia]); ignored
   * for other types. Exported as the body `appearance` (`new` for capture only).
   */
  val mediaSource: MediaSource = MediaSource.CAPTURE_OR_UPLOAD,
  /**
   * Dictionary concept this question is linked to, or `null`. Stored in the survey's
   * `form_concept_links` and exported as a `collectone:concept` bind attribute (see
   * `docs/technical/model/library/01-concepts.md`).
   */
  val conceptLink: ConceptLink? = null,
  /** Unmodeled `<bind>` attributes kept for round-trip fidelity. */
  val foreignAttributes: List<EditorForeignAttribute> = emptyList(),
  /** Translations of [label] keyed by language code (excluding the survey's default language). */
  val labelTranslations: Map<String, String> = emptyMap(),
  /** Translations of [hint] keyed by language code (excluding the survey's default language). */
  val hintTranslations: Map<String, String> = emptyMap(),
  /** Key of the parent choice question this question's choices depend on (cascading select). */
  val parentQuestionKey: String = "",
  /** ID of the [EditorSection] this question belongs to, or empty string if not in a section. */
  val sectionId: String = "",
  /**
   * Whether this question has been soft-deleted in the editor. Soft-deleted questions are hidden
   * from active form flows and devices once synced, while their schema bindings and already
   * collected data are preserved.
   */
  val isDeleted: Boolean = false,
) {
  /**
   * Returns the raw label authored for [language], or [label] when [language] is blank or matches
   * [defaultLanguage].
   */
  fun labelIn(language: String, defaultLanguage: String = "default"): String =
    if (isDefaultEditorLanguage(language, defaultLanguage)) {
      label
    } else {
      lookupEditorTranslation(labelTranslations, language).orEmpty()
    }

  /**
   * Returns the label to display in [language], falling back to the default [label] when no
   * translation has been entered yet.
   */
  fun displayLabel(language: String, defaultLanguage: String = "default"): String =
    labelIn(language, defaultLanguage).ifBlank { label }

  /** Returns a copy with the label for [language] set to [value]. */
  fun withLabelIn(language: String, defaultLanguage: String, value: String): EditorQuestion =
    if (isDefaultEditorLanguage(language, defaultLanguage)) {
      copy(label = value)
    } else {
      copy(labelTranslations = updateEditorTranslationMap(labelTranslations, language, value))
    }

  /**
   * Returns the raw hint authored for [language], or [hint] when [language] is blank or matches
   * [defaultLanguage].
   */
  fun hintIn(language: String, defaultLanguage: String = "default"): String =
    if (isDefaultEditorLanguage(language, defaultLanguage)) {
      hint
    } else {
      lookupEditorTranslation(hintTranslations, language).orEmpty()
    }

  /**
   * Returns the hint to display in [language], falling back to the default [hint] when no
   * translation has been entered yet.
   */
  fun displayHint(language: String, defaultLanguage: String = "default"): String =
    hintIn(language, defaultLanguage).ifBlank { hint }

  /**
   * Returns a copy with the hint for [language] set to [value]. Changing the default-language hint
   * removes the question's web hint (`collectone:webHint`, see [WebHintAttribute]): it is a
   * rewording of the hint it was written for, and the editor has no field to update it.
   */
  fun withHintIn(language: String, defaultLanguage: String, value: String): EditorQuestion =
    if (isDefaultEditorLanguage(language, defaultLanguage)) {
      copy(
        hint = value,
        foreignAttributes =
          if (value == hint) {
            foreignAttributes
          } else {
            foreignAttributes.filterNot {
              WebHintAttribute.matches(it.namespaceUri, it.qualifiedName)
            }
          },
      )
    } else {
      copy(hintTranslations = updateEditorTranslationMap(hintTranslations, language, value))
    }

  val isConditional: Boolean
    get() = relevance != null

  /**
   * Whether this is a [EditorQuestionType.NUMBER] question that only allows whole numbers (`0`
   * decimal places).
   */
  val isInteger: Boolean
    get() = type == EditorQuestionType.NUMBER && decimalPlaces <= 0

  /** Whether this is a [EditorQuestionType.NUMBER] question that allows decimal places (`> 0`). */
  val isDecimal: Boolean
    get() = type == EditorQuestionType.NUMBER && decimalPlaces > 0

  companion object {
    /** Maximum number of decimal places configurable in the editor. */
    const val MAX_DECIMAL_PLACES = 9

    /** Default number of decimal places for decimal number questions. */
    const val DEFAULT_DECIMAL_PLACES = MAX_DECIMAL_PLACES
  }

  /**
   * Whether this question pulls its choices from a Map layer or Data table rather than [choices].
   */
  val usesDatasetChoices: Boolean
    get() = !choiceDatasetId.isNullOrBlank()

  /**
   * Effective [ChoiceSource] for this question, inferring [ChoiceSource.MAP_LAYER] vs
   * [ChoiceSource.DATA_TABLE] from [datasets] when [choiceDatasetId] is set, and keeping a dataset
   * [choiceSource] that has no dataset chosen yet.
   */
  fun effectiveChoiceSource(datasets: List<EditorDataset> = emptyList()): ChoiceSource {
    val datasetId = choiceDatasetId
    if (!datasetId.isNullOrBlank()) {
      val dataset = datasets.firstOrNull { it.id == datasetId }
      if (dataset != null) {
        return if (dataset.isMapLayer) ChoiceSource.MAP_LAYER else ChoiceSource.DATA_TABLE
      }
      return if (choiceSource.isDataset) choiceSource else ChoiceSource.MAP_LAYER
    }
    // A Map layer or Data table source with no dataset chosen yet (e.g. none exist, or creating one
    // was cancelled) stays selected so the editor can offer to pick or create one.
    return if (choiceSource.isDataset) choiceSource else ChoiceSource.MANUAL
  }

  /**
   * Effective choices for this question: rows from the linked [EditorDataset] when
   * [choiceDatasetId] is set (falling back to [choices] when the dataset is not in [datasets]), or
   * [choices] when using a manual list.
   */
  fun resolvedChoices(datasets: List<EditorDataset> = emptyList()): List<EditorChoice> {
    val datasetId = choiceDatasetId ?: return choices
    if (datasetId.isBlank()) return emptyList()
    val dataset = datasets.firstOrNull { it.id == datasetId } ?: return choices
    return dataset.rows.map { EditorChoice(value = it.name, label = it.label) }
  }

  /** Whether this question cannot be displayed in Google Earth map balloons. */
  val isGoogleEarthIncompatible: Boolean
    get() = !type.isSupportedInGoogleEarth
}
