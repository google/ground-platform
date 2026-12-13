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

/**
 * The library template (and version) a Form was copied from, and whether the Form was edited since
 * (mirrors `openforis.collectone.v1.survey.FormTemplateOrigin`).
 */
/**
 * This Form, with its [EditorForm.templateOrigin] marked modified if its content differs from
 * [before] (the Form before a user edit). Changes to how the Form is tied to Map layers and Data
 * tables (where it saves, and choices read from a dataset) don't count. Forms without an origin are
 * returned as they are.
 */
fun EditorForm.withModificationFrom(before: EditorForm): EditorForm {
  val origin = templateOrigin ?: return this
  if (origin.modified || contentIgnoringEntities() == before.contentIgnoringEntities()) return this
  return copy(templateOrigin = origin.asModified())
}

/** This Form without its entity (Map layer and Data table) bindings or template origin. */
private fun EditorForm.contentIgnoringEntities(): EditorForm =
  copy(
    saveTo = EditorSaveTo(),
    templateOrigin = null,
    questions =
      questions.map {
        it.copy(choiceDatasetId = null, choiceSource = ChoiceSource.MANUAL, allowAddEntity = false)
      },
    deletedQuestions =
      deletedQuestions.map {
        it.copy(choiceDatasetId = null, choiceSource = ChoiceSource.MANUAL, allowAddEntity = false)
      },
  )

data class TemplateOrigin(
  val templateId: String,
  val templateVersion: Int,
  val modified: Boolean = false,
) {
  /** This origin marked as modified. */
  fun asModified(): TemplateOrigin = if (modified) this else copy(modified = true)

  companion object {
    /** Origin of a Form just copied from [template]. */
    fun of(
      template: org.openforis.collectone.app.domain.model.library.FormTemplate
    ): TemplateOrigin = TemplateOrigin(template.id, template.version)

    /** The `FormTemplateOrigin` records of [forms] that have an origin, keyed by form ID. */
    fun toProto(
      forms: List<EditorForm>
    ): List<org.openforis.collectone.proto.survey.FormTemplateOrigin> = forms.mapNotNull { form ->
      form.templateOrigin?.let {
        org.openforis.collectone.proto.survey.FormTemplateOrigin(
          form_id = form.formId,
          template_id = it.templateId,
          template_version = it.templateVersion,
          modified = it.modified,
        )
      }
    }

    /** The origin recorded for [formId] in [origins], if any. */
    fun fromProto(
      origins: List<org.openforis.collectone.proto.survey.FormTemplateOrigin>,
      formId: String,
    ): TemplateOrigin? =
      origins
        .firstOrNull { it.form_id == formId }
        ?.let { TemplateOrigin(it.template_id, it.template_version, it.modified) }
  }
}
