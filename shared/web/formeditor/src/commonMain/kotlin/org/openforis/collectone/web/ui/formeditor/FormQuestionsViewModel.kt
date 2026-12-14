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

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSection
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.MediaSource
import org.openforis.collectone.app.domain.model.editor.QuestionKeyAllocator
import org.openforis.collectone.app.domain.model.editor.structure.assigningSection
import org.openforis.collectone.app.domain.model.editor.structure.branchKeys
import org.openforis.collectone.app.domain.model.editor.structure.defaultChoices
import org.openforis.collectone.app.domain.model.editor.structure.duplicateOf
import org.openforis.collectone.app.domain.model.editor.structure.duplicatingBranch
import org.openforis.collectone.app.domain.model.editor.structure.duplicatingSection
import org.openforis.collectone.app.domain.model.editor.structure.insertIndexFor
import org.openforis.collectone.app.domain.model.editor.structure.insertingQuestion
import org.openforis.collectone.app.domain.model.editor.structure.insertingSection
import org.openforis.collectone.app.domain.model.editor.structure.movingQuestion
import org.openforis.collectone.app.domain.model.editor.structure.movingQuestionTo
import org.openforis.collectone.app.domain.model.editor.structure.movingSection
import org.openforis.collectone.app.domain.model.editor.structure.newQuestion
import org.openforis.collectone.app.domain.model.editor.structure.newSectionId
import org.openforis.collectone.app.domain.model.editor.structure.questionsWithout
import org.openforis.collectone.app.domain.model.editor.structure.removingQuestion
import org.openforis.collectone.app.domain.model.editor.structure.removingSection
import org.openforis.collectone.app.domain.model.editor.structure.retypingQuestion
import org.openforis.collectone.app.domain.model.editor.withDecimalPlaces
import org.openforis.collectone.app.domain.model.editor.withDefaultRelevance
import org.openforis.collectone.app.domain.model.editor.withDefaultSectionRelevance
import org.openforis.collectone.app.domain.model.editor.withValidation
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.ui.text.EditorDefaultNames

/**
 * ViewModel for editing the questions and sections of one Form in [draftEditing]: inserting,
 * duplicating, reordering, retyping, and editing properties, selection transitions, and display
 * logic.
 */
