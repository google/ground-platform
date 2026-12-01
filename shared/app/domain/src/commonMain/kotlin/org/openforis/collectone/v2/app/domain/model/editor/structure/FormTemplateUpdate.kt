/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.app.domain.model.editor.structure

import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.QuestionKeyAllocator

// The Form editor's structural edits (inserting, copying, moving, retyping, and removing questions
// and sections) as functions of the Form, so FormEditorViewModel only decides what to select and
// records the result for undo. They're pure apart from the key counter they're given.

/**
 * Applies an update of the template this Form was created from: removes [removedQuestionKeys] (with
 * the display logic and save-to settings that used them) and appends [addedQuestions] unsectioned,
 * renaming their keys and names where they clash with the questions kept. A blank name becomes
 * `field`.
 */
fun EditorForm.withTemplateUpdate(
  addedQuestions: List<EditorQuestion>,
  removedQuestionKeys: Set<String>,
  keys: QuestionKeyAllocator,
  templateId: String? = null,
  templateVersion: Int? = null,
): EditorForm {
  val withoutRemoved = withoutQuestions(removedQuestionKeys)
  val remaining = withoutRemoved.questions
  val takenKeys = withoutRemoved.allQuestions.map { it.key }.toMutableSet()
  val takenNames = withoutRemoved.allQuestions.map { it.name }.toMutableSet()
  val preparedAdditions = addedQuestions.map { q ->
    val newKey =
      if (q.key.isBlank() || q.key in takenKeys) keys.allocate { it.isBlank() || it in takenKeys }
      else q.key
    takenKeys += newKey
    val newName = uniqueName(nameStem(q.name).ifBlank { "field" }, takenNames)
    takenNames += newName
    q.copy(key = newKey, name = newName, sectionId = "")
  }
  val currentOrigin = withoutRemoved.templateOrigin
  val updatedOrigin =
    when {
      currentOrigin != null && templateVersion != null ->
        currentOrigin.copy(templateVersion = maxOf(currentOrigin.templateVersion, templateVersion))
      currentOrigin == null && templateId != null && templateVersion != null ->
        org.openforis.collectone.v2.app.domain.model.editor.TemplateOrigin(
          templateId = templateId,
          templateVersion = templateVersion,
          modified = true,
        )
      else -> currentOrigin
    }
  return withoutRemoved.copy(
    questions = remaining + preparedAdditions,
    templateOrigin = updatedOrigin,
  )
}
