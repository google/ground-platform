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

import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorSection
import org.openforis.collectone.v2.app.domain.model.editor.QuestionKeyAllocator

// The Form editor's structural edits (inserting, copying, moving, retyping, and removing questions
// and sections) as functions of the Form, so FormEditorViewModel only decides what to select and
// records the result for undo. They're pure apart from the key counter they're given.

/** The two options a new select question starts with. */
fun defaultChoices(): List<EditorChoice> =
  listOf(EditorChoice("option_1", "Option 1"), EditorChoice("option_2", "Option 2"))

/**
 * The section a question inserted at [atIndex] joins: that of the question it displaces, else that
 * of the question before it, else none (`""`). `null` [atIndex] (append) joins no section.
 */
fun EditorForm.sectionIdForInsertAt(atIndex: Int?): String =
  when {
    atIndex == null -> ""
    atIndex in questions.indices -> questions[atIndex].sectionId
    atIndex > 0 && atIndex - 1 in questions.indices -> questions[atIndex - 1].sectionId
    else -> ""
  }

/**
 * Question index where [section] begins in this Form's flow: the index of its first question when
 * populated, or its clamped [EditorSection.insertAtIndex] (defaulting to [EditorForm.questions]
 * size) while empty.
 */
fun EditorForm.sectionAnchorIndex(section: EditorSection): Int {
  val firstIdx = questions.indexOfFirst { it.sectionId == section.id }
  return if (firstIdx >= 0) firstIdx
  else (section.insertAtIndex ?: questions.size).coerceIn(0, questions.size)
}

/**
 * Inserts [question] at [insertAt], clearing [EditorSection.insertAtIndex] on the section it joins
 * and shifting the anchors of empty sections that sit after the insertion point. When
 * [afterSectionId] is given, empty sections up to and including [afterSectionId] at [insertAt] stay
 * before [question].
 */
fun EditorForm.insertingQuestion(
  question: EditorQuestion,
  insertAt: Int,
  afterSectionId: String? = null,
): EditorForm {
  val clampedAt = insertAt.coerceIn(0, questions.size)
  val pivotSectionPos =
    when {
      afterSectionId != null -> sections.indexOfFirst { it.id == afterSectionId }
      question.sectionId.isNotEmpty() && questions.none { it.sectionId == question.sectionId } ->
        sections.indexOfFirst { it.id == question.sectionId }
      else -> -1
    }
  val updatedSections = sections.mapIndexed { pos, sec ->
    val anchor = sec.insertAtIndex
    when {
      sec.id == question.sectionId && anchor != null -> sec.copy(insertAtIndex = null)
      anchor == null -> sec
      anchor > clampedAt -> sec.copy(insertAtIndex = anchor + 1)
      anchor == clampedAt && pos > pivotSectionPos -> sec.copy(insertAtIndex = anchor + 1)
      else -> sec
    }
  }
  val updatedQuestions = questions.toMutableList().apply { add(clampedAt, question) }
  return copy(questions = updatedQuestions, sections = updatedSections)
}

/**
 * Inserts an empty [newSection] at [atIndex] (snapped out of any existing contiguous section run),
 * or right after [selectedKey] (or its section) when [atIndex] is `null`, keeping [sections] in
 * flow order.
 */
fun EditorForm.insertingSection(
  newSection: EditorSection,
  atIndex: Int?,
  selectedKey: String? = null,
  afterSectionId: String? = null,
): EditorForm {
  val targetIndex =
    if (atIndex != null) {
      questions.snapOutOfSection(atIndex.coerceIn(0, questions.size))
    } else {
      val selectedIdx = selectedKey?.let(::indexOf) ?: -1
      if (selectedIdx >= 0) {
        val secId = questions[selectedIdx].sectionId
        if (secId.isNotEmpty()) questions.indexOfLast { it.sectionId == secId } + 1
        else selectedIdx + 1
      } else {
        questions.size
      }
    }
  val anchored = newSection.copy(insertAtIndex = targetIndex)
  val afterPos = afterSectionId?.let { id -> sections.indexOfFirst { it.id == id } } ?: -1
  val sectionPos =
    when {
      afterPos >= 0 -> afterPos + 1
      atIndex != null ->
        sections.indexOfFirst { sectionAnchorIndex(it) >= targetIndex }.takeIf { it >= 0 }
          ?: sections.size
      else ->
        sections.indexOfFirst { sectionAnchorIndex(it) > targetIndex }.takeIf { it >= 0 }
          ?: sections.size
    }
  return copy(sections = sections.toMutableList().apply { add(sectionPos, anchored) })
}

/**
 * A new question of [type] labeled [label] for this Form, with the next key from [keys], a name
 * unique in the Form made from the type's default prefix, the two placeholder choices for a select
 * question, and the default decimal places for a number. It belongs to [sectionId], or when that is
 * `null` to the section a question inserted at [atIndex] joins (see [sectionIdForInsertAt]). The
 * key is allocated before the name is chosen.
 */
fun EditorForm.newQuestion(
  type: EditorQuestionType,
  label: String,
  keys: QuestionKeyAllocator,
  atIndex: Int?,
  sectionId: String?,
): EditorQuestion {
  val key = keys.allocate { candidate -> allQuestions.any { it.key == candidate } }
  return EditorQuestion(
    key = key,
    name = uniqueName(nameStem(type.defaultNamePrefix), allQuestions.map { it.name }.toSet()),
    type = type,
    label = label,
    choices = if (type.hasChoices) defaultChoices() else emptyList(),
    decimalPlaces = if (type.isNumeric) EditorQuestion.DEFAULT_DECIMAL_PLACES else 0,
    sectionId = sectionId ?: sectionIdForInsertAt(atIndex),
  )
}

/**
 * Where a new question goes in [EditorForm.questions]: at [atIndex] (clamped to the list) when
 * given, otherwise right after question [selectedKey], or at the end when none is selected.
 */
fun EditorForm.insertIndexFor(atIndex: Int?, selectedKey: String?): Int {
  val selectedIndex = selectedKey?.let(::indexOf) ?: -1
  return when {
    atIndex != null -> atIndex.coerceIn(0, questions.size)
    selectedIndex >= 0 -> selectedIndex + 1
    else -> questions.size
  }
}
