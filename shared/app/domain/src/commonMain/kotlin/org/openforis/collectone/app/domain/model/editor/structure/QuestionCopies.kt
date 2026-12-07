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
package org.openforis.collectone.app.domain.model.editor.structure

import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.EditorValidation
import org.openforis.collectone.app.domain.model.editor.QuestionKeyAllocator

// The Form editor's structural edits (inserting, copying, moving, retyping, and removing questions
// and sections) as functions of the Form, so FormEditorViewModel only decides what to select and
// records the result for undo. They're pure apart from the key counter they're given.

/**
 * Keys of the branch rooted at [rootKey]: the root and every later question whose display logic or
 * cascading-choice parent is in the branch, transitively. Only later questions are considered
 * because display logic can only refer back (see [EditorForm.eligibleRelevanceSources]).
 */
fun EditorForm.branchKeys(rootKey: String): Set<String> {
  val rootIndex = indexOf(rootKey)
  if (rootIndex < 0) return emptySet()
  val keys = linkedSetOf(rootKey)
  for (i in (rootIndex + 1) until questions.size) {
    val q = questions[i]
    if (q.relevance?.sourceQuestionKey in keys || q.parentQuestionKey in keys) keys += q.key
  }
  return keys
}

/**
 * Copies of [originals] with fresh keys and names, with display logic and cascading-choice parents
 * that point inside the copied set rewired to the copies (references outside it are kept). All keys
 * are allocated before any name, and names are made unique against this Form and each other.
 * [sectionId], when given, moves every copy into that section.
 */
fun EditorForm.copiesOf(
  originals: List<EditorQuestion>,
  keys: QuestionKeyAllocator,
  sectionId: String? = null,
): List<EditorQuestion> {
  val takenKeys = allQuestions.map { it.key }.toMutableSet()
  val takenNames = allQuestions.map { it.name }.toMutableSet()
  val keyMap = mutableMapOf<String, String>()
  originals.forEach { q ->
    keyMap[q.key] = keys.allocate { it in takenKeys }.also { takenKeys += it }
  }
  return originals.map { q ->
    val name = uniqueName(nameStem(q.name), takenNames).also { takenNames += it }
    q.copy(
      key = keyMap.getValue(q.key),
      name = name,
      sectionId = sectionId ?: q.sectionId,
      relevance = q.relevance?.let { rewireSource(it, keyMap) },
      requiredCondition = q.requiredCondition?.let { rewireSource(it, keyMap) },
      validation = q.validation?.let { rewireValidation(it, keyMap) },
      parentQuestionKey = keyMap[q.parentQuestionKey] ?: q.parentQuestionKey,
      useAsLabel = false,
    )
  }
}

private fun rewireSource(rel: EditorRelevance, keyMap: Map<String, String>): EditorRelevance =
  rel.copy(sourceQuestionKey = keyMap[rel.sourceQuestionKey] ?: rel.sourceQuestionKey)

private fun rewireValidation(v: EditorValidation, keyMap: Map<String, String>): EditorValidation =
  v.copy(
    comparison =
      v.comparison?.let { cmp ->
        cmp.copy(targetQuestionKey = keyMap[cmp.targetQuestionKey] ?: cmp.targetQuestionKey)
      },
    distanceReferenceQuestionKey =
      keyMap[v.distanceReferenceQuestionKey] ?: v.distanceReferenceQuestionKey,
    condition = v.condition?.let { rewireSource(it, keyMap) },
  )

/**
 * Duplicates [sectionId] and its questions right after [sectionId], returning the updated Form and
 * new section ID (or `null` when [sectionId] is unknown).
 */
fun EditorForm.duplicatingSection(
  sectionId: String,
  keys: QuestionKeyAllocator,
): Pair<EditorForm, String>? {
  val section = section(sectionId) ?: return null
  val newSecId = newSectionId()
  val copies = copiesOf(questions.filter { it.sectionId == sectionId }, keys, sectionId = newSecId)
  val lastIdx = questions.indexOfLast { it.sectionId == sectionId }
  val insertAt = if (lastIdx >= 0) lastIdx + 1 else sectionAnchorIndex(section)
  val newSection =
    section.copy(
      id = newSecId,
      title = if (section.title.isBlank()) "" else "${section.title} (copy)",
      insertAtIndex = if (copies.isEmpty()) insertAt else null,
    )
  val sourcePos = sections.indexOfFirst { it.id == sectionId }
  val insertPos = if (sourcePos >= 0) sourcePos + 1 else sections.size
  val updatedSections =
    sections
      .toMutableList()
      .apply { add(insertPos, newSection) }
      .mapIndexed { pos, sec ->
        val anchor = sec.insertAtIndex
        when {
          copies.isEmpty() || anchor == null -> sec
          anchor > insertAt -> sec.copy(insertAtIndex = anchor + copies.size)
          anchor == insertAt && pos > insertPos -> sec.copy(insertAtIndex = anchor + copies.size)
          else -> sec
        }
      }
  val updatedQuestions = questions.toMutableList().apply { addAll(insertAt, copies) }
  return copy(sections = updatedSections, questions = updatedQuestions) to newSecId
}

/**
 * A copy of [original] with the next key from [keys] and a name unique in this Form; everything
 * else, including display logic, is kept. The key is allocated before the name is chosen.
 */
fun EditorForm.duplicateOf(original: EditorQuestion, keys: QuestionKeyAllocator): EditorQuestion {
  val key = keys.allocate { candidate -> allQuestions.any { it.key == candidate } }
  return original.copy(
    key = key,
    name = uniqueName(nameStem(original.name), allQuestions.map { it.name }.toSet()),
    useAsLabel = false,
  )
}

/**
 * This Form with copies of the questions [branchKeys] (see [branchKeys] and [copiesOf]) inserted
 * after the last of them, and the key of the first copy (`null` when no question was copied).
 */
fun EditorForm.duplicatingBranch(
  branchKeys: Set<String>,
  keys: QuestionKeyAllocator,
): Pair<EditorForm, String?> {
  val copies = copiesOf(questions.filter { it.key in branchKeys }, keys)
  val insertAt = questions.indexOfLast { it.key in branchKeys } + 1
  val updated = copy(questions = questions.toMutableList().apply { addAll(insertAt, copies) })
  return updated to copies.firstOrNull()?.key
}
