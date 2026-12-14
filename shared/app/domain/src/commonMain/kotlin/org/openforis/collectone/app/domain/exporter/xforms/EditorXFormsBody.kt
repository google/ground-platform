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

import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.ItemsetDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ViewComponent

/** Builds the body of a generated XForms definition: the control of each question. */
internal object EditorXFormsBody {
  /** The controls of the body: one per question. */
  internal fun bodyComponents(
    form: EditorForm,
    entity: XFormsEntityPlan?,
    hasMultiLanguageTranslations: Boolean,
    datasets: List<EditorDataset>,
  ): List<ViewComponent> = buildList {
    if (entity?.selectsTarget == true) {
      add(ViewComponent(control = entity.targetPickerControl()))
    }
    form.questions.forEach { q ->
      add(
        ViewComponent(
          control =
            buildQuestionControl(q, hasMultiLanguageTranslations, form = form, datasets = datasets)
        )
      )
    }
  }

  private fun controlTypeOf(type: EditorQuestionType): ControlType =
    when (type) {
      EditorQuestionType.SELECT_ONE -> ControlType.CONTROL_SELECT_ONE
      EditorQuestionType.SELECT_MULTIPLE -> ControlType.CONTROL_SELECT_MULTIPLE
      EditorQuestionType.PHOTO -> ControlType.CONTROL_UPLOAD
      else -> ControlType.CONTROL_INPUT
    }

  private fun buildQuestionControl(
    question: EditorQuestion,
    hasMultiLanguageTranslations: Boolean = false,
    form: EditorForm? = null,
    datasets: List<EditorDataset> = emptyList(),
  ): ControlDef {
    val type = question.type
    val parentQuestion = form?.cascadeParentOf(question)
    val cascadingNodesetFilter =
      if (form != null) EditorXFormsGenerator.cascadingChoiceFilter(form, question, datasets)
      else ""
    val itemset =
      buildQuestionItemset(question, cascadingNodesetFilter, hasMultiLanguageTranslations)
    val choices =
      if (type.hasChoices && !question.usesDatasetChoices && itemset == null) {
        buildInlineChoices(form, question, hasMultiLanguageTranslations)
      } else {
        emptyList()
      }
    val hasHint =
      question.hint.isNotBlank() ||
        (hasMultiLanguageTranslations && question.hintTranslations.any { it.value.isNotBlank() })
    return ControlDef(
      field_ref = question.name,
      type = controlTypeOf(type),
      label =
        if (hasMultiLanguageTranslations && form != null) {
          LabelDef(text_id = EditorXFormsItext.questionLabelId(form, question))
        } else {
          LabelDef(text = question.label)
        },
      hint =
        if (!hasHint) {
          null
        } else if (hasMultiLanguageTranslations && form != null) {
          LabelDef(text_id = EditorXFormsItext.questionHintId(form, question))
        } else {
          LabelDef(text = question.hint)
        },
      appearance = EditorXFormsGenerator.bodyAppearance(question).orEmpty(),
      media_type = type.mediaType,
      choices = choices,
      itemset = itemset,
      parent_question_key = parentQuestion?.name.orEmpty(),
    )
  }

  private fun buildQuestionItemset(
    question: EditorQuestion,
    cascadingNodesetFilter: String,
    hasMultiLanguageTranslations: Boolean,
  ): ItemsetDef? {
    val choiceDatasetId =
      question.choiceDatasetId?.takeIf {
        question.type.hasChoices && question.usesDatasetChoices && it.isNotBlank()
      }
    return when {
      choiceDatasetId != null ->
        ItemsetDef(
          instance_id = choiceDatasetId,
          nodeset_path = "/root/item",
          nodeset_filter = cascadingNodesetFilter,
          value_ref = "name",
          label_ref = "label",
        )
      EditorXFormsGenerator.usesChoiceInstance(question) ->
        ItemsetDef(
          instance_id = EditorXFormsGenerator.choiceListName(question),
          nodeset_path = "/root/item",
          nodeset_filter = cascadingNodesetFilter,
          value_ref = "name",
          label_ref =
            if (EditorXFormsItext.choicesRequireItext(question, hasMultiLanguageTranslations))
              "jr:itext(itextId)"
            else "label",
        )
      else -> null
    }
  }

  private fun buildInlineChoices(
    form: EditorForm?,
    question: EditorQuestion,
    hasMultiLanguageTranslations: Boolean,
  ): List<ChoiceItem> =
    question.choices.mapIndexed { index, choice ->
      ChoiceItem(
        value_ = choice.value,
        label =
          if (hasMultiLanguageTranslations && form != null) {
            LabelDef(text_id = EditorXFormsItext.choiceInlineTextId(form, question, choice, index))
          } else {
            LabelDef(text = choice.label)
          },
        parent_value = choice.parentValue,
        properties =
          if (choice.parentValue.isNotBlank()) mapOf("parent_value" to choice.parentValue)
          else emptyMap(),
      )
    }
}
