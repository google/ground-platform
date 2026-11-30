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
package org.openforis.collectone.v2.web.ui.formeditor

import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorSection
import org.openforis.collectone.v2.app.domain.model.editor.EditorValidation
import org.openforis.collectone.v2.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.v2.app.domain.model.editor.MediaSource
import org.openforis.collectone.v2.app.domain.model.editor.QuestionKeyAllocator
import org.openforis.collectone.v2.app.domain.model.editor.assigningSection
import org.openforis.collectone.v2.app.domain.model.editor.branchKeys
import org.openforis.collectone.v2.app.domain.model.editor.defaultChoices
import org.openforis.collectone.v2.app.domain.model.editor.duplicateOf
import org.openforis.collectone.v2.app.domain.model.editor.duplicatingBranch
import org.openforis.collectone.v2.app.domain.model.editor.duplicatingSection
import org.openforis.collectone.v2.app.domain.model.editor.insertIndexFor
import org.openforis.collectone.v2.app.domain.model.editor.insertingQuestion
import org.openforis.collectone.v2.app.domain.model.editor.insertingSection
import org.openforis.collectone.v2.app.domain.model.editor.movingQuestion
import org.openforis.collectone.v2.app.domain.model.editor.movingQuestionTo
import org.openforis.collectone.v2.app.domain.model.editor.movingSection
import org.openforis.collectone.v2.app.domain.model.editor.newQuestion
import org.openforis.collectone.v2.app.domain.model.editor.newSectionId
import org.openforis.collectone.v2.app.domain.model.editor.questionsWithout
import org.openforis.collectone.v2.app.domain.model.editor.removingQuestion
import org.openforis.collectone.v2.app.domain.model.editor.removingSection
import org.openforis.collectone.v2.app.domain.model.editor.retypingQuestion
import org.openforis.collectone.v2.app.domain.model.editor.withDecimalPlaces
import org.openforis.collectone.v2.app.domain.model.editor.withDefaultRelevance
import org.openforis.collectone.v2.app.domain.model.editor.withDefaultSectionRelevance
import org.openforis.collectone.v2.app.domain.model.editor.withValidation
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames

/**
 * [QuestionActions] and [SectionActions] of the Form editor: inserting, duplicating, reordering,
 * retyping, and editing questions and sections, applied to the Form of [session].
 *
 * Structural transforms come from `FormStructureEdits.kt`; this handler resolves selection
 * transitions, localized label/hint edits, and default relevance/validation settings around them.
 */
