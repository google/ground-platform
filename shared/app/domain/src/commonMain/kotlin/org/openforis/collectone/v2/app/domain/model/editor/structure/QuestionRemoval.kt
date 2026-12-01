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

// The Form editor's structural edits (inserting, copying, moving, retyping, and removing questions
// and sections) as functions of the Form, so FormEditorViewModel only decides what to select and
// records the result for undo. They're pure apart from the key counter they're given.

/**
 * [EditorForm.questions] without [keys], with display logic and validation refs that tested them
 * removed.
 */
fun EditorForm.questionsWithout(keys: Set<String>): List<EditorQuestion> =
  questions
    .filterNot { it.key in keys }
    .map { q ->
      val updatedValidation =
        q.validation?.let { v ->
          val cleaned =
            v.copy(
              comparison = v.comparison?.takeIf { it.targetQuestionKey !in keys },
              distanceReferenceQuestionKey =
                if (v.distanceReferenceQuestionKey in keys) "" else v.distanceReferenceQuestionKey,
              condition = v.condition?.takeIf { it.sourceQuestionKey !in keys },
            )
          cleaned.takeIf {
            it != org.openforis.collectone.v2.app.domain.model.editor.EditorValidation()
          }
        }
      q.copy(
        relevance = q.relevance?.takeIf { it.sourceQuestionKey !in keys },
        requiredCondition = q.requiredCondition?.takeIf { it.sourceQuestionKey !in keys },
        validation = updatedValidation,
      )
    }

private fun EditorForm.deletedQuestionsWith(removed: List<EditorQuestion>): List<EditorQuestion> {
  if (removed.isEmpty()) return deletedQuestions
  val existingKeys = deletedQuestions.mapTo(mutableSetOf()) { it.key }
  val existingNames = deletedQuestions.mapTo(mutableSetOf()) { it.name }
  val newlyDeleted =
    removed
      .filter { it.key !in existingKeys && it.name !in existingNames }
      .map { it.copy(isDeleted = true, relevance = null, parentQuestionKey = "") }
  return deletedQuestions + newlyDeleted
}

/**
 * This Form without questions [keys]: removed questions are retained in [deletedQuestions] with
 * [EditorQuestion.isDeleted] set so existing data and schema fields are preserved, while display
 * logic of questions and sections that tested them is removed (so a section that depended on one is
 * always shown again), as are save-to references.
 */
fun EditorForm.withoutQuestions(keys: Set<String>): EditorForm =
  copy(
    questions = questionsWithout(keys),
    deletedQuestions = deletedQuestionsWith(questions.filter { it.key in keys }),
    sections =
      sections.map {
        if (it.relevance?.sourceQuestionKey in keys) it.copy(relevance = null) else it
      },
    saveTo = keys.fold(saveTo) { saveTo, key -> saveTo.withoutQuestion(key) },
  )

/**
 * Soft-deletes question [key], recording it in [deletedQuestions] with [EditorQuestion.isDeleted]
 * set, clearing dependent question and section display logic and save-to bindings, and keeping
 * empty section anchors aligned with the remaining questions.
 */
fun EditorForm.removingQuestion(key: String): EditorForm {
  val removedIndex = indexOf(key)
  if (removedIndex < 0) return this
  val removedQuestion = questions[removedIndex]
  val oldSectionId = removedQuestion.sectionId
  val remaining = questionsWithout(setOf(key))
  val updatedSections = sections.map { rawSec ->
    val sec =
      if (rawSec.relevance?.sourceQuestionKey == key) rawSec.copy(relevance = null) else rawSec
    val anchor = sec.insertAtIndex
    when {
      sec.id == oldSectionId && remaining.none { it.sectionId == oldSectionId } ->
        sec.copy(insertAtIndex = removedIndex)
      anchor != null && anchor > removedIndex -> sec.copy(insertAtIndex = anchor - 1)
      else -> sec
    }
  }
  return copy(
    questions = remaining,
    deletedQuestions = deletedQuestionsWith(listOf(removedQuestion)),
    sections = updatedSections,
    saveTo = saveTo.withoutQuestion(key),
  )
}

/**
 * This Form without section [sectionId]. Its questions, including deleted ones, stay in the Form
 * outside any section.
 */
fun EditorForm.removingSection(sectionId: String): EditorForm =
  copy(
    sections = sections.filterNot { it.id == sectionId },
    questions = questions.map { q -> if (q.sectionId == sectionId) q.copy(sectionId = "") else q },
    deletedQuestions =
      deletedQuestions.map { q -> if (q.sectionId == sectionId) q.copy(sectionId = "") else q },
  )
