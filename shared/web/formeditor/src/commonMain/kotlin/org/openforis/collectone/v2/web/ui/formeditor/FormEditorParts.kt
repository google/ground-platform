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

import kotlin.time.Clock
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.model.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.QuestionKeyAllocator
import org.openforis.collectone.v2.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames

/**
 * The parts of a Form editor: its [session] and one handler per group of user intents, all changing
 * the Form through that session. [FormEditorViewModel] delegates each of its action interfaces to
 * the matching part.
 */
internal class FormEditorParts(
  val session: FormEditorSession,
  libraryFlow: StateFlow<FormLibraryContext>,
  addOrganizationConcept: (LibraryConcept) -> String?,
  searchConcepts: SearchConceptsUseCase,
  saveTemplate:
    (form: EditorForm, title: String, description: String, toGlobal: Boolean) -> String?,
  createDatasetForChoiceQuestion: ((questionIndex: Int, kind: DatasetKind) -> Unit)?,
  defaultNames: () -> EditorDefaultNames,
  clock: Clock,
) {
  private val keys = QuestionKeyAllocator(nextId = session.observedForm.questions.size + 1)

  val preview = FormPreviewHandler(session, clock)

  val selection = FormSelectionHandler(session, preview)

  val settings = FormSettingsHandler(session)

  /** Questions and sections. */
  val questions = FormQuestionHandler(session, keys, defaultNames)

  val statusRules = FormStatusRuleHandler(session)

  val saveTo = FormSaveToHandler(session)

  val conceptLinks =
    FormConceptLinkHandler(
      session,
      session.conceptLinkState,
      libraryFlow,
      searchConcepts,
      addOrganizationConcept,
    )

  val choices = FormChoiceHandler(session, createDatasetForChoiceQuestion)

  val templates = FormTemplateHandler(session, keys, saveTemplate)
}
