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
package org.openforis.collectone.v2.app.domain.exporter.xforms

import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.ModelDef
import openforis.collectone.v1.forms.PrimaryInstance
import openforis.collectone.v1.forms.RecordSchema
import openforis.collectone.v1.forms.ViewDef
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.v2.app.domain.model.editor.EditorSection
import org.openforis.collectone.v2.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.v2.app.domain.model.editor.isDefaultEditorLanguage
import org.openforis.collectone.v2.app.domain.model.editor.xpathStringLiteral
import org.openforis.collectone.v2.core.forms.media.ChoiceImages
import org.openforis.collectone.v2.core.forms.model.FormDefinition
import org.openforis.collectone.v2.core.forms.serialization.XFormsXmlSerializer

/** Generates ODK-compatible XForms XML from an [EditorForm]. */
object EditorXFormsGenerator {
  /**
   * Returns the XPath `relevant` expression for [relevance], or `null` if always shown.
   *
   * The source question must come before [targetQuestionIndex]. Display logic evaluated inside
   * section [contextSectionId] that refers to a question of the same repeated section refers to it
   * relatively (`../name`), so each entry tests the answer given in that entry: the bind's context
   * node is the node it binds (W3C XForms 1.0 section 7.2), and this is what pyxform writes for
   * `${name}` inside a repeat. Every other source is referred to by its absolute instance path.
   */
  fun relevantExpression(
    form: EditorForm,
    relevance: EditorRelevance?,
    targetQuestionIndex: Int = Int.MAX_VALUE,
    contextSectionId: String = "",
  ): String? {
    if (relevance == null) return null
    val sourceIndex = form.indexOf(relevance.sourceQuestionKey)
    if (sourceIndex < 0 || sourceIndex >= targetQuestionIndex) return null
    val source = form.questions[sourceIndex]
    val sourceSection = form.sectionOf(source)
    val ref =
      if (sourceSection?.repeatable == true && sourceSection.id == contextSectionId) {
        "../${source.name}"
      } else {
        form.instancePath(source)
      }
    val literal =
      if (source.type.isNumeric && relevance.value.toDoubleOrNull() != null) {
        relevance.value.trim()
      } else {
        xpathStringLiteral(relevance.value)
      }
    return when (relevance.operator) {
      RelevanceOperator.EQUALS -> "$ref = $literal"
      RelevanceOperator.NOT_EQUALS -> "$ref != $literal"
      RelevanceOperator.GREATER_THAN -> "$ref > $literal"
      RelevanceOperator.LESS_THAN -> "$ref < $literal"
      RelevanceOperator.INCLUDES -> "selected($ref, $literal)"
      RelevanceOperator.IS_ANSWERED -> "string-length($ref) > 0"
    }
  }

  /** Returns the XPath `relevant` expression for [question], or `null` if always shown. */
  fun relevantExpression(form: EditorForm, question: EditorQuestion): String? =
    relevantExpression(form, question.relevance, form.indexOf(question.key), question.sectionId)

  /**
   * Returns the XPath `required` expression for [question]: empty when optional or read-only,
   * `"true()"` when unconditionally required, or the compiled [EditorQuestion.requiredCondition]
   * expression when conditionally required.
   */
  fun requiredExpression(form: EditorForm, question: EditorQuestion): String {
    if (question.type.isReadOnly) return ""
    val cond = question.requiredCondition
    if (cond != null) {
      return relevantExpression(form, cond, form.indexOf(question.key), question.sectionId)
        .orEmpty()
    }
    return if (question.required) "true()" else ""
  }

  /**
   * Returns the XPath `relevant` expression of [section]'s group node, which shows or hides all its
   * questions together, or `null` if always shown. Its source must come before the section's first
   * question and can't be inside the section.
   */
  fun relevantExpression(form: EditorForm, section: EditorSection): String? {
    val relevance = section.relevance ?: return null
    if (form.find(relevance.sourceQuestionKey)?.sectionId == section.id) return null
    val firstIndex = form.firstQuestionIndex(section.id)
    return relevantExpression(
      form,
      relevance,
      targetQuestionIndex = if (firstIndex >= 0) firstIndex else Int.MAX_VALUE,
    )
  }

  /** Media file name referenced by [choice]'s image, unique within the Form. */
  fun choiceImageFileName(question: EditorQuestion, choice: EditorChoice): String? =
    choice.image?.let { "${question.name}-${choice.value}.${it.fileExtension}" }

  /** Element name of the extra choices column carrying [EditorChoice.colorHex]. */
  const val CHOICE_COLOR_COLUMN = "color"

