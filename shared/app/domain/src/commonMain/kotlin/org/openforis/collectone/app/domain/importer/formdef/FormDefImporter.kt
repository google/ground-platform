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
package org.openforis.collectone.app.domain.importer.formdef

import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsItext
import org.openforis.collectone.app.domain.importer.ImportXPath.REF
import org.openforis.collectone.app.domain.importer.ImportXPath.isTrue
import org.openforis.collectone.app.domain.importer.ImportedForm
import org.openforis.collectone.app.domain.importer.StatusRulesImport
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.editor.ConceptLinkAttributes
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorFieldMapping
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.app.domain.model.editor.EditorSection
import org.openforis.collectone.app.domain.model.editor.EditorStatusConfig
import org.openforis.collectone.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.app.domain.model.editor.FormIds
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.MediaSource
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.model.editor.slugify
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.MediaRef
import org.openforis.collectone.proto.forms.ViewComponent

/**
 * One import of [formDef]. It accumulates questions, sections, and path ↔ key maps while walking
 * the body, and resolves display logic only after the walk, when every question it may refer to is
 * known; so an instance is used for a single [run].
 */
internal class FormDefImporter(private val formDef: FormDef) {
  private val model = formDef.model
  internal val rootName: String =
    model?.primary_instance?.record_schema?.name?.ifBlank { "data" } ?: "data"
  private val bindings: Map<String, FieldBinding> =
    model?.bindings.orEmpty().associateBy { rootRelative(it.field_path) }
  internal val instances = model?.secondary_instances.orEmpty().associateBy { it.id }
  private val orderedLanguages =
    model?.translations?.languages.orEmpty().let { languages ->
      languages.filter { it.is_default } + languages.filterNot { it.is_default }
    }
  internal val nonDefaultLanguages = orderedLanguages.drop(1)
  internal val strings: Map<String, String> = buildMap {
    // Later languages don't override the default one.
    orderedLanguages.forEach { lang ->
      lang.strings.forEach { (id, text) -> if (id !in this) put(id, text.value_) }
    }
  }
  internal val mediaByTextId: Map<String, MediaRef> = buildMap {
    orderedLanguages.forEach { lang ->
      lang.strings.forEach { (id, text) ->
        val media = text.media
        if (id !in this && media != null && media.image_uri.isNotBlank()) {
          put(id, media)
        }
      }
    }
  }
  internal val notes = mutableListOf<String>()
  internal val questions = mutableListOf<EditorQuestion>()
  private val sections = mutableListOf<EditorSection>()
  internal val keyByPath = mutableMapOf<String, String>()
  internal val pathByKey = mutableMapOf<String, String>()
  private val usedNames = mutableSetOf<String>()
  internal val relevanceByKey = mutableMapOf<String, String>()
  internal val relevanceContextByKey = mutableMapOf<String, String>()
  private val bindingByKey = mutableMapOf<String, FieldBinding>()

  fun run(formId: String, fallbackTitle: String, availability: FormAvailability): ImportedForm {
    walk(formDef.view?.components.orEmpty(), enclosing = "", enclosingRelevance = null)
    val resolved = resolveQuestions()
    val entity = model?.entities?.firstOrNull()
    val isUpdate = entity != null && entity.update_condition.isNotBlank()
    val idConfig =
      if (isUpdate) importUpdateIdConfig(entity.entity_id_expression) else UpdateIdConfig()
    val mappings = if (isUpdate) importUpdateMappings() else emptyList()
    val effectiveFormId = formId.ifBlank { FormIds.newFormId() }
    val resolvedWithLabel = applyEntityLabel(resolved, entity?.label_expression)
    val form =
      EditorForm(
        formId = effectiveFormId,
        title = formDef.title.ifBlank { fallbackTitle }.ifBlank { effectiveFormId },
        questions = resolvedWithLabel,
        saveTo =
          EditorSaveTo(
            mode = if (isUpdate) SaveToMode.UPDATE else SaveToMode.CREATE,
            targetDatasetId = if (isUpdate) entity.dataset.ifBlank { null } else null,
            idSource = idConfig.idSource,
            idQuestionKey = idConfig.idQuestionKey,
            mappings = mappings,
            status = importStatus(),
          ),
        availability = availability,
        sections = sections.map { it.copy(relevance = relevanceOfSection(it)) },
        deletedQuestions = importDeletedQuestions(),
        titleTranslations = translationsForTextId(EditorXFormsItext.FORM_TITLE_TEXT_ID),
        collectDataButtonLabelTranslations =
          translationsForTextId(EditorXFormsItext.FORM_CTA_LABEL_TEXT_ID),
      )
    return ImportedForm(
      form = withImportedValidationMessages(form),
      createDatasetId = if (!isUpdate) entity?.dataset?.ifBlank { null } else null,
      createLabelExpression = if (!isUpdate) entity?.label_expression?.ifBlank { null } else null,
      idMatchColumn = idConfig.idMatchColumn,
      notes = notes.toList(),
    )
  }

