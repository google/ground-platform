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
 * Moves the question at [index] by [delta] positions; it joins the section of the neighbor it lands
 * next to (the one it passed). [index] + [delta] must be a valid index.
 */
fun EditorForm.movingQuestion(index: Int, delta: Int): EditorForm {
  val target = index + delta
  val list = questions.toMutableList()
  val item = list.removeAt(index)
  val targetNeighborSectionId =
    when {
      target > 0 && delta > 0 -> list[target - 1].sectionId
      target < list.size && delta < 0 -> list[target].sectionId
      target > 0 -> list[target - 1].sectionId
      target < list.size -> list[target].sectionId
      else -> ""
    }
  list.add(target, item.copy(sectionId = targetNeighborSectionId))
  val updatedSections = sections.map { sec ->
    if (sec.id == targetNeighborSectionId && sec.insertAtIndex != null) {
      sec.copy(insertAtIndex = null)
    } else {
      sec
    }
  }
  return copy(questions = list, sections = updatedSections)
}

/**
 * Drops the question at [fromIndex] at [targetIndex] (an index in the list without it), as the flow
 * canvas's drag and drop does.
 *
 * The question joins [targetSectionId], or when that's `null` the section of the question before
 * the drop point (else after it). Dropped into a section, it's clamped inside that section's run of
 * questions so sections stay contiguous; dropped outside every section (`""`), a drop inside a
 * section's run snaps to the run's nearer edge.
 */
fun EditorForm.movingQuestionTo(
  fromIndex: Int,
  targetIndex: Int,
  targetSectionId: String?,
): EditorForm {
  val list = questions.toMutableList()
  val item = list.removeAt(fromIndex)
  val newSectionId =
    targetSectionId
      ?: run {
        val target = targetIndex.coerceIn(0, list.size)
        when {
          target > 0 -> list[target - 1].sectionId
          target < list.size -> list[target].sectionId
          else -> item.sectionId
        }
      }
  val finalIndex =
    if (newSectionId.isNotEmpty()) {
      val sectionIndices = list.indices.filter { list[it].sectionId == newSectionId }
      if (sectionIndices.isNotEmpty()) {
        targetIndex.coerceIn(sectionIndices.first(), sectionIndices.last() + 1)
      } else {
        targetIndex.coerceIn(0, list.size)
      }
    } else {
      list.snapOutOfSection(targetIndex.coerceIn(0, list.size))
    }
  list.add(finalIndex.coerceIn(0, list.size), item.copy(sectionId = newSectionId))
  val updatedSections = sections.map { sec ->
    if (sec.id == newSectionId && sec.insertAtIndex != null) {
      sec.copy(insertAtIndex = null)
    } else {
      sec
    }
  }
  return copy(questions = list, sections = updatedSections)
}

/**
 * [index], or the nearer edge of the section run it falls strictly inside (ties go to the start),
 * so an unsectioned question is never dropped between two questions of one section.
 */
internal fun List<EditorQuestion>.snapOutOfSection(index: Int): Int {
  if (index !in indices) return index
  val neighborSectionId = this[index].sectionId
  if (neighborSectionId.isEmpty()) return index
  val sectionIndices = indices.filter { this[it].sectionId == neighborSectionId }
  val firstIdx = sectionIndices.first()
  val lastIdx = sectionIndices.last()
  if (index <= firstIdx || index > lastIdx) return index
  return if (index - firstIdx <= lastIdx + 1 - index) firstIdx else lastIdx + 1
}

/**
 * Moves question [key] into section [sectionId] (or out of every section when blank), keeping
 * sections contiguous: it lands at the nearer edge of the section's questions (staying where it is
 * when the section is still empty), or, leaving a section, just before or after it.
 */
fun EditorForm.assigningSection(key: String, sectionId: String): EditorForm {
  val index = indexOf(key)
  if (index < 0 || questions[index].sectionId == sectionId) return this
  if (sectionId.isNotEmpty() && section(sectionId) == null) return this
  return movingQuestionTo(index, index, sectionId)
}

/**
 * Moves all of section [sectionId]'s questions by [delta] blocks (negative = earlier), where a
 * block is a question outside every section or all the questions of another section, so sections
 * move past each other as a whole and stay contiguous. Unchanged when the section is empty or
 * already first / last.
 */
fun EditorForm.movingSection(sectionId: String, delta: Int): EditorForm {
  val blocks = mutableListOf<MutableList<EditorQuestion>>()
  questions.forEach { q ->
    val last = blocks.lastOrNull()
    if (q.sectionId.isNotEmpty() && last != null && last.first().sectionId == q.sectionId) {
      last += q
    } else {
      blocks += mutableListOf(q)
    }
  }
  val from = blocks.indexOfFirst { it.first().sectionId == sectionId }
  val to = from + delta
  if (from < 0 || delta == 0 || to !in blocks.indices) return this
  val block = blocks.removeAt(from)
  blocks.add(to, block)
  return copy(questions = blocks.flatten())
}
