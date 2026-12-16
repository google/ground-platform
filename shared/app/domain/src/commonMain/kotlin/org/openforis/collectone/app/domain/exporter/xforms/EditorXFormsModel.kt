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
package org.openforis.collectone.app.domain.exporter.xforms

import org.openforis.collectone.app.domain.model.editor.EditorBindAttributes
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.core.forms.media.ChoiceImageMedia
import org.openforis.collectone.core.forms.media.ChoiceImages
import org.openforis.collectone.core.forms.model.secondaryInstanceRow
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.SecondaryInstance

/**
 * Builds the model of a generated XForms definition: the primary instance's fields, the choice-list
 * instances, and the binds.
 */
internal object EditorXFormsModel {
  /** The binds that keep the instance nodes of [form]'s deleted questions. */
  private fun deletedQuestionBindings(form: EditorForm): List<FieldBinding> = buildList {
    val activeNames = form.questions.map { it.name }.toSet()
    form.deletedQuestions
      .distinctBy { it.name }
      .forEach { question ->
        if (question.name !in activeNames) {
          add(
            FieldBinding(
              field_path = question.name,
              type = dataTypeOf(question),
              read_only = question.type.isReadOnly,
              foreign_attributes =
                EditorBindAttributes.bindAttributes(question.copy(isDeleted = true)),
            )
          )
        }
      }
  }

  /** The fields of the primary instance: one per question, active or deleted. */
  internal fun instanceSchemaFields(
    form: EditorForm,
    entity: XFormsEntityPlan?,
  ): List<FieldDefinition> = buildList {
    if (entity?.selectsTarget == true) {
      add(
        FieldDefinition(
          name = SaveToRules.TARGET_ENTITY_FIELD,
          type = DataType.DATA_TYPE_SELECT_ONE,
        )
      )
    }
    form.allQuestions
      .distinctBy { it.name }
      .forEach { add(FieldDefinition(name = it.name, type = dataTypeOf(it))) }
    if (entity?.hasStatus == true) {
      add(FieldDefinition(name = SaveToRules.STATUS_FIELD, type = DataType.DATA_TYPE_STRING))
      add(FieldDefinition(name = SaveToRules.MARKER_SYMBOL_FIELD, type = DataType.DATA_TYPE_STRING))
      add(FieldDefinition(name = SaveToRules.MARKER_COLOR_FIELD, type = DataType.DATA_TYPE_STRING))
    }
  }

  /** The secondary instances holding the choice lists of [choiceInstances]. */
  internal fun choiceListInstances(choiceInstances: List<EditorQuestion>): List<SecondaryInstance> =
    buildList {
      choiceInstances.forEach { question ->
        val listName = EditorXFormsGenerator.choiceListName(question)
        val rows =
          question.choices.map { choice ->
            val cols = buildMap {
              put("name", choice.value)
              put("label", choice.label)
              choice.colorHex?.let { color ->
                put(EditorXFormsGenerator.CHOICE_COLOR_COLUMN, color)
              }
              choice.image?.let { img ->
                val imageUri =
                  "jr://images/${EditorXFormsGenerator.choiceImageFileName(question, choice)}"
                val isBuiltIn =
                  ChoiceImages.lookup(imageUri) == ChoiceImageMedia(img.mimeType, img.base64)
                put(
                  EditorXFormsGenerator.CHOICE_IMAGE_COLUMN,
                  if (isBuiltIn) imageUri else ChoiceImages.encodeDataUri(img.mimeType, img.base64),
                )
              }
              choice.code?.let { code -> put(EditorXFormsGenerator.CHOICE_CODE_COLUMN, code) }
              if (choice.parentValue.isNotBlank()) {
                put("parent_value", choice.parentValue)
              }
            }
            secondaryInstanceRow(cols)
          }
        add(SecondaryInstance(id = listName, rows = rows))
      }
    }

  /** The binds of [form]'s questions, and of [entity]. */
  internal fun modelBindings(form: EditorForm, entity: XFormsEntityPlan?): List<FieldBinding> =
    buildList {
      if (entity?.selectsTarget == true) {
        add(
          FieldBinding(
            field_path = SaveToRules.TARGET_ENTITY_FIELD,
            type = DataType.DATA_TYPE_SELECT_ONE,
            required_expression = "true()",
          )
        )
      }
      form.questions.forEach { question ->
        val constraintExpr =
          if (!question.type.isReadOnly) {
            ValidationRules.constraintExpression(
                question.type,
                question.validation,
                form,
                question.key,
              )
              .orEmpty()
          } else {
            ""
          }
        val constraintMsg =
          if (constraintExpr.isNotEmpty()) {
            ValidationRules.message(question.type, question.validation, form, question.key)
              .orEmpty()
          } else {
            ""
          }
        add(
          FieldBinding(
            field_path = question.name,
            type = dataTypeOf(question),
            required_expression = EditorXFormsGenerator.requiredExpression(question),
            read_only = question.type.isReadOnly,
            relevant_expression =
              EditorXFormsGenerator.relevantExpression(form, question).orEmpty(),
            constraint_expression = constraintExpr,
            constraint_message = constraintMsg,
            entity_saveto = entity?.saveTo?.get(question.key).orEmpty(),
            foreign_attributes = EditorBindAttributes.bindAttributes(question),
          )
        )
      }
      addAll(deletedQuestionBindings(form))
      if (entity != null) {
        addAll(entity.bindings())
      }
    }

  private fun dataTypeOf(question: EditorQuestion): DataType =
    when (question.type) {
      EditorQuestionType.TEXT,
      EditorQuestionType.LONG_TEXT,
      EditorQuestionType.NOTE -> DataType.DATA_TYPE_STRING
      EditorQuestionType.NUMBER ->
        if (question.decimalPlaces <= 0) DataType.DATA_TYPE_INT32 else DataType.DATA_TYPE_DOUBLE
      EditorQuestionType.SELECT_ONE -> DataType.DATA_TYPE_SELECT_ONE
      EditorQuestionType.SELECT_MULTIPLE -> DataType.DATA_TYPE_SELECT_MULTIPLE
      EditorQuestionType.DATE -> DataType.DATA_TYPE_DATE
      EditorQuestionType.LOCATION -> DataType.DATA_TYPE_GEOPOINT
      EditorQuestionType.LINE -> DataType.DATA_TYPE_GEOTRACE
      EditorQuestionType.POLYGON -> DataType.DATA_TYPE_GEOSHAPE
      EditorQuestionType.PHOTO -> DataType.DATA_TYPE_BINARY
    }
}
