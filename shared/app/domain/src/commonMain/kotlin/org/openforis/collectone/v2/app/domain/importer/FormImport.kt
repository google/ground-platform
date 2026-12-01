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
package org.openforis.collectone.v2.app.domain.importer

import openforis.collectone.v1.forms.FormDef
import org.openforis.collectone.v2.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.v2.app.domain.importer.formdef.FormDefImporter
import org.openforis.collectone.v2.app.domain.importer.idm.CollectEarthIdmParser
import org.openforis.collectone.v2.app.domain.model.FormAvailability
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.core.forms.model.FormDefinition
import org.openforis.collectone.v2.core.forms.serialization.XFormsXmlSerializer

/**
 * Imports XForms definitions (parsed by the shared form engine into a `FormDef`) into
 * [EditorForm]s, the inverse of [EditorXFormsGenerator]. Forms the generator wrote round-trip with
 * the same questions, in the same order, with the same names, labels, types, and choices.
 *
 * Groups and repeats are flattened into plain questions; range, rank, trigger, boolean, time, and
 * date-time controls map to the closest editor type. Nothing is dropped silently: every mismatch is
 * reported in [ImportedForm.notes].
 */
object FormImport {
  /**
   * Imports [xml] as an ODK XForms definition or a Collect Earth / Open Foris IDM schema. Returns
   * `null` when the XML cannot be parsed into any questions.
   */
  fun fromXml(
    xml: String,
    formId: String = "",
    fallbackTitle: String = "",
    availability: FormAvailability = FormAvailability.MOBILE,
  ): ImportedForm? {
    val formDef =
      try {
        XFormsXmlSerializer.deserializeFormDef(xml)
      } catch (e: Exception) {
        null
      }
    if (
      formDef != null &&
        (!formDef.view?.components.isNullOrEmpty() ||
          !formDef.model?.bindings.isNullOrEmpty() ||
          formDef.title.isNotBlank())
    ) {
      val resolvedFormId = formId.ifBlank { formDef.form_id.takeIf { it != "data" }.orEmpty() }
      val imported = fromFormDef(formDef, resolvedFormId, fallbackTitle, availability)
      if (
        imported.form.questions.isNotEmpty() ||
          imported.form.deletedQuestions.isNotEmpty() ||
          formDef.title.isNotBlank()
      ) {
        return imported
      }
    }
    return CollectEarthIdmParser.fromXml(
      xml = xml,
      formId = formId,
      fallbackTitle = fallbackTitle,
      availability = availability,
    )
  }

  /** Imports [formDefinition] as a Form with ID [formId] (defaults to the form's ID). */
  fun fromFormDefinition(
    formDefinition: FormDefinition,
    formId: String = formDefinition.id,
    fallbackTitle: String = "",
    availability: FormAvailability = FormAvailability.MOBILE,
  ): ImportedForm? {
    val formDef = formDefinition.proto
    if (
      formDef.view?.components.isNullOrEmpty() &&
        formDef.model?.bindings.isNullOrEmpty() &&
        formDef.title.isBlank()
    ) {
      return null
    }
    val resolvedFormId = formId.ifBlank { formDef.form_id.takeIf { it != "data" }.orEmpty() }
    return fromFormDef(formDef, resolvedFormId, fallbackTitle, availability)
  }

  /** Imports [formDef] as a Form with ID [formId] (defaults to the XForms form ID). */
  fun fromFormDef(
    formDef: FormDef,
    formId: String = formDef.form_id,
    fallbackTitle: String = "",
    availability: FormAvailability = FormAvailability.MOBILE,
  ): ImportedForm = FormDefImporter(formDef).run(formId, fallbackTitle, availability)
}
