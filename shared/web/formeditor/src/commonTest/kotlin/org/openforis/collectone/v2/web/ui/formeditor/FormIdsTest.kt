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
package org.openforis.collectone.v2.web.ui.formeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.v2.app.domain.model.editor.EditorFormTemplates
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.FormIds
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator
import org.openforis.collectone.v2.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.v2.web.ui.surveyeditor.ui

class FormIdsTest {

  private val formIdPattern =
    Regex("^form_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

  @Test
  fun newFormId_isPrefixedUuid() {
    val id = FormIds.newFormId()
    assertTrue(formIdPattern.matches(id), id)
  }

  @Test
  fun newFormId_isUniquePerCall() {
    assertNotEquals(FormIds.newFormId(), FormIds.newFormId())
  }

  @Test
  fun formId_isStableAcrossEdits() {
    val state = formEditorViewModel()
    val id = state.ui.form.formId
    state.editor.updateTitle("Renamed form")
    state.questions.addQuestion(EditorQuestionType.NUMBER)
    assertEquals(id, state.ui.form.formId)
  }

  @Test
  fun generatedXml_usesFormIdVerbatim() {
    val id = FormIds.newFormId()
    val xml = EditorXFormsGenerator.toXml(EditorFormTemplates.blank(id, "Title"))
    assertTrue(xml.contains("""<data id="$id" version="1">"""), xml)
  }

  @Test
  fun validator_acceptsArbitraryNonBlankFormIds() {
    // IDs from imported XForms are opaque and need not follow the generated format.
    listOf("household_survey", "123-starts-with-digit", FormIds.newFormId()).forEach { id ->
      val issues = FormEditorValidator.validate(EditorFormTemplates.blank(id, "Title"))
      assertEquals(emptyList(), issues.filter { it.questionKey == null }, id)
    }
  }

  @Test
  fun validator_rejectsBlankFormId() {
    val issues = FormEditorValidator.validate(EditorFormTemplates.blank("", "Title"))
    assertTrue(issues.any { it.questionKey == null }, issues.toString())
  }
}
