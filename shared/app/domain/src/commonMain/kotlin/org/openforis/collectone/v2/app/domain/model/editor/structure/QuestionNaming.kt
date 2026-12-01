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

// The Form editor's structural edits (inserting, copying, moving, retyping, and removing questions
// and sections) as functions of the Form, so FormEditorViewModel only decides what to select and
// records the result for undo. They're pure apart from the key counter they're given.

private val NUMBERED_SUFFIX = Regex("_\\d+$")

/** [name] without one trailing `_<n>`, so copies of `plot_2` are named `plot_3`, not `plot_2_2`. */
fun nameStem(name: String): String = name.replace(NUMBERED_SUFFIX, "")

/**
 * [stem] itself if no name in [taken] uses it, else the first free `<stem>_<n>` from `n = 2`.
 * Question names become XForms node names, so they must be unique within the Form.
 */
fun uniqueName(stem: String, taken: Set<String>): String {
  if (stem !in taken) return stem
  var n = 2
  while ("${stem}_$n" in taken) n++
  return "${stem}_$n"
}

/** The first free `section_<n>` ID, counting from one past the number of [EditorForm.sections]. */
fun EditorForm.newSectionId(): String {
  val existingIds = sections.map { it.id }.toSet()
  var counter = sections.size + 1
  while ("section_$counter" in existingIds) counter++
  return "section_$counter"
}