  /**
   * Element name of the extra choices column carrying an inline [EditorChoice.image] data URI
   * (`data:<mimeType>;base64,<base64>`) when the image is not one of [ChoiceImages]'s built-in
   * icons, so exported XForms XML and [FormDef]s remain self-contained without a mutable
   * process-wide registry.
   */
  const val CHOICE_IMAGE_COLUMN = "collectone_image"

  /**
   * Element name of the extra choices column carrying [EditorChoice.code] (an underscore rather
   * than a colon, because extra choice columns become XML element names).
   */
  const val CHOICE_CODE_COLUMN = "collectone_code"

  /**
   * [CHOICE_CODE_COLUMN] as Ground, the platform Collect One replaces, named it. Imports still read
   * it when [CHOICE_CODE_COLUMN] is absent; exports never write it.
   */
  const val LEGACY_CHOICE_CODE_COLUMN = "ground_code"

  /**
   * Body `appearance` token indicating that data collectors can add a new map feature or table row
   * inline while selecting from a dataset-backed choice list.
   */
  const val ADD_ENTITY_APPEARANCE = "add-entity"

  /**
   * Whether [question]'s choices are exported as an internal secondary instance plus `itemset`
   * rather than inline `<item>`s: needed as soon as any choice carries extra columns (color, code)
   * or media (image) when the choices are defined manually on the question.
   */
  fun usesChoiceInstance(question: EditorQuestion): Boolean =
    question.type.hasChoices &&
      !question.usesDatasetChoices &&
      (question.parentQuestionKey.isNotBlank() ||
        question.choices.any {
          it.colorHex != null || it.image != null || it.code != null || it.parentValue.isNotBlank()
        })

  /** Secondary instance id (XLSForm `list_name`) for [question]'s choices. */
  fun choiceListName(question: EditorQuestion): String = question.name

  /**
   * Compiles [form] into a [FormDefinition] protocol buffer model. When [target] is given,
   * submissions add a feature to it or update one of its features, per [EditorForm.saveTo]. For
   * updates or dataset-backed choice questions, [inlineRows] embeds the dataset's current features
   * in its secondary instance (for previews, where the `jr://file-csv/<dataset>.csv` attachment
   * isn't available).
   */
  fun compile(
    form: EditorForm,
    target: EditorDataset? = null,
    inlineRows: Boolean = false,
    datasets: List<EditorDataset> = emptyList(),
    defaultLanguage: String = "default",
  ): FormDefinition {
    val entity = target?.let { XFormsEntityPlan(form, it) }
    val choiceInstances = form.questions.filter(::usesChoiceInstance)
    val translatedLanguages =
      form.questions
        .flatMap { q ->
          q.labelTranslations.filterValues { it.isNotBlank() }.keys +
            q.hintTranslations.filterValues { it.isNotBlank() }.keys +
            q.choices.flatMap { c -> c.labelTranslations.filterValues { it.isNotBlank() }.keys }
        }
        .map { it.trim() }
        .filter { it.isNotEmpty() && !isDefaultEditorLanguage(it, defaultLanguage) }
        .distinct()
    val hasMultiLanguageTranslations = translatedLanguages.isNotEmpty()
    val itextQuestions = choiceInstances.filter {
      EditorXFormsItext.choicesRequireItext(it, hasMultiLanguageTranslations)
    }

    val effectiveDefaultLang = defaultLanguage.ifBlank { "default" }
    val translations =
      EditorXFormsItext.itextCatalog(form, defaultLanguage, translatedLanguages, itextQuestions)

    val schemaFields = EditorXFormsModel.instanceSchemaFields(form, entity)

    val primaryInstance =
      PrimaryInstance(
        record_schema = RecordSchema(name = "data", title = form.title, fields = schemaFields)
      )

    val secondaryInstances = buildList {
      val emittedDatasetIds = mutableSetOf<String>()
      if (entity?.isUpdate == true) {
        add(XFormsDatasetInstances.forDataset(entity.target, inlineRows))
        emittedDatasetIds += entity.target.id
      }
      form.questions.forEach { question ->
        val datasetId =
          question.choiceDatasetId?.takeIf { question.type.hasChoices && it.isNotBlank() }
        if (datasetId != null && emittedDatasetIds.add(datasetId)) {
          val dataset =
            datasets.firstOrNull { it.id == datasetId } ?: target?.takeIf { it.id == datasetId }
          if (dataset != null) {
            add(XFormsDatasetInstances.forDataset(dataset, inlineRows))
          } else {
            add(XFormsDatasetInstances.forUnknownDataset(datasetId, question.choices, inlineRows))
          }
        }
      }
      addAll(EditorXFormsModel.choiceListInstances(choiceInstances, hasMultiLanguageTranslations))
    }

    val bindings = EditorXFormsModel.modelBindings(form, entity)

    val actions = entity?.firstLoadActions().orEmpty()

    val entities = listOfNotNull(entity?.declaration(bindings))

    val viewComponents =
      EditorXFormsBody.bodyComponents(form, entity, hasMultiLanguageTranslations, datasets)

    return FormDefinition(
      proto =
        FormDef(
          form_id = form.formId,
          title = form.title,
          version = "1",
          default_language = if (hasMultiLanguageTranslations) effectiveDefaultLang else "",
          model =
            ModelDef(
              primary_instance = primaryInstance,
              secondary_instances = secondaryInstances,
              bindings = bindings,
              translations = translations,
              actions = actions,
              entities = entities,
            ),
          view = ViewDef(components = viewComponents),
        )
    )
  }

