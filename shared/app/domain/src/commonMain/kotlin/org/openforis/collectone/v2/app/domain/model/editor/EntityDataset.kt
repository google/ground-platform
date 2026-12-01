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
package org.openforis.collectone.v2.app.domain.model.editor

import org.openforis.collectone.v2.app.domain.model.library.ConceptLink
import org.openforis.collectone.v2.map.GeometryType

/** Schema definition for one property (mirrors `EntityPropertyDefinition`). */
data class EntityProperty(
  val name: String,
  val label: String,
  val type: PropertyType = PropertyType.TEXT,
  val required: Boolean = false,
  /**
   * Dictionary concept of this property (`EntityPropertyDefinition.concept_ref`), copied from the
   * linked question that saves to it (see [SaveToRules.inheritConcepts]).
   */
  val conceptLink: ConceptLink? = null,
)

/**
 * An entity dataset (`EntityDatasetDef`) plus its entities, editable as a Map layer or Data table.
 */
data class EntityDataset(
  val key: String,
  val kind: DatasetKind,
  val id: String,
  val displayName: String,
  val description: String = "",
  val geometryType: GeometryType = GeometryType.POINT,
  val keyProperty: String,
  val labelProperty: String,
  val fieldCreationEnabled: Boolean = false,
  val linkedFormKey: String? = null,
  val properties: List<EntityProperty>,
  val rows: List<EntityRow> = emptyList(),
  val style: LayerStyle = LayerStyle(),
  /**
   * How this Map layer's features were generated (`EntityDatasetDef.generator`), or `null` for
   * hand-made and imported layers. Generated layers have their geometry locked.
   */
  val generator: SampleDesignConfig? = null,
) {
  val isLinkedToForm: Boolean
    get() = linkedFormKey != null

  /** Whether features are generated sample plots, whose geometry can't be edited by hand. */
  val isGenerated: Boolean
    get() = generator != null

  fun property(name: String): EntityProperty? = properties.firstOrNull { it.name == name }

  fun labelOf(row: EntityRow): String =
    row.values[labelProperty]?.takeIf { it.isNotBlank() }
      ?: row.values[keyProperty]?.takeIf { it.isNotBlank() }
      ?: "(unnamed)"
}
