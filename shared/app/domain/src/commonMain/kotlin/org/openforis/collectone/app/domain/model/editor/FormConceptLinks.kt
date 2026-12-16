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
import org.openforis.collectone.app.domain.model.library.ConceptDataType
import org.openforis.collectone.app.domain.model.library.ConceptLink
import org.openforis.collectone.app.domain.model.library.LibraryConcept
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.app.domain.validation.EditorIssue
import org.openforis.collectone.core.forms.serialization.COLLECT_ONE_XFORMS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.COLLECT_ONE_XFORMS_PREFIX
import org.openforis.collectone.core.forms.serialization.LEGACY_GROUND_XFORMS_NAMESPACE
import org.openforis.collectone.proto.common.ConceptRef
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.ForeignAttribute
import org.openforis.collectone.proto.survey.FormConceptLinks

/**
 * Links between Form questions and dictionary concepts (see
 * `docs/technical/model/library/01-concepts.md`, "Linking Form Fields"). Two mechanisms carry them:
 * - **Survey-level links (authoritative)**: `SurveyDef.form_concept_links`, keyed by field path
 *   ([FormConceptLinkSync]).
 * - **`collectone:concept` bind attributes (portable)**: generic foreign-attribute preservation in
 *   `FieldBinding.foreign_attributes` ([ConceptLinkAttributes]).
 */
object ConceptLinkAttributes {
  /** Namespace of Collect One's XForms extensions. */
  const val COLLECT_ONE_NAMESPACE: String = COLLECT_ONE_XFORMS_NAMESPACE

  /** Qualified name Collect One writes for concept links. */
  const val CONCEPT_ATTRIBUTE: String = "$COLLECT_ONE_XFORMS_PREFIX:concept"

  /** Qualified name Collect One writes on `<bind>` for soft-deleted questions. */
  const val DELETED_ATTRIBUTE: String = "$COLLECT_ONE_XFORMS_PREFIX:deleted"

  /** Qualified name Collect One writes on `<bind>` to preserve a soft-deleted question's label. */
  const val LABEL_ATTRIBUTE: String = "$COLLECT_ONE_XFORMS_PREFIX:label"

  /** Qualified name Collect One writes on `<bind>` when a question labels map features. */
  const val ENTITY_LABEL_ATTRIBUTE: String = "$COLLECT_ONE_XFORMS_PREFIX:entity-label"

  private const val CONCEPT_LOCAL_NAME = "concept"
  private const val DELETED_LOCAL_NAME = "deleted"
  private const val LABEL_LOCAL_NAME = "label"
  private const val ENTITY_LABEL_LOCAL_NAME = "entity-label"

  /**
   * Whether [namespaceUri] / [qualifiedName] name a `collectone:concept` attribute (any prefix), or
   * a legacy `ground:concept` one in [LEGACY_GROUND_XFORMS_NAMESPACE], which [fromBinding] reads as
   * a link that [bindAttributes] then writes in [COLLECT_ONE_NAMESPACE].
   */
  fun isConceptAttribute(namespaceUri: String, qualifiedName: String): Boolean =
    (namespaceUri == COLLECT_ONE_NAMESPACE || namespaceUri == LEGACY_GROUND_XFORMS_NAMESPACE) &&
      qualifiedName.substringAfter(':') == CONCEPT_LOCAL_NAME

  /** Whether [namespaceUri] / [qualifiedName] name a `collectone:deleted` attribute. */
  fun isDeletedAttribute(namespaceUri: String, qualifiedName: String): Boolean =
    (namespaceUri == COLLECT_ONE_NAMESPACE || namespaceUri == LEGACY_GROUND_XFORMS_NAMESPACE) &&
      qualifiedName.substringAfter(':') == DELETED_LOCAL_NAME