class FormQuestionsViewModel(
  private val formKey: String,
  private val draftEditing: SurveyDraftEditingRepository,
  private val libraryFlow: StateFlow<FormLanguageContext>,
  private val defaultNames: () -> EditorDefaultNames = { EditorDefaultNames.ENGLISH },
  private val coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), QuestionActions, SectionActions {

  private val keys = QuestionKeyAllocator(nextId = draftEditing.form(formKey).questions.size + 1)

  private val currentForm
    get() = draftEditing.form(formKey)

  private val selectedKey
    get() = draftEditing.formEditing(formKey).selectedKey

  override fun addQuestion(type: EditorQuestionType, atIndex: Int?) {
    addQuestion(type, atIndex, sectionId = null, afterSectionId = null)
  }

  override fun addQuestion(
    type: EditorQuestionType,
    atIndex: Int?,
    sectionId: String?,
    afterSectionId: String?,
  ) {
    val form = currentForm
    val question = form.newQuestion(type, defaultNames().question(type), keys, atIndex, sectionId)
    val key = question.key
    val insertAt = form.insertIndexFor(atIndex, selectedKey)
    draftEditing.mutateForm(formKey, selectAfter = { key }) {
      it.insertingQuestion(question, insertAt, afterSectionId = afterSectionId)
    }
  }

  override fun duplicateQuestion(key: String) {
    val form = currentForm
    val index = form.indexOf(key)
    if (index < 0) return
    val copy = form.duplicateOf(form.questions[index], keys)
    draftEditing.mutateForm(formKey, selectAfter = { copy.key }) {
      it.insertingQuestion(copy, index + 1)
    }
  }

  override fun duplicateQuestionBranch(key: String) {
    val branchKeys = currentForm.branchKeys(key)
    if (branchKeys.size <= 1) {
      duplicateQuestion(key)
      return
    }
    var firstCopyKey: String? = null
    draftEditing.mutateForm(formKey, selectAfter = { firstCopyKey }) { form ->
      val (duplicated, firstKey) = form.duplicatingBranch(branchKeys, keys)
      firstCopyKey = firstKey
      duplicated
    }
  }

  override fun deleteQuestion(key: String) {
    val form = currentForm
    val index = form.indexOf(key)
    if (index < 0) return
    val remaining = form.questionsWithout(setOf(key))
    val currentSelected = selectedKey
    val nextSelectedKey =
      if (currentSelected == key) {
        remaining.getOrNull(index.coerceAtMost(remaining.lastIndex))?.key
      } else {
        currentSelected
      }
    draftEditing.mutateForm(formKey, selectAfter = { nextSelectedKey }) { it.removingQuestion(key) }
  }

  override fun moveQuestion(key: String, delta: Int) {
    val form = currentForm
    val index = form.indexOf(key)
    if (index < 0 || index + delta !in form.questions.indices) return
    draftEditing.mutateForm(formKey) { it.movingQuestion(index, delta) }
  }

  override fun moveQuestionTo(key: String, targetIndex: Int, targetSectionId: String?) {
    val fromIndex = currentForm.indexOf(key)
    if (fromIndex < 0) return
    draftEditing.mutateForm(formKey) {
      it.movingQuestionTo(fromIndex, targetIndex, targetSectionId)
    }
  }

  override fun updateQuestion(key: String, transform: (EditorQuestion) -> EditorQuestion) =
    draftEditing.updateFormQuestion(formKey, key, transform)

  override fun updateQuestionLabel(key: String, label: String) {
    val library = libraryFlow.value
    val activeLang = draftEditing.activeLanguage(formKey, library)
    val defaultLang = draftEditing.defaultLanguage(library)
    updateQuestion(key) { it.withLabelIn(activeLang, defaultLang, label) }
  }

  override fun updateQuestionHint(key: String, hint: String) {
    val library = libraryFlow.value
    val activeLang = draftEditing.activeLanguage(formKey, library)
    val defaultLang = draftEditing.defaultLanguage(library)
    updateQuestion(key) { it.withHintIn(activeLang, defaultLang, hint) }
  }

  override fun changeType(key: String, type: EditorQuestionType) =
    draftEditing.mutateForm(formKey) { it.retypingQuestion(key, type, ::defaultChoices) }

  override fun updateCapture(key: String, capture: GeometryCapture) =
    updateQuestion(key) { it.copy(capture = capture) }

  override fun updateMediaSource(key: String, source: MediaSource) =
    updateQuestion(key) { it.copy(mediaSource = source) }

  override fun updateDecimalPlaces(key: String, decimalPlaces: Int) =
    updateQuestion(key) { it.withDecimalPlaces(decimalPlaces) }

  override fun setUseAsLabel(key: String, enabled: Boolean) =
    draftEditing.mutateForm(formKey) { form -> form.withLabelQuestion(if (enabled) key else null) }

  override fun updateValidation(key: String, transform: (EditorValidation) -> EditorValidation) =
    updateQuestion(key) { it.withValidation(transform) }

  override fun enableRelevance(key: String) =
    draftEditing.mutateForm(formKey) {
      it.withDefaultRelevance(key, draftEditing.datasetsForForm(formKey))
    }

  override fun disableRelevance(key: String) = updateQuestion(key) { it.copy(relevance = null) }

  // --- Sections ---

  override fun selectSection(sectionId: String?) {
    draftEditing.updateFormEditing(formKey) {
      it.copy(selectedSectionId = sectionId, selectedKey = null)
    }
  }

  override fun duplicateSection(sectionId: String) {
    if (currentForm.section(sectionId) == null) return
    var newSecId = ""
    draftEditing.mutateForm(formKey) { form ->
      val duplicated = form.duplicatingSection(sectionId, keys)
      if (duplicated != null) {
        newSecId = duplicated.second
        duplicated.first
      } else {
        form
      }
    }
    if (newSecId.isNotEmpty()) {
      selectSection(newSecId)
    }
  }

  override fun addSection(
    title: String,
    repeatable: Boolean,
    atIndex: Int?,
    afterSectionId: String?,
  ): String {
    val newId = currentForm.newSectionId()
    val newSection = EditorSection(id = newId, title = title, repeatable = repeatable)
    val currentSelected = selectedKey
    draftEditing.mutateForm(formKey) { form ->
      form.insertingSection(
        newSection = newSection,
        atIndex = atIndex,
        selectedKey = currentSelected,
        afterSectionId = afterSectionId,
      )
    }
    return newId
  }

  override fun updateSection(sectionId: String, transform: (EditorSection) -> EditorSection) =
    draftEditing.mutateForm(formKey) { form ->
      form.copy(sections = form.sections.map { if (it.id == sectionId) transform(it) else it })
    }

  override fun deleteSection(sectionId: String) =
    draftEditing.mutateForm(formKey) { it.removingSection(sectionId) }

  override fun setQuestionSection(questionIndex: Int, sectionId: String) {
    val targetKey = currentForm.questions.getOrNull(questionIndex)?.key ?: return
    setQuestionSection(targetKey, sectionId)
  }

  override fun setQuestionSection(key: String, sectionId: String) =
    draftEditing.mutateForm(formKey) { form -> form.assigningSection(key, sectionId) }

  override fun moveSection(sectionId: String, delta: Int) =
    draftEditing.mutateForm(formKey) { form -> form.movingSection(sectionId, delta) }

  override fun enableSectionRelevance(sectionId: String) =
    draftEditing.mutateForm(formKey) {
      it.withDefaultSectionRelevance(sectionId, draftEditing.datasetsForForm(formKey))
    }

  override fun disableSectionRelevance(sectionId: String) =
    updateSection(sectionId) { it.copy(relevance = null) }

  /** Cancels this ViewModel's coroutine scope when used outside a ViewModelStore. */
  fun close() = coroutineScope.cancel()
}
