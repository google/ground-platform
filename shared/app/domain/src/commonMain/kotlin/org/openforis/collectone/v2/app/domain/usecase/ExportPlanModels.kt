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
package org.openforis.collectone.v2.app.domain.usecase

import org.openforis.collectone.v2.app.domain.model.library.ExportProfile

/** A downloadable export. */
data class ExportFile(val fileName: String, val mimeType: String, val content: String)

/**
 * Where one output field of an export profile gets its values: the property of the exported dataset
 * that carries [conceptId], or the feature geometry for geometry concepts.
 */
data class ProfileFieldMapping(
  val outputField: String,
  val conceptId: String,
  /** The concept's label, for warnings. */
  val label: String,
  /** Dataset property holding the values, or `null` when nothing in the survey is linked. */
  val propertyName: String? = null,
  /** Whether the field is the feature geometry. */
  val isGeometry: Boolean = false,
  /** Choice value → code-list code, from the linked question's `collectone_code`s. */
  val choiceCodes: Map<String, String> = emptyMap(),
) {
  val isMapped: Boolean
    get() = isGeometry || propertyName != null
}

/** An export of one dataset through [profile]: how each output field maps, and any warnings. */
data class ProfileExportPlan(
  val profile: ExportProfile,
  val datasetId: String,
  val fields: List<ProfileFieldMapping>,
  val warnings: List<String>,
) {
  val unmappedFields: List<ProfileFieldMapping>
    get() = fields.filterNot { it.isMapped }
}