  /** Whether [namespaceUri] / [qualifiedName] name a `collectone:label` attribute. */
  fun isLabelAttribute(namespaceUri: String, qualifiedName: String): Boolean =
    (namespaceUri == COLLECT_ONE_NAMESPACE || namespaceUri == LEGACY_GROUND_XFORMS_NAMESPACE) &&
      qualifiedName.substringAfter(':') == LABEL_LOCAL_NAME

  /** Whether [namespaceUri] / [qualifiedName] name a `collectone:entity-label` attribute. */
  fun isEntityLabelAttribute(namespaceUri: String, qualifiedName: String): Boolean =
    (namespaceUri == COLLECT_ONE_NAMESPACE || namespaceUri == LEGACY_GROUND_XFORMS_NAMESPACE) &&
      qualifiedName.substringAfter(':') == ENTITY_LABEL_LOCAL_NAME

  /** Whether [binding] is flagged with `collectone:entity-label="true"`. */
  fun isEntityLabel(binding: FieldBinding?): Boolean =
    binding?.foreign_attributes.orEmpty().any {
      isEntityLabelAttribute(it.namespace_uri, it.qualified_name) &&
        it.value_.equals("true", ignoreCase = true)
    }

  /** Whether [binding] is flagged with `collectone:deleted="true"`. */
  fun isDeleted(binding: FieldBinding?): Boolean =
    binding?.foreign_attributes.orEmpty().any {
      isDeletedAttribute(it.namespace_uri, it.qualified_name) &&
        it.value_.equals("true", ignoreCase = true)
    }

  /** Preserved label stored in `collectone:label` on a soft-deleted [binding], if any. */
  fun deletedLabel(binding: FieldBinding?): String? =
    binding
      ?.foreign_attributes
      .orEmpty()
      .firstOrNull { isLabelAttribute(it.namespace_uri, it.qualified_name) }
      ?.value_
      ?.takeIf { it.isNotBlank() }

  /**
   * The foreign attributes of [question]'s `<bind>`: its preserved ones, then `collectone:concept`
   * for its [EditorQuestion.conceptLink], and `collectone:deleted` / `collectone:label` when
   * [EditorQuestion.isDeleted] is true. A link replaces any preserved `collectone:concept`.
   */
  fun bindAttributes(question: EditorQuestion): List<ForeignAttribute> {
    val link = question.conceptLink
    val preserved =
      question.foreignAttributes
        .filterNot {
          (link != null && isConceptAttribute(it.namespaceUri, it.qualifiedName)) ||
            isDeletedAttribute(it.namespaceUri, it.qualifiedName) ||
            isLabelAttribute(it.namespaceUri, it.qualifiedName) ||
            isEntityLabelAttribute(it.namespaceUri, it.qualifiedName)
        }
        .map {
          ForeignAttribute(
            namespace_uri = it.namespaceUri,
            qualified_name = it.qualifiedName,
            value_ = it.value,
          )
        }
    return buildList {
      addAll(preserved)
      if (link != null) {
        add(
          ForeignAttribute(
            namespace_uri = COLLECT_ONE_NAMESPACE,
            qualified_name = CONCEPT_ATTRIBUTE,
            value_ = link.encoded,
          )
        )
      }
      if (question.isDeleted) {
        add(
          ForeignAttribute(
            namespace_uri = COLLECT_ONE_NAMESPACE,
            qualified_name = DELETED_ATTRIBUTE,
            value_ = "true",
          )
        )
        if (question.label.isNotBlank()) {
          add(
            ForeignAttribute(
              namespace_uri = COLLECT_ONE_NAMESPACE,
              qualified_name = LABEL_ATTRIBUTE,
              value_ = question.label,
            )
          )
        }
      }
      if (!question.isDeleted && question.useAsLabel && question.type.canLabelMapFeature) {
        add(
          ForeignAttribute(
            namespace_uri = COLLECT_ONE_NAMESPACE,
            qualified_name = ENTITY_LABEL_ATTRIBUTE,
            value_ = "true",
          )
        )
      }
    }
  }

