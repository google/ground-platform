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

import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.QuestionKeyAllocator
import org.openforis.collectone.v2.app.domain.model.editor.withTemplateUpdate

/** Saving the Form as a library template and taking a template's later changes. */
internal class FormTemplateHandler(
  private val session: FormEditorSession,
  private val keys: QuestionKeyAllocator,
  /**
   * Saves a Form as a template (form, title, description, to the global library); returns an error
   * message, or `null` when it was saved.
   */
  private val saveTemplate:
    (form: EditorForm, title: String, description: String, toGlobal: Boolean) -> String?,
) : TemplateActions {
  override fun saveAsTemplate(title: String, description: String, toGlobal: Boolean): String? =
    saveTemplate(session.form, title, description, toGlobal)

  override fun applyTemplateUpdate(
    addedQuestions: List<EditorQuestion>,
    removedQuestionKeys: Set<String>,
  ) {
    if (addedQuestions.isEmpty() && removedQuestionKeys.isEmpty()) return
    val diff = session.uiState.templateUpdateDiff
    session.mutateForm {
      it.withTemplateUpdate(
        addedQuestions = addedQuestions,
        removedQuestionKeys = removedQuestionKeys,
        keys = keys,
        templateId = diff?.templateId,
        templateVersion = diff?.templateVersion,
      )
    }
  }
}
