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

// The Form editor's structural edits (inserting, copying, moving, retyping, and removing
// questions) as functions of the Form, so FormEditorViewModel only decides what to select and
// records the result for undo. They're pure apart from the key counter they're given.

/** Moves the question at [index] by [delta] positions. [index] + [delta] must be a valid index. */
fun EditorForm.movingQuestion(index: Int, delta: Int): EditorForm {
  val list = questions.toMutableList()
  list.add(index + delta, list.removeAt(index))
  return copy(questions = list)
}

/**
 * Drops the question at [fromIndex] at [targetIndex] (an index in the list without it), as the flow
 * canvas's drag and drop does.
 */
fun EditorForm.movingQuestionTo(fromIndex: Int, targetIndex: Int): EditorForm {
  val list = questions.toMutableList()
  val item = list.removeAt(fromIndex)
  list.add(targetIndex.coerceIn(0, list.size), item)
  return copy(questions = list)
}
