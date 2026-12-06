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
import org.openforis.collectone.web.domain.model.editor.SurveyEditorMutation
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

internal fun SurveyDraftEditingRepository.updateFormEditing(
  formKey: String,
  transform: (FormEditingState) -> FormEditingState,
) {
  update { s ->
    val current = s.forms[formKey] ?: FormEditingState()
    s.copy(forms = s.forms + (formKey to transform(current)))
  }
}

/**
 * Applies [transform] to Form [formKey] and records the resulting [SurveyEditorMutation] on that
 * Form's undo history, selecting the question returned by [selectAfter]. Ignored while read-only or
 * when [transform] changes nothing.
 */
internal fun SurveyDraftEditingRepository.mutateForm(
  formKey: String,
  selectAfter: (EditorForm) -> String? = { formEditing(formKey).selectedKey },
  transform: (EditorForm) -> EditorForm,
) {
  if (isReadOnly) return
  val selectedBefore = formEditing(formKey).selectedKey
  val beforeDraft = draft
  val beforeForm = beforeDraft.forms.firstOrNull { it.key == formKey }?.form ?: return
  val updatedForm = transform(beforeForm).withModificationFrom(beforeForm)
  if (updatedForm == beforeForm) return
  edit { it.copy(draft = it.draft.withForm(formKey) { updatedForm }) }
  val afterDraft = draft
  val afterForm = afterDraft.forms.firstOrNull { it.key == formKey }?.form ?: updatedForm
  val resolvedSelectedAfter = selectAfter(afterForm)?.takeIf { afterForm.indexOf(it) >= 0 }
  val mutation =
    SurveyEditorMutation.between(
      before = beforeDraft,
      after = afterDraft,
      formKey = formKey,
      selectedQuestionKeyBefore = selectedBefore,
      selectedQuestionKeyAfter = resolvedSelectedAfter,
    )
  updateFormEditing(formKey) { s ->
    s.copy(
      selectedKey = resolvedSelectedAfter,
      undoRedo = if (mutation != null) s.undoRedo.record(mutation) else s.undoRedo,
    )
  }
}

/**
 * Applies [transform] to the survey draft on behalf of Form [formKey], for Form settings stored
 * outside the Form itself (such as the label of the dataset it adds to), and records the resulting
 * [SurveyEditorMutation] on that Form's undo history. Ignored while read-only or when [transform]
 * changes nothing.
 */
internal fun SurveyDraftEditingRepository.mutateDraftForForm(
  formKey: String,
  transform: (SurveyEditorDraft) -> SurveyEditorDraft,
) {
  if (isReadOnly) return
  val selectedKey = formEditing(formKey).selectedKey
  val beforeDraft = draft
  edit { it.copy(draft = transform(it.draft)) }
  val mutation =
    SurveyEditorMutation.between(
      before = beforeDraft,
      after = draft,
      formKey = formKey,
      selectedQuestionKeyBefore = selectedKey,
      selectedQuestionKeyAfter = selectedKey,
    ) ?: return
  updateFormEditing(formKey) { s -> s.copy(undoRedo = s.undoRedo.record(mutation)) }
}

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

/**
 * Records a mutation of the enclosing [SurveyEditorDraft] that was initiated outside the Form
 * editor (for example switching save-to mode or creating/unlinking a linked dataset).
 */
internal fun SurveyDraftEditingRepository.recordExternalFormMutation(
  formKey: String,
  before: SurveyEditorDraft,
  after: SurveyEditorDraft,
) {
  if (isReadOnly) return
  val formBefore = before.forms.firstOrNull { it.key == formKey }?.form ?: form(formKey)
  val formAfter = after.forms.firstOrNull { it.key == formKey }?.form ?: form(formKey)
  val selected = formEditing(formKey).selectedKey
  val selectedBefore = selected?.takeIf { formBefore.indexOf(it) >= 0 }
  val selectedAfter = selected?.takeIf { formAfter.indexOf(it) >= 0 }
  val mutation =
    SurveyEditorMutation.between(
      before = before,
      after = after,
      formKey = formKey,
      selectedQuestionKeyBefore = selectedBefore,
      selectedQuestionKeyAfter = selectedAfter,
    ) ?: return
  updateFormEditing(formKey) {
    it.copy(selectedKey = selectedAfter, undoRedo = it.undoRedo.record(mutation))
  }
}