  /**
   * Generates the XForms XML for [form] at the export boundary by serializing [compile]'s
   * [FormDefinition].
   */
  fun toXml(
    form: EditorForm,
    target: EditorDataset? = null,
    inlineRows: Boolean = false,
    datasets: List<EditorDataset> = emptyList(),
    defaultLanguage: String = "default",
  ): String =
    XFormsXmlSerializer.serialize(
      compile(
          form = form,
          target = target,
          inlineRows = inlineRows,
          datasets = datasets,
          defaultLanguage = defaultLanguage,
        )
        .proto,
      prettyPrint = true,
    )

  /**
   * The `itemset` predicate of a cascading select (XLSForm `choice_filter`): a row is listed when
   * it has no `parent_value` or its `parent_value` is among the parent question's selections. The
   * column is only written for choices tied to a parent value (and dataset rows may lack it), so
   * "no parent value" is `string-length(parent_value) = 0`, which also holds for a missing column
   * (`parent_value = ''` doesn't: a comparison with an empty node-set is false). `selected()`
   * covers select-one and select-multiple parents alike, where a plain `=` would compare a
   * select-multiple parent's whole space-separated answer. A parent in the child's own repeat is
   * addressed from the child (`current()/../<name>`) so each repeat instance filters on its own
   * answer. Empty when [question] has no parent, or its parent no longer resolves to a choice
   * question ([FormEditorValidator] reports that), so the choices stay unfiltered rather than
   * filtered against a missing field.
   */
  fun cascadingChoiceFilter(
    form: EditorForm,
    question: EditorQuestion,
    section: EditorSection? = form.section(question.sectionId),
    datasets: List<EditorDataset> = emptyList(),
  ): String {
    val parent = form.cascadeParentOf(question) ?: return ""
    val parentSection = form.section(parent.sectionId)
    val parentRef =
      when {
        parentSection == null -> "/data/${parent.name}"
        parentSection.repeatable && parentSection.id == section?.id -> "current()/../${parent.name}"
        else -> "/data/${parentSection.id}/${parent.name}"
      }
    val dataset =
      question.choiceDatasetId
        ?.takeIf { question.usesDatasetChoices && it.isNotBlank() }
        ?.let { id -> datasets.firstOrNull { it.id == id } }
    val column =
      when {
        dataset == null -> "parent_value"
        dataset.columnFor("parent_value") != null -> "parent_value"
        dataset.columnFor(parent.name) != null -> dataset.columnFor(parent.name)!!
        dataset.columnFor("parent") != null -> "parent"
        else -> "parent_value"
      }
    return "(string-length($column) = 0 or selected($parentRef, $column))"
  }

  /**
   * Body `appearance` of [question]: the type's own appearance (e.g. `multiline`) plus, for
   * geometry questions, the capture mode's (`placement-map`) and, for media questions, the media
   * source's (`new`), space-separated per the ODK XForms spec. `null` when none applies.
   */
  fun bodyAppearance(question: EditorQuestion): String? =
    listOf(
        question.type.appearance,
        if (question.type.isGeometry) question.capture.appearance else "",
        if (question.type.isMedia) question.mediaSource.appearance else "",
        if (question.type.hasChoices && question.usesDatasetChoices && question.allowAddEntity) {
          ADD_ENTITY_APPEARANCE
        } else {
          ""
        },
      )
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .joinToString(" ")
      .ifEmpty { null }
}