  private data class UpdateIdConfig(
    val idSource: EntityIdSource = EntityIdSource.SELECTED_FEATURE,
    val idQuestionKey: String? = null,
    val idMatchColumn: String? = null,
  )

  private fun applyEntityLabel(
    resolved: List<EditorQuestion>,
    rawLabelExpression: String?,
  ): List<EditorQuestion> {
    val labelExpr = rawLabelExpression?.trim()?.takeIf { it.isNotEmpty() }
    val labelKeyFromEntity = labelExpr?.let { expr ->
      resolved
        .firstOrNull { q -> q.type.canLabelMapFeature && "/$rootName/${pathByKey[q.key]}" == expr }
        ?.key
    }
    val labelKeyFromBind = resolved.firstOrNull { it.useAsLabel && it.type.canLabelMapFeature }?.key
    val resolvedLabelKey = labelKeyFromEntity ?: labelKeyFromBind
    return resolved.map { q ->
      val marked = resolvedLabelKey != null && q.key == resolvedLabelKey
      if (q.useAsLabel == marked) q else q.copy(useAsLabel = marked)
    }
  }

  private fun resolveQuestions(): List<EditorQuestion> = questions.map { q ->
    val parentKey =
      if (q.parentQuestionKey.isNotBlank()) {
        questions
          .firstOrNull { it.key == q.parentQuestionKey || it.name == q.parentQuestionKey }
          ?.key ?: q.parentQuestionKey
      } else {
        ""
      }
    val binding = bindingByKey[q.key]
    val path = pathByKey[q.key].orEmpty()
    q.copy(
      relevance = relevanceOf(q),
      requiredCondition = requiredConditionOf(q, binding),
      validation = validationOf(q, binding, path),
      parentQuestionKey = parentKey,
    )
  }

  private fun importUpdateIdConfig(entityIdExpression: String): UpdateIdConfig {
    val idExpr = entityIdExpression.trim()
    val byQuestion = ID_BY_QUESTION.matchEntire(idExpr)
    val direct = REF.matchEntire(idExpr)
    val byQuestionPath = byQuestion?.let { resolvePath(it.groupValues[3], "") }
    val directPath = direct?.let { resolvePath(it.groupValues[1], "") }
    return when {
      idExpr.contains(SaveToRules.TARGET_ENTITY_FIELD) -> UpdateIdConfig()
      byQuestion != null && byQuestionPath != null && keyByPath.containsKey(byQuestionPath) ->
        UpdateIdConfig(
          idSource = EntityIdSource.QUESTION,
          idQuestionKey = keyByPath[byQuestionPath],
          idMatchColumn = byQuestion.groupValues[2],
        )
      directPath != null && keyByPath.containsKey(directPath) ->
        UpdateIdConfig(
          idSource = EntityIdSource.QUESTION,
          idQuestionKey = keyByPath[directPath],
          idMatchColumn = "name",
        )
      else -> {
        notes += "Feature ID expression \"$idExpr\" isn't supported; using the selected feature."
        UpdateIdConfig()
      }
    }
  }

  private fun importUpdateMappings(): List<EditorFieldMapping> =
    bindings.values
      .filter {
        it.entity_saveto.isNotBlank() && it.entity_saveto !in SaveToRules.STATUS_PROPERTIES
      }
      .mapNotNull { binding ->
        keyByPath[rootRelative(binding.field_path)]?.let {
          EditorFieldMapping(it, binding.entity_saveto)
        }
      }

  /**
   * [form] with each question's validation message reduced to what the organizer wrote
   * ([ValidationRules.withImportedMessage]): the exported `jr:constraintMsg` also carries the
   * messages generated from predefined rules, which must follow the rules when they are edited.
   */
  private fun withImportedValidationMessages(form: EditorForm): EditorForm =
    form.copy(
      questions =
        form.questions.map { question ->
          val validation = question.validation ?: return@map question
          question.copy(
            validation =
              ValidationRules.withImportedMessage(question.type, validation, form, question.key)
          )
        }
    )

