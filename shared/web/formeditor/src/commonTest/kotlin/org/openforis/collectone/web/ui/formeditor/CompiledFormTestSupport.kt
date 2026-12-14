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

import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.SecondaryInstance

/**
 * The form definition the editor publishes for this state: updates and dataset-backed choices
 * reference their dataset's features as a CSV attachment rather than embedding them (the preview's
 * [FormEditorUiState.previewForm] embeds them).
 */
internal fun FormEditorUiState.compiledForm(): FormDef =
  EditorXFormsGenerator.compile(form, saveTarget, datasets = datasets).proto

/** The binding of the question named [name]. */
internal fun FormDef.binding(name: String): FieldBinding =
  model?.bindings.orEmpty().single { it.field_path == name }

/** The controls of the form's body, in order. */
internal fun FormDef.controls(): List<ControlDef> =
  view?.components.orEmpty().mapNotNull { it.control }

/** The control of the question named [name]. */
internal fun FormDef.control(name: String): ControlDef = controls().single { it.field_ref == name }

/** The secondary instance with ID [id], or `null`. */
internal fun FormDef.secondaryInstance(id: String): SecondaryInstance? =
  model?.secondary_instances.orEmpty().firstOrNull { it.id == id }

/** The values of [column] in this instance's inline rows (`null` where a row lacks it). */
internal fun SecondaryInstance.column(column: String): List<String?> = rows.map {
  it.fields[column]?.scalar_value?.string_value
}