  /**
   * The concept link (from the first well-formed `collectone:concept`) and the other foreign
   * attributes of [binding]. Malformed `collectone:concept` values are kept as foreign attributes.
   */
  fun fromBinding(binding: FieldBinding?): Pair<ConceptLink?, List<EditorForeignAttribute>> {
    var link: ConceptLink? = null
    val others = mutableListOf<EditorForeignAttribute>()
    binding?.foreign_attributes.orEmpty().forEach { attribute ->
      if (
        isDeletedAttribute(attribute.namespace_uri, attribute.qualified_name) ||
          isLabelAttribute(attribute.namespace_uri, attribute.qualified_name) ||
          isEntityLabelAttribute(attribute.namespace_uri, attribute.qualified_name)
      ) {
        return@forEach
      }
      val parsed =
        if (link == null && isConceptAttribute(attribute.namespace_uri, attribute.qualified_name)) {
          ConceptLink.parse(attribute.value_)
        } else {
          null
        }
      if (parsed != null) {
        link = parsed
      } else {
        others +=
          EditorForeignAttribute(
            attribute.namespace_uri,
            attribute.qualified_name,
            attribute.value_,
          )
      }
    }
    return link to others
  }

  /** Concept IDs named by `collectone:concept` attributes kept on [question] (not linked). */
  fun unlinkedConceptIds(question: EditorQuestion): List<String> =
    question.foreignAttributes
      .filter { isConceptAttribute(it.namespaceUri, it.qualifiedName) }
      .map { ConceptLink.parse(it.value)?.conceptId ?: it.value }
}

/** Keeps survey-level links (`SurveyDef.form_concept_links`) and Form questions in sync. */
object FormConceptLinkSync {
  /** Field path of an unsectioned [question] in the survey-level links (`/data/<name>`). */
  fun fieldPath(question: EditorQuestion): String = "/data/${question.name}"

  /**
   * Field path of [question] in [form]'s survey-level links (`/data/<name>` or
   * `/data/<sec>/<name>`).
   */
  fun fieldPath(form: EditorForm, question: EditorQuestion): String = form.instancePath(question)

  /** [form]'s links as `FormConceptLinks`, or `null` when no question is linked. */
  fun toFormConceptLinks(form: EditorForm): FormConceptLinks? {
    val links =
      form.questions
        .mapNotNull { q ->
          q.conceptLink?.let { fieldPath(form, q) to ConceptRef(it.conceptId, it.version) }
        }
        .toMap()
    return if (links.isEmpty()) null
    else FormConceptLinks(form_id = form.formId, field_concepts = links)
  }

  /** Survey-level links of every Form in [forms] that has any. */
  fun toFormConceptLinks(forms: List<EditorForm>): List<FormConceptLinks> =
    forms.mapNotNull(::toFormConceptLinks)

  /**
   * [form] with its question links set from the authoritative survey-level [links] (matched by
   * field path, falling back to `/data/<name>`). Without [links] the form is returned unchanged.
   */
  fun applyLinks(form: EditorForm, links: FormConceptLinks?): EditorForm {
    if (links == null) return form
    return form.copy(
      questions =
        form.questions.map { q ->
          val ref = links.field_concepts[fieldPath(form, q)] ?: links.field_concepts[fieldPath(q)]
          q.copy(conceptLink = ref?.let { ConceptLink(it.concept_id, it.version.coerceAtLeast(1)) })
        }
    )
  }