  /**
   * Status marker rules read back from the status `calculate` binds the editor writes, or the
   * default rules (with a note) when the binds are in another shape.
   */
  private fun importStatus(): EditorStatusConfig {
    fun calculate(field: String) =
      (bindings[field] ?: bindings["/$rootName/$field"])?.calculate_expression
    val label = calculate(SaveToRules.STATUS_FIELD) ?: return EditorStatusConfig()
    val imported =
      StatusRulesImport.parse(
        label = label,
        symbol = calculate(SaveToRules.MARKER_SYMBOL_FIELD).orEmpty(),
        color = calculate(SaveToRules.MARKER_COLOR_FIELD).orEmpty(),
        questionKey = { name -> questions.firstOrNull { it.name == name }?.key },
      )
    if (imported == null) notes += "Status marker rules were reset to the default rules."
    return imported ?: EditorStatusConfig(enabled = true)
  }

  private data class RelevanceContext(val expression: String, val contextPath: String)

  private fun walk(
    components: List<ViewComponent>,
    enclosing: String,
    enclosingRelevance: RelevanceContext?,
    currentSectionId: String = "",
  ) {
    components.forEach { component ->
      component.control?.let {
        importControl(it, enclosing, enclosingRelevance, currentSectionId)
      }
      component.group?.let { group ->
        importSection(
          fieldRef = group.field_ref,
          label = group.label,
          components = group.components,
          enclosing = enclosing,
          enclosingRelevance = enclosingRelevance,
          repeatable = false,
          repeatCountExpression = "",
        )
      }
      component.repeat?.let { repeat ->
        importSection(
          fieldRef = repeat.field_ref,
          label = repeat.label,
          components = repeat.components,
          enclosing = enclosing,
          enclosingRelevance = enclosingRelevance,
          repeatable = true,
          repeatCountExpression = repeat.count_expression,
        )
      }
    }
  }

  private fun importSection(
    fieldRef: String,
    label: org.openforis.collectone.proto.forms.LabelDef?,
    components: List<ViewComponent>,
    enclosing: String,
    enclosingRelevance: RelevanceContext?,
    repeatable: Boolean,
    repeatCountExpression: String,
  ) {
    val sectionPath = join(enclosing, fieldRef)
    val sectionRel = bindings[sectionPath]?.relevant_expression?.trim().orEmpty()
    val rawSectionId = fieldRef.trim().removePrefix("/").substringAfterLast('/')
    val fallbackPrefix = if (repeatable) "repeat" else "section"
    val sectionId = uniqueSectionId(rawSectionId, fallbackPrefix = fallbackPrefix)
    val sectionTitle = text(label) ?: rawSectionId.ifEmpty { sectionId }
    sections +=
      EditorSection(
        id = sectionId,
        title = sectionTitle,
        repeatable = repeatable,
        repeatCountExpression = repeatCountExpression,
        relevance = null,
      )
    val hasRel = sectionRel.isNotEmpty() && !isTrue(sectionRel)
    if (hasRel) {
      relevanceByKey[sectionId] = sectionRel
      relevanceContextByKey[sectionId] = sectionPath
    }
    val nextRel = if (hasRel) RelevanceContext(sectionRel, sectionPath) else enclosingRelevance
    walk(components, sectionPath, nextRel, currentSectionId = sectionId)
  }

  private data class ControlChoiceData(
    val choices: List<EditorChoice>,
    val choiceDatasetId: String?,
    val inferredParentRef: String,
  )