internal class FormQuestionHandler(
  private val session: FormDraftSession,
  private val keys: QuestionKeyAllocator,
  private val defaultNames: () -> EditorDefaultNames,
) : QuestionActions, SectionActions {

  override fun addQuestion(type: EditorQuestionType, atIndex: Int?) {
    addQuestion(type, atIndex, sectionId = null, afterSectionId = null)
  }

  override fun addQuestion(
    type: EditorQuestionType,
    atIndex: Int?,
    sectionId: String?,
    afterSectionId: String?,
  ) {
    val form = session.form
    val question = form.newQuestion(type, defaultNames().question(type), keys, atIndex, sectionId)
    val key = question.key
    // Without an explicit position, a new question goes right after the selected one.
    val insertAt = form.insertIndexFor(atIndex, session.selectedKey)
    session.mutateForm(selectAfter = { key }) {
      it.insertingQuestion(question, insertAt, afterSectionId = afterSectionId)
    }
  }

  override fun duplicateQuestion(key: String) {
    val form = session.form
    val index = form.indexOf(key)
    if (index < 0) return
    val original = form.questions[index]
    val copy = form.duplicateOf(original, keys)
    session.mutateForm(selectAfter = { copy.key }) { it.insertingQuestion(copy, index + 1) }
  }

  override fun duplicateQuestionBranch(key: String) {
    val branchKeys = session.form.branchKeys(key)
    if (branchKeys.size <= 1) {
      duplicateQuestion(key)
      return
    }
    var firstCopyKey: String? = null
    session.mutateForm(selectAfter = { firstCopyKey }) { currentForm ->
      val (duplicated, firstKey) = currentForm.duplicatingBranch(branchKeys, keys)
      firstCopyKey = firstKey
      duplicated
    }
  }

  override fun deleteQuestion(key: String) {
    val form = session.form
    val index = form.indexOf(key)
    if (index < 0) return
    val remaining = form.questionsWithout(setOf(key))
    // Deleting the selected question selects the one that takes its place (or the new last one).
    val nextSelectedKey =
      if (session.selectedKey == key) {
        remaining.getOrNull(index.coerceAtMost(remaining.lastIndex))?.key
      } else {
        session.selectedKey
      }
    session.mutateForm(selectAfter = { nextSelectedKey }) { it.removingQuestion(key) }
  }

  override fun moveQuestion(key: String, delta: Int) {
    val form = session.form
    val index = form.indexOf(key)
    if (index < 0 || index + delta !in form.questions.indices) return
    session.mutateForm { it.movingQuestion(index, delta) }
  }

  override fun moveQuestionTo(key: String, targetIndex: Int, targetSectionId: String?) {
    val fromIndex = session.form.indexOf(key)
    if (fromIndex < 0) return
    session.mutateForm { it.movingQuestionTo(fromIndex, targetIndex, targetSectionId) }
  }

  override fun updateQuestion(key: String, transform: (EditorQuestion) -> EditorQuestion) =
    session.updateQuestion(key, transform)

  override fun updateQuestionLabel(key: String, label: String) {
    val state = session.uiState
    updateQuestion(key) { it.withLabelIn(state.activeLanguage, state.defaultLanguage, label) }
  }

  override fun updateQuestionHint(key: String, hint: String) {
    val state = session.uiState
    updateQuestion(key) { it.withHintIn(state.activeLanguage, state.defaultLanguage, hint) }
  }

  override fun changeType(key: String, type: EditorQuestionType) = session.mutateForm {
    it.retypingQuestion(key, type, ::defaultChoices)
  }

  override fun updateCapture(key: String, capture: GeometryCapture) =
    updateQuestion(key) { it.copy(capture = capture) }

  override fun updateMediaSource(key: String, source: MediaSource) =
    updateQuestion(key) { it.copy(mediaSource = source) }

  override fun updateDecimalPlaces(key: String, decimalPlaces: Int) =
    updateQuestion(key) { it.withDecimalPlaces(decimalPlaces) }

  override fun updateValidation(key: String, transform: (EditorValidation) -> EditorValidation) =
    updateQuestion(key) { it.withValidation(transform) }

  override fun enableRelevance(key: String) = session.mutateForm {
    it.withDefaultRelevance(key, session.datasets)
  }

  override fun disableRelevance(key: String) = updateQuestion(key) { it.copy(relevance = null) }

  // --- Sections ---

  override fun selectSection(sectionId: String?) = session.selectSection(sectionId)

  override fun duplicateSection(sectionId: String) {
    if (session.form.section(sectionId) == null) return
    var newSecId = ""
    session.mutateForm { currentForm ->
      val duplicated = currentForm.duplicatingSection(sectionId, keys)
      if (duplicated != null) {
        newSecId = duplicated.second
        duplicated.first
      } else {
        currentForm
      }
    }
    if (newSecId.isNotEmpty()) {
      session.selectSection(newSecId)
    }
  }

  override fun addSection(
    title: String,
    repeatable: Boolean,
    atIndex: Int?,
    afterSectionId: String?,
  ): String {
    val newId = session.observedForm.newSectionId()
    val newSection = EditorSection(id = newId, title = title, repeatable = repeatable)
    val selectedKey = session.selectedKey
    session.mutateForm { form ->
      form.insertingSection(
        newSection = newSection,
        atIndex = atIndex,
        selectedKey = selectedKey,
        afterSectionId = afterSectionId,
      )
    }
    return newId
  }

  override fun updateSection(sectionId: String, transform: (EditorSection) -> EditorSection) =
    session.mutateForm { form ->
      form.copy(sections = form.sections.map { if (it.id == sectionId) transform(it) else it })
    }

  override fun deleteSection(sectionId: String) = session.mutateForm {
    it.removingSection(sectionId)
  }

  override fun setQuestionSection(questionIndex: Int, sectionId: String) {
    val targetKey = session.observedForm.questions.getOrNull(questionIndex)?.key ?: return
    setQuestionSection(targetKey, sectionId)
  }

  override fun setQuestionSection(key: String, sectionId: String) = session.mutateForm { form ->
    form.assigningSection(key, sectionId)
  }

  override fun moveSection(sectionId: String, delta: Int) = session.mutateForm { form ->
    form.movingSection(sectionId, delta)
  }

  override fun enableSectionRelevance(sectionId: String) = session.mutateForm {
    it.withDefaultSectionRelevance(sectionId, session.datasets)
  }

  override fun disableSectionRelevance(sectionId: String) =
    updateSection(sectionId) { it.copy(relevance = null) }
}