  /**
   * [form] after an import: links whose concept [isKnown] (in the survey's resolved library) are
   * kept; the others go back to `collectone:concept` foreign attributes, which the validator
   * reports.
   */
  fun reconcileImported(form: EditorForm, isKnown: (conceptId: String) -> Boolean): EditorForm =
    form.copy(
      questions =
        form.questions.map { q ->
          val link = q.conceptLink
          if (link == null || isKnown(link.conceptId)) {
            q
          } else {
            q.copy(
              conceptLink = null,
              foreignAttributes =
                q.foreignAttributes +
                  EditorForeignAttribute(
                    ConceptLinkAttributes.COLLECT_ONE_NAMESPACE,
                    ConceptLinkAttributes.CONCEPT_ATTRIBUTE,
                    link.encoded,
                  ),
            )
          }
        }
    )
}

/**
 * Warnings (never blocking) about a Form's concept links, against the survey's resolved library
 * ([lookup] returns the concept for an ID, or `null` when it isn't in the library).
 */
object ConceptLinkValidator {
  fun validate(
    form: EditorForm,
    lookup: (conceptId: String) -> LibraryConcept?,
  ): List<EditorIssue> {
    val linkCounts =
      form.questions.mapNotNull { it.conceptLink?.conceptId }.groupingBy { it }.eachCount()
    return form.questions.flatMap { question ->
      validateQuestion(question, linkCounts, lookup)
    }
  }

  private fun validateQuestion(
    question: EditorQuestion,
    linkCounts: Map<String, Int>,
    lookup: (conceptId: String) -> LibraryConcept?,
  ): List<EditorIssue> = buildList {
    ConceptLinkAttributes.unlinkedConceptIds(question).forEach { id ->
      add(warning(question, EditorIssueMessage.CONCEPT_NOT_IN_DICTIONARY.message(id)))
    }
    val link = question.conceptLink ?: return@buildList
    val concept = lookup(link.conceptId)
    if (concept == null) {
      add(warning(question, EditorIssueMessage.CONCEPT_NOT_IN_DICTIONARY.message(link.conceptId)))
      return@buildList
    }
    addAll(validateLinkedConcept(question, concept, linkCounts[link.conceptId] ?: 0))
  }

  private fun validateLinkedConcept(
    question: EditorQuestion,
    concept: LibraryConcept,
    linkCount: Int,
  ): List<EditorIssue> = buildList {
    val label = concept.label.text
    if (!concept.dataType.isCompatibleWith(question)) {
      val isDecimal = question.type == EditorQuestionType.NUMBER && question.decimalPlaces > 0
      val actualType: Enum<*> = if (isDecimal) ConceptDataType.DECIMAL else question.type
      add(
        warning(
          question,
          EditorIssueMessage.CONCEPT_TYPE_MISMATCH.message(
            label,
            DomainMessage.Lowercase(DomainMessage.Label(concept.dataType)),
            DomainMessage.Lowercase(DomainMessage.Label(actualType)),
          ),
        )
      )
    }
    if (concept.isDeprecated) {
      add(warning(question, EditorIssueMessage.CONCEPT_DEPRECATED.message(label)))
    }
    if (linkCount > 1) {
      add(warning(question, EditorIssueMessage.CONCEPT_LINKED_TWICE.message(label)))
    }
    unmappedChoiceWarning(question, concept, label)?.let(::add)
  }

  private fun unmappedChoiceWarning(
    question: EditorQuestion,
    concept: LibraryConcept,
    label: String,
  ): EditorIssue? {
    if (!question.type.hasChoices || question.usesDatasetChoices || concept.codeList.isEmpty()) {
      return null
    }
    val codes = concept.codeList.map { it.code }.toSet()
    val unmapped = question.choices.filter { it.code == null || it.code !in codes }
    if (unmapped.isEmpty()) return null
    val unmappedLabels = unmapped.joinToString { it.label.ifBlank { it.value } }
    return warning(
      question,
      EditorIssueCountedMessage.CONCEPT_UNMAPPED_CHOICES.message(
        unmapped.size,
        unmapped.size,
        label,
        unmappedLabels,
      ),
    )
  }

  private fun warning(question: EditorQuestion, message: DomainMessage) =
    EditorIssue(question.key, message, isWarning = true)
}