  private fun importControl(
    control: ControlDef,
    enclosing: String,
    enclosingRelevance: RelevanceContext?,
    currentSectionId: String = "",
  ) {
    val path = join(enclosing, control.field_ref)
    if (path.isEmpty()) {
      notes += "A control without a field reference was skipped."
      return
    }
    val rawName = path.substringAfterLast('/')
    if (rawName == SaveToRules.TARGET_ENTITY_FIELD) return

    val binding = bindings[path]
    val label = text(control.label)
    val name = uniqueName(rawName, path)
    val key = "q${questions.size + 1}"
    val appearance = control.appearance.split(' ').map { it.trim() }.filter { it.isNotEmpty() }
    val choiceData = resolveControlChoices(control, path)
    val (type, choices) =
      resolveControlTypeAndChoices(control, binding, appearance, label ?: name, choiceData)
    recordControlRelevance(key, path, binding, enclosingRelevance, currentSectionId)
    if (binding != null) bindingByKey[key] = binding

    val (conceptLink, foreignAttributes) = ConceptLinkAttributes.fromBinding(binding)
    questions +=
      EditorQuestion(
        key = key,
        name = name,
        type = type,
        label = label ?: name,
        hint = text(control.hint).orEmpty(),
        required = isTrue(binding?.required_expression),
        useAsLabel = type.canLabelMapFeature && ConceptLinkAttributes.isEntityLabel(binding),
        choices = if (type.hasChoices) choices else emptyList(),
        choiceDatasetId = if (type.hasChoices) choiceData.choiceDatasetId else null,
        allowAddEntity =
          type.hasChoices &&
            choiceData.choiceDatasetId != null &&
            EditorXFormsGenerator.ADD_ENTITY_APPEARANCE in appearance,
        decimalPlaces = decimalPlacesFor(type, binding),
        capture = geometryCaptureFor(type, appearance),
        mediaSource = mediaSourceFor(type, appearance),
        conceptLink = conceptLink,
        foreignAttributes = foreignAttributes,
        labelTranslations = translations(control.label),
        hintTranslations = translations(control.hint),
        parentQuestionKey = control.parent_question_key.ifBlank { choiceData.inferredParentRef },
        sectionId = currentSectionId,
      )
    keyByPath[path] = key
    pathByKey[key] = path
  }

  private fun resolveControlChoices(control: ControlDef, path: String): ControlChoiceData {
    val inlineChoices =
      control.choices.map { choice ->
        val parentVal =
          choice.parent_value.ifEmpty {
            choice.properties["parent_value"] ?: choice.properties["parent"] ?: ""
          }
        EditorChoice(
          value = choice.value_,
          label = text(choice.label) ?: choice.value_,
          colorHex = choice.properties[EditorXFormsGenerator.CHOICE_COLOR_COLUMN],
          code =
            choice.properties[EditorXFormsGenerator.CHOICE_CODE_COLUMN]
              ?: choice.properties[EditorXFormsGenerator.LEGACY_CHOICE_CODE_COLUMN],
          labelTranslations = translations(choice.label),
          parentValue = parentVal,
        )
      }
    if (inlineChoices.isNotEmpty()) return ControlChoiceData(inlineChoices, null, "")
    val itemset = control.itemset ?: return ControlChoiceData(emptyList(), null, "")
    val filterInfo = parseItemsetParentFilter(itemset.nodeset_filter, path)
    val choices = choicesFromInstance(itemset, filterInfo?.first)
    val instance = instances[itemset.instance_id]
    val datasetId =
      if (itemset.instance_id.isNotBlank() && (instance == null || instance.uri.isNotBlank())) {
        itemset.instance_id
      } else {
        null
      }
    return ControlChoiceData(choices, datasetId, filterInfo?.second.orEmpty())
  }

  private fun resolveControlTypeAndChoices(
    control: ControlDef,
    binding: FieldBinding?,
    appearance: List<String>,
    displayName: String,
    choiceData: ControlChoiceData,
  ): Pair<EditorQuestionType, List<EditorChoice>> {
    val type = typeOf(control, binding, appearance, displayName)
    if (!type.hasChoices || choiceData.choices.isNotEmpty() || choiceData.choiceDatasetId != null) {
      return type to choiceData.choices
    }
    return when {
      control.type == ControlType.CONTROL_TYPE_TRIGGER -> type to listOf(EditorChoice("OK", "OK"))
      binding?.type == DataType.DATA_TYPE_BOOLEAN ->
        type to listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No"))
      else -> {
        notes += "\"$displayName\" picks from a list the editor can't read; imported as Text."
        EditorQuestionType.TEXT to emptyList()
      }
    }
  }

  private fun recordControlRelevance(
    key: String,
    path: String,
    binding: FieldBinding?,
    enclosingRelevance: RelevanceContext?,
    currentSectionId: String,
  ) {
    val ownRelevant = binding?.relevant_expression.orEmpty().trim()
    when {
      ownRelevant.isNotEmpty() && !isTrue(ownRelevant) -> {
        relevanceByKey[key] = ownRelevant
        relevanceContextByKey[key] = path
      }
      enclosingRelevance != null && currentSectionId.isEmpty() -> {
        relevanceByKey[key] = enclosingRelevance.expression
        relevanceContextByKey[key] = enclosingRelevance.contextPath
      }
    }
  }

