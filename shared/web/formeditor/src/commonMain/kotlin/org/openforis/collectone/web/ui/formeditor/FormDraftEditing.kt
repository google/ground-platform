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
package org.openforis.collectone.web.ui.formeditor

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.openforis.collectone.app.domain.exporter.toEditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.withForm
import org.openforis.collectone.app.domain.model.editor.withModificationFrom
import org.openforis.collectone.web.domain.model.editor.FormEditingState
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository

private val emptyForm = EditorForm(formId = "", title = "", questions = emptyList())

internal fun SurveyDraftEditingRepository.form(formKey: String): EditorForm =
  draft.forms.firstOrNull { it.key == formKey }?.form ?: emptyForm

internal fun SurveyDraftEditingRepository.datasetsForForm(formKey: String): List<EditorDataset> =
  if (this is StandaloneSurveyDraftEditingRepository && this.formKey == formKey) {
    standaloneDatasets
  } else {
    val current = draft
    current.datasets.map { it.toEditorDataset(formKey, current.forms) }
  }

internal fun SurveyDraftEditingRepository.formEditing(formKey: String): FormEditingState =
  session.value.forms[formKey] ?: FormEditingState()

internal fun SurveyDraftEditingRepository.observeFormEditing(
  formKey: String
): Flow<FormEditingState> =
  session.map { it.forms[formKey] ?: FormEditingState() }.distinctUntilChanged()

internal fun SurveyDraftEditingRepository.activeLanguage(
  formKey: String,
  library: FormLibraryContext,
): String {
  val defaultLang = library.language.ifBlank { "en" }
  return formEditing(formKey).selectedLanguage?.takeIf { it in library.supportedLanguages }
    ?: defaultLang
}

internal fun SurveyDraftEditingRepository.defaultLanguage(library: FormLibraryContext): String =
  library.language.ifBlank { "en" }

/**
 * Applies [transform] to Form [formKey] and atomically records the resulting mutation on that
 * Form's undo history, selecting the question returned by [selectAfter]. Ignored while read-only or
 * when [transform] changes nothing.
 */
internal fun SurveyDraftEditingRepository.mutateForm(
  formKey: String,
  selectAfter: (EditorForm) -> String? = { formEditing(formKey).selectedKey },
  transform: (EditorForm) -> EditorForm,
) {
  editForForm(formKey, selectAfter = selectAfter) { edit ->
    val beforeForm =
      edit.draft.forms.firstOrNull { it.key == formKey }?.form ?: return@editForForm edit
    val updatedForm = transform(beforeForm).withModificationFrom(beforeForm)
    if (updatedForm == beforeForm) edit
    else edit.copy(draft = edit.draft.withForm(formKey) { updatedForm })
  }
}

/**
 * Applies [transform] to the survey draft on behalf of Form [formKey], for Form settings stored
 * outside the Form itself (such as the label of the dataset it adds to), and atomically records the
 * resulting mutation on that Form's undo history. Ignored while read-only or when [transform]
 * changes nothing.
 */
internal fun SurveyDraftEditingRepository.mutateDraftForForm(
  formKey: String,
  transform: (SurveyEditorDraft) -> SurveyEditorDraft,
) = editForForm(formKey) { it.copy(draft = transform(it.draft)) }

/** Replaces question [key] in Form [formKey] with [transform] of it. */
internal fun SurveyDraftEditingRepository.updateFormQuestion(
  formKey: String,
  key: String,
  transform: (EditorQuestion) -> EditorQuestion,
) =
  mutateForm(formKey) { form ->
    form.copy(questions = form.questions.map { if (it.key == key) transform(it) else it })
  }

/** Replaces choice [index] of question [key] in Form [formKey] with [transform] of it. */
internal fun SurveyDraftEditingRepository.updateFormChoiceAt(
  formKey: String,
  key: String,
  index: Int,
  transform: (EditorChoice) -> EditorChoice,
) =
  updateFormQuestion(formKey, key) { q ->
    q.copy(choices = q.choices.mapIndexed { i, c -> if (i == index) transform(c) else c })
  }
