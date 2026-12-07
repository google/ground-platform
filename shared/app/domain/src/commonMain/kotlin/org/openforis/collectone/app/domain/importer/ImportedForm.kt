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
package org.openforis.collectone.app.domain.importer

import org.openforis.collectone.app.domain.model.editor.EditorForm

/**
 * A Form imported into the editor from its XForms definition.
 *
 * @property form the editable Form. Every control of the XForms becomes a question; controls the
 *   editor has no exact type for are mapped to the closest type and listed in [notes].
 * @property createDatasetId dataset new submissions are added to (`<entities:entity create="1">`),
 *   or `null`. The Survey editor links the matching Map layer or Data table to the Form.
 * @property idMatchColumn for Forms that update a feature identified by a question's answer, the
 *   column of the dataset list the answer is matched against (`name`, `label`, or a property); the
 *   Survey editor resolves it to a dataset property once the dataset is known.
 * @property notes what the import could not reproduce exactly, for logging or display.
 * @property createLabelExpression for Forms that add features, the expression labeling each new
 *   feature (the entity's `label`), or `null`. The Survey editor resolves it to the question whose
 *   answer labels the dataset.
 */
data class ImportedForm(
  val form: EditorForm,
  val createDatasetId: String? = null,
  val idMatchColumn: String? = null,
  val notes: List<String> = emptyList(),
  val createLabelExpression: String? = null,
)
