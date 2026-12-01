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
package org.openforis.collectone.v2.app.domain.model.library

import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion

/**
 * A reusable Form in an organization's library (`openforis.collectone.v1.library.FormTemplateDef`).
 * Adding it to a survey copies [form]; later template edits don't change existing surveys. Its
 * questions' concept links ([EditorQuestion.conceptLink]) travel in the template's `FormDef` as
 * `collectone:concept` bind attributes.
 */
data class FormTemplate(
  val id: String,
  val organizationId: String,
  val title: LocalizedText,
  val form: EditorForm,
  val description: LocalizedText = LocalizedText(),
  val status: LibraryStatus = LibraryStatus.DRAFT,
  /**
   * Version of the template (`FormTemplateDef.version`), recorded on the Forms copied from it (see
   * [org.openforis.collectone.v2.app.domain.model.editor.TemplateOrigin]).
   */
  val version: Int = 1,
) {
  val isGlobal: Boolean
    get() = LibraryIds.isGlobalId(id)

  /** IDs of every concept the template's questions link to. */
  val conceptIds: Set<String>
    get() = form.questions.mapNotNull { it.conceptLink?.conceptId }.toSet()

  /** Number of questions linked to a concept. */
  val linkedQuestionCount: Int
    get() = form.questions.count { it.conceptLink != null }
}
