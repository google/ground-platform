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

import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.message

/** The whole Form being edited. */
data class EditorForm(
  val formId: String,
  val title: String,
  val questions: List<EditorQuestion>,
  /** What a submission does to the survey's Map layers and Data tables. */
  val saveTo: EditorSaveTo = EditorSaveTo(),
  /**
   * Where collectors can open the Form. New Forms start mobile-only; designers turn on **Available
   * on web** in Form settings to offer the Form in the web dashboard too.
   */
  val availability: FormAvailability = FormAvailability.MOBILE,
  /**
   * Custom label shown on buttons that start data collection for this Form. When blank, buttons
   * fall back to [title] via [effectiveCollectDataButtonLabel].
   */
  val collectDataButtonLabel: String = "",
  /** Sections (groups of questions) configured in this form. */
  val sections: List<EditorSection> = emptyList(),
  /**
   * Library template this Form was first populated from, if any
   * (`SurveyDef.form_template_origins`). Internal provenance, not shown to organizers.
   */
  val templateOrigin: TemplateOrigin? = null,
  /**
   * Whether "Open in Google Earth" is enabled for this Form when web data collection is turned on.
   */
  val openInGoogleEarth: Boolean = false,
  /**
   * Questions that have been flagged as deleted. They are omitted from the form's active view
   * controls so collectors no longer see them once synced, while their model schema/bindings and
   * collected dataset values remain intact.
   */
  val deletedQuestions: List<EditorQuestion> = emptyList(),
  /**
   * Translations of [title] by language code. [title] itself is in the survey's default language.
   */
  val titleTranslations: Map<String, String> = emptyMap(),
  /** Translations of [collectDataButtonLabel] by language code. */
  val collectDataButtonLabelTranslations: Map<String, String> = emptyMap(),
) {
  /** All questions known to this Form, both active and soft-deleted. */
  val allQuestions: List<EditorQuestion>
    get() = questions + deletedQuestions

  fun section(sectionId: String): EditorSection? = sections.firstOrNull { it.id == sectionId }

  /** The section [question] belongs to, or `null` when it isn't in one. */
  fun sectionOf(question: EditorQuestion): EditorSection? =
    question.sectionId.takeIf { it.isNotEmpty() }?.let(::section)

  /** Questions in section [sectionId], in Form order. */
  fun questionsIn(sectionId: String): List<EditorQuestion> = questions.filter {
    it.sectionId == sectionId
  }

  /** Index of the first question in section [sectionId], or `-1` when the section is empty. */
  fun firstQuestionIndex(sectionId: String): Int = questions.indexOfFirst {
    it.sectionId == sectionId
  }

  /**
   * Path of [question]'s instance node relative to the primary instance root, e.g. `trees/species`
   * for a question in section `trees` or `species` for one outside every section. Bindings and body
   * controls use this form; the XForms serializer adds the `/data/` root.
   */
  fun relativePath(question: EditorQuestion): String =
    sectionOf(question)?.let { "${it.id}/${question.name}" } ?: question.name

  /** Absolute XPath of [question]'s instance node, e.g. `/data/trees/species`. */
  fun instancePath(question: EditorQuestion): String = "/$INSTANCE_ROOT/${relativePath(question)}"

  /**
   * Whether [question] may be hidden: it has display logic of its own or belongs to a section that
   * has display logic.
   */
  fun isShownConditionally(question: EditorQuestion): Boolean =
    question.isConditional || sectionOf(question)?.isConditional == true

  /**
   * Whether display logic of something in section [contextSectionId] (`""` for outside every
   * section) can refer to [source]. A question inside a repeated section has one answer per entry,
   * so only questions in the same repeated section can refer to it (to the answer in their own
   * entry); anything else would compare against every entry at once.
   */
  fun canReferTo(source: EditorQuestion, contextSectionId: String): Boolean {
    if (source.type == EditorQuestionType.NOTE) return false
    val sourceSection = sectionOf(source) ?: return true
    return !sourceSection.repeatable || sourceSection.id == contextSectionId
  }

  /** Label shown on buttons that start data collection for this Form. */
  val effectiveCollectDataButtonLabel: String
    get() = collectDataButtonLabel.trim().ifEmpty { title }

  /**
   * Language codes present in the non-blank translations of the Form's title or button label, or of
   * any question or choice.
   */
  val translationLanguages: List<String>
    get() =
      (titleTranslations.filterValues { it.isNotBlank() }.keys +
          collectDataButtonLabelTranslations.filterValues { it.isNotBlank() }.keys +
          questions.flatMap { q ->
            q.labelTranslations.filterValues { it.isNotBlank() }.keys +
              q.hintTranslations.filterValues { it.isNotBlank() }.keys +
              q.choices.flatMap { c -> c.labelTranslations.filterValues { it.isNotBlank() }.keys }
          })
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

  fun indexOf(key: String): Int = questions.indexOfFirst { it.key == key }

  fun find(key: String?): EditorQuestion? = questions.firstOrNull { it.key == key }

  /**
   * First geometry (Point, Line, or Polygon) question; its answer becomes a new map feature's
   * geometry.
   */
  val primaryGeometryQuestion: EditorQuestion?
    get() = questions.firstOrNull { it.type.isGeometry }

  /** Whether submissions capture a geometry, i.e. add map features rather than table rows. */
  val hasGeometry: Boolean
    get() = primaryGeometryQuestion != null

  /**
   * The question whose answer is persisted as the ODK entity `label` for map features created or
   * updated by this Form, or `null` when none is marked.
   */
  val labelQuestion: EditorQuestion?
    get() = questions.firstOrNull { it.useAsLabel && it.type.canLabelMapFeature }

  /**
   * This Form with question [key] marked as the map-feature label (clearing any previous one), or
   * with no question marked when [key] is `null` or can't label map features.
   */
  fun withLabelQuestion(key: String?): EditorForm =
    copy(
      questions =
        questions.map { q ->
          val marked = key != null && q.key == key && q.type.canLabelMapFeature
          if (q.useAsLabel == marked) q else q.copy(useAsLabel = marked)
        }
    )

  /**
   * Whether this Form updates existing map features selected on the map (or clicked in a Google
   * Earth KML balloon): [EditorSaveTo.mode] is [SaveToMode.UPDATE], [EditorSaveTo.idSource] is
   * [EntityIdSource.SELECTED_FEATURE], and the resolved [SaveToRules.saveTarget] in [datasets] is a
   * Map layer.
   */
  fun updatesSelectedMapFeature(datasets: List<EditorDataset>): Boolean =
    saveTo.mode == SaveToMode.UPDATE &&
      saveTo.idSource == EntityIdSource.SELECTED_FEATURE &&
      SaveToRules.saveTarget(this, datasets)?.isMapLayer == true

  /**
   * Whether **Open in Google Earth** can be enabled on this Form given the survey's [datasets]: web
   * data collection is enabled and submissions update an existing map feature selected on the map.
   */
  fun canOpenInGoogleEarth(datasets: List<EditorDataset>): Boolean =
    availability.includesWeb && updatesSelectedMapFeature(datasets)

  /**
   * Questions whose field type cannot be displayed in Google Earth map balloons. Only a problem
   * when the Form is available on web and [openInGoogleEarth] is enabled.
   */
  fun googleEarthIncompatibleQuestions(): List<EditorQuestion> =
    if (availability.includesWeb && openInGoogleEarth) {
      questions.filter { it.isGoogleEarthIncompatible }
    } else {
      emptyList()
    }

  /**
   * Whether [type] is compatible with all currently enabled form variants ([availability] and
   * [openInGoogleEarth]) and should be selectable in question-type menus.
   */
  fun isQuestionTypeAvailable(type: EditorQuestionType): Boolean =
    (!availability.includesWeb || type.isSupportedOnWeb) &&
      (!(availability.includesWeb && openInGoogleEarth) || type.isSupportedInGoogleEarth)

  /** Questions before [key] whose answers can drive its display logic. */
  fun eligibleRelevanceSources(key: String): List<EditorQuestion> {
    val index = indexOf(key)
    if (index <= 0) return emptyList()
    val sectionId = questions[index].sectionId
    return questions.subList(0, index).filter { canReferTo(it, sectionId) }
  }

  /**
   * Other questions in this Form that [key] can compare its answer against in a cross-field
   * validation rule: compatible type family and reachable per [canReferTo].
   */
  fun eligibleComparisonTargets(key: String): List<EditorQuestion> {
    val question = find(key) ?: return emptyList()
    if (!ComparisonOperator.supportsType(question.type)) return emptyList()
    return questions.filter { other ->
      other.key != key &&
        ComparisonOperator.areCompatible(question.type, other.type) &&
        canReferTo(other, question.sectionId)
    }
  }

  /**
   * Other [EditorQuestionType.LOCATION] questions in this Form that [key] can measure distance from
   * in a spatial distance validation rule.
   */
  fun eligibleDistanceReferences(key: String): List<EditorQuestion> {
    val question = find(key) ?: return emptyList()
    if (question.type != EditorQuestionType.LOCATION) return emptyList()
    return questions.filter { other ->
      other.key != key &&
        other.type == EditorQuestionType.LOCATION &&
        canReferTo(other, question.sectionId)
    }
  }

  /**
   * Questions whose answers can drive section [sectionId]'s display logic: those asked before the
   * section's first question (every question outside it when the section is still empty), except
   * questions inside repeated sections (see [canReferTo]).
   */
  fun eligibleSectionRelevanceSources(sectionId: String): List<EditorQuestion> {
    val firstIndex = firstQuestionIndex(sectionId)
    val before = if (firstIndex >= 0) questions.subList(0, firstIndex) else questions
    return before.filter { it.sectionId != sectionId && canReferTo(it, contextSectionId = "") }
  }

  /**
   * Questions before [key] that can be its cascading-select parent: choice questions, since a
   * child's choices are filtered by the parent's selected choice values.
   */
  fun eligibleCascadeParents(key: String): List<EditorQuestion> {
    val index = indexOf(key)
    if (index <= 0) return emptyList()
    return questions.subList(0, index).filter { it.type.hasChoices }
  }

  /**
   * The question [question]'s [EditorQuestion.parentQuestionKey] names, by key or (as imported
   * Forms may still hold) data name, whatever its type; `null` when it names none.
   */
  fun cascadeParentRefOf(question: EditorQuestion): EditorQuestion? {
    val ref = question.parentQuestionKey.trim()
    if (ref.isEmpty()) return null
    return questions.firstOrNull { it.key == ref } ?: questions.firstOrNull { it.name == ref }
  }

  /**
   * [question]'s cascading-select parent: the choice question (other than [question]) whose answer
   * filters its choices, or `null` when it has none or the reference is broken (see
   * [FormEditorValidator]).
   */
  fun cascadeParentOf(question: EditorQuestion): EditorQuestion? =
    cascadeParentRefOf(question)?.takeIf { it.type.hasChoices && it.key != question.key }

  /** Questions whose choices are filtered by the answer to the question [key]. */
  fun cascadeChildrenOf(key: String): List<EditorQuestion> {
    val parent = find(key) ?: return emptyList()
    return questions.filter { it.key != key && cascadeParentRefOf(it)?.key == parent.key }
  }

  /**
   * Plain-language sentence for [question]'s display logic, using question labels rather than data
   * names, e.g. `Shown only if "Are shade trees present?" equals Yes.`
   */
  fun relevanceSummary(
    question: EditorQuestion,
    datasets: List<EditorDataset> = emptyList(),
  ): DomainMessage? = relevanceSummary(question.relevance, datasets)

  /**
   * Plain-language sentence for [section]'s display logic, which shows or hides all its questions
   * together, e.g. `Shown only if "Are shade trees present?" equals Yes.`
   */
  fun relevanceSummary(
    section: EditorSection,
    datasets: List<EditorDataset> = emptyList(),
  ): DomainMessage? = relevanceSummary(section.relevance, datasets)

  private fun relevanceSummary(
    relevance: EditorRelevance?,
    datasets: List<EditorDataset>,
  ): DomainMessage? {
    relevance ?: return null
    val source =
      find(relevance.sourceQuestionKey) ?: return DisplayLogicMessage.SOURCE_DELETED.message()
    val title = source.label.ifBlank { source.name }
    if (!relevance.operator.needsValue) {
      return DisplayLogicMessage.SHOWN_IF_ANSWERED.message(title)
    }
    val value =
      source.resolvedChoices(datasets).firstOrNull { it.value == relevance.value }?.label
        ?: relevance.value.ifBlank {
          return null
        }
    return DisplayLogicMessage.SHOWN_IF.message(
      title,
      DomainMessage.Label(relevance.operator),
      value,
    )
  }

  /**
   * Short human description of when [question] is shown, e.g. `if has_shade = yes`: its section's
   * display logic, its own display logic, or both when both apply.
   */
  fun describeRelevance(
    question: EditorQuestion,
    datasets: List<EditorDataset> = emptyList(),
  ): String? {
    val clauses =
      listOfNotNull(
        sectionOf(question)?.relevance?.let { describeRelevanceClause(it, datasets) },
        question.relevance?.let { describeRelevanceClause(it, datasets) },
      )
    return if (clauses.isEmpty()) null else "if ${clauses.joinToString(", ")}"
  }

  /** Short human description of [section]'s display logic, e.g. `if has_shade = yes`. */
  fun describeRelevance(
    section: EditorSection,
    datasets: List<EditorDataset> = emptyList(),
  ): String? = section.relevance?.let { "if ${describeRelevanceClause(it, datasets)}" }

  private fun describeRelevanceClause(
    relevance: EditorRelevance,
    datasets: List<EditorDataset>,
  ): String {
    val source = find(relevance.sourceQuestionKey) ?: return "(missing question)"
    return if (relevance.operator.needsValue) {
      val shownValue =
        source.resolvedChoices(datasets).firstOrNull { it.value == relevance.value }?.label
          ?: relevance.value
      "${source.name} ${relevance.operator.symbol} ${shownValue.ifBlank { "…" }}"
    } else {
      "${source.name} is answered"
    }
  }

  companion object {
    /** Name of the primary instance root element of every Form the editor generates. */
    const val INSTANCE_ROOT = "data"
  }
}
