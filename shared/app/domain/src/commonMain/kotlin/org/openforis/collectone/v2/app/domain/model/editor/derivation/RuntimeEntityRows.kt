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
package org.openforis.collectone.v2.app.domain.model.editor.derivation

import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MapLayerItem
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.editor.PropertyType
import org.openforis.collectone.v2.app.domain.model.editor.SaveToRules
import org.openforis.collectone.v2.app.domain.model.editor.dataset
import org.openforis.collectone.v2.app.domain.model.editor.slugify
import org.openforis.collectone.v2.app.domain.model.outline
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator
import org.openforis.collectone.v2.core.ids.RecordIds
import org.openforis.collectone.v2.map.Geometry
import org.openforis.collectone.v2.map.LatLng

/** Reads map features as dataset rows: their IDs, property keys and types, values, and geometry. */
object RuntimeEntityRows {
  /** The runtime map layer a Map layer [dataset] was derived from or published to, if any. */
  fun runtimeLayerFor(dataset: EntityDataset, mapLayers: List<MapLayerItem>): MapLayerItem? =
    mapLayers.firstOrNull { it.id == dataset.key }
      ?: mapLayers.firstOrNull { it.datasetId == dataset.id }

  /**
   * Editor row key value of [row]: its [EntityDataset.keyProperty] value when non-blank, else
   * `row.key`.
   */
  fun rawKeyOf(dataset: EntityDataset, row: EntityRow): String =
    row.values[dataset.keyProperty]?.trim()?.takeIf { it.isNotEmpty() } ?: row.key

  /**
   * Runtime entity ID of [row]: a canonical UUID when [surveyId] is given for a
   * [DatasetKind.MAP_LAYER] (preserving [rawKeyOf] as-is when it is already a UUID, or hashing
   * `(surveyId, dataset.id, rawKey)` deterministically so human-readable plot codes like `P001`
   * satisfy Spanner's UUID key column).
   */
  fun entityIdOf(dataset: EntityDataset, row: EntityRow, surveyId: String = ""): String {
    val raw = rawKeyOf(dataset, row)
    if (dataset.kind != DatasetKind.MAP_LAYER || surveyId.isBlank() || RecordIds.isUuid(raw)) {
      return raw
    }
    return RecordIds.uuidOrDeterministic(raw, "$surveyId:${dataset.id}")
  }

  /**
   * Runtime property key of each dataset property (by name) other than the key and label
   * properties, as found on [entities]: the key itself, or the key whose [propertyName] matches.
   * Properties not yet on any feature map to their own name.
   */
  fun runtimeKeysFor(
    dataset: EntityDataset,
    entities: List<GeospatialEntityItem>,
  ): Map<String, String> {
    val names = dataset.properties.map { it.name }.toSet()
    val found = mutableMapOf<String, String>()
    entities
      .flatMap { it.properties.keys }
      .distinct()
      .filterNot { it in SurveyEditorDerivation.NON_PROPERTY_KEYS }
      .forEach { key ->
        when {
          key in names -> if (key !in found) found[key] = key
          propertyName(key) in names ->
            if (propertyName(key) !in found) found[propertyName(key)] = key
        }
      }
    return dataset.properties
      .filterNot { it.name == dataset.keyProperty || it.name == dataset.labelProperty }
      .associate { it.name to (found[it.name] ?: it.name) }
  }

  /** Row values of [entity] for [dataset]'s properties, reading runtime properties via [keys]. */
  fun rowValues(
    dataset: EntityDataset,
    entity: GeospatialEntityItem,
    keys: Map<String, String>,
  ): Map<String, String> = buildMap {
    val keyValue =
      entity.properties[keys[dataset.keyProperty] ?: dataset.keyProperty]
        ?: entity.properties[dataset.keyProperty]
        ?: entity.id
    dataset.properties.forEach { property ->
      when (property.name) {
        dataset.keyProperty -> put(property.name, keyValue)
        dataset.labelProperty -> put(property.name, entity.label)
        SurveyEditorDerivation.ID_PROPERTY ->
          put(
            property.name,
            entity.properties[keys[property.name] ?: property.name]
              ?: entity.properties[SurveyEditorDerivation.ID_PROPERTY]
              ?: keyValue,
          )
        else ->
          entity.properties[keys[property.name] ?: property.name]?.let { put(property.name, it) }
      }
    }
  }

  /**
   * The vertices the editor shows for [entity]: those of its geometry's first part
   * ([Geometry.outline]), or none for a record without geometry.
   */
  fun rowGeometry(entity: GeospatialEntityItem): List<LatLng> = entity.geometry?.outline.orEmpty()

  /** Dataset property name for a runtime entity property [key] (e.g. `Farmer / Owner`). */
  fun propertyName(key: String): String =
    if (FormEditorValidator.isValidName(key) && key != SaveToRules.GEOMETRY_PROPERTY) key
    else slugify(key, "property")

  /** Column type that accepts every one of [values]. */
  fun inferType(values: List<String>): PropertyType {
    val present = values.map { it.trim() }.filter { it.isNotEmpty() }
    if (present.isEmpty()) return PropertyType.TEXT
    return listOf(
        PropertyType.INTEGER,
        PropertyType.DECIMAL,
        PropertyType.BOOLEAN,
        PropertyType.DATE,
      )
      .firstOrNull { type -> present.all(type::accepts) } ?: PropertyType.TEXT
  }
}