  private fun decimalPlacesFor(type: EditorQuestionType, binding: FieldBinding?): Int =
    if (type == EditorQuestionType.NUMBER && binding?.type == DataType.DATA_TYPE_DOUBLE) {
      EditorQuestion.DEFAULT_DECIMAL_PLACES
    } else {
      0
    }

  private fun geometryCaptureFor(
    type: EditorQuestionType,
    appearance: List<String>,
  ): GeometryCapture =
    if (type.isGeometry && GeometryCapture.GPS_OR_MAP.appearance in appearance) {
      GeometryCapture.GPS_OR_MAP
    } else {
      GeometryCapture.GPS_ONLY
    }

  private fun mediaSourceFor(type: EditorQuestionType, appearance: List<String>): MediaSource =
    if (type.isMedia && MediaSource.CAPTURE_ONLY.appearance in appearance) {
      MediaSource.CAPTURE_ONLY
    } else {
      MediaSource.CAPTURE_OR_UPLOAD
    }

  private fun importDeletedQuestions(): List<EditorQuestion> {
    var nextIndex = questions.size + 1
    return model?.bindings.orEmpty().mapNotNull { binding ->
      val path = rootRelative(binding.field_path)
      if (path.isEmpty() || path in keyByPath || !ConceptLinkAttributes.isDeleted(binding)) {
        return@mapNotNull null
      }
      val rawName = path.substringAfterLast('/')
      val parentSectionId =
        path
          .substringBeforeLast('/', "")
          .substringAfterLast('/')
          .takeIf { secId -> sections.any { it.id == secId } }
          .orEmpty()
      val name =
        if (FormEditorValidator.isValidName(rawName) && rawName !in usedNames) {
          usedNames += rawName
          rawName
        } else {
          uniqueName(rawName, path)
        }
      val key = "q${nextIndex++}"
      val type = deletedTypeOf(binding)
      val decimalPlaces =
        if (type == EditorQuestionType.NUMBER && binding.type == DataType.DATA_TYPE_DOUBLE) {
          EditorQuestion.DEFAULT_DECIMAL_PLACES
        } else {
          0
        }
      val (conceptLink, foreignAttributes) = ConceptLinkAttributes.fromBinding(binding)
      val label = ConceptLinkAttributes.deletedLabel(binding) ?: name
      EditorQuestion(
        key = key,
        name = name,
        type = type,
        label = label,
        decimalPlaces = decimalPlaces,
        conceptLink = conceptLink,
        foreignAttributes = foreignAttributes,
        sectionId = parentSectionId,
        isDeleted = true,
      )
    }
  }

  private fun uniqueSectionId(rawId: String, fallbackPrefix: String): String {
    val fallback = "${fallbackPrefix}_${sections.size + 1}"
    val base =
      if (rawId.isNotEmpty() && FormEditorValidator.isValidName(rawId)) rawId
      else if (rawId.isNotEmpty()) slugify(rawId, fallback) else fallback
    var id = base
    var n = 2
    while (id in usedNames) id = "${base}_${n++}"
    usedNames += id
    return id
  }

  private fun uniqueName(rawName: String, path: String): String {
    var name =
      if (FormEditorValidator.isValidName(rawName)) rawName else slugify(rawName, "question")
    if (name in usedNames) {
      val parent = path.substringBeforeLast('/', "").substringAfterLast('/')
      val prefixed = if (parent.isNotEmpty()) slugify("${parent}_$name") else name
      name = prefixed
      var n = 2
      while (name in usedNames) name = "${prefixed}_${n++}"
      notes += "Question \"$rawName\" was renamed to \"$name\" to keep names unique."
    }
    usedNames += name
    return name
  }

  internal companion object {
    val PARENTHESIZED_LANG_CODE = Regex("""^.*\(([A-Za-z]{2,3}(?:-[A-Za-z0-9]+)*)\)$""")
    val ID_BY_QUESTION =
      Regex(
        """^instance\('([^']+)'\)/root/item\[([A-Za-z_][A-Za-z0-9_.\-]*)\s*=\s*([^\]]+)\]/name$"""
      )
  }
}
