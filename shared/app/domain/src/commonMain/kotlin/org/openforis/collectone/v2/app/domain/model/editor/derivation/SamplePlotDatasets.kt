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
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.editor.LayerStyle
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.app.domain.model.editor.SaveToRules
import org.openforis.collectone.v2.app.domain.model.editor.dataset
import org.openforis.collectone.v2.app.domain.model.formatHexColorCss
import org.openforis.collectone.v2.map.GeometryType

/**
 * Derives and normalizes the dataset of sample plots: its key and label properties and the
 * properties of generated plots.
 */
object SamplePlotDatasets {
  /**
   * Normalizes [dataset]'s key, label, and property list when it is a generated sample plot layer
   * or a `plot_id`-keyed layer, stripping any `geometry` property or unreferenced `id`/`label`
   * columns previously synthesized by [deriveDataset] and restoring [SamplePlotProperties.schema]
   * on generated layers.
   */
  fun normalizeSamplePlotDataset(
    dataset: EntityDataset,
    entities: List<GeospatialEntityItem> = emptyList(),
  ): EntityDataset {
    val withoutGeometry = dataset.properties.filterNot { it.name == SaveToRules.GEOMETRY_PROPERTY }
    if (!dataset.isGenerated && dataset.keyProperty != SamplePlotProperties.PLOT_ID) {
      return if (withoutGeometry.size == dataset.properties.size) dataset
      else dataset.copy(properties = withoutGeometry)
    }
    val keyProperty = normalizeSamplePlotKeyProperty(dataset)
    val labelProperty = normalizeSamplePlotLabelProperty(dataset, keyProperty)
    val hasExplicitId =
      hasExplicitProperty(SurveyEditorDerivation.ID_PROPERTY, keyProperty, dataset, entities)
    val hasExplicitLabel =
      hasExplicitProperty(SurveyEditorDerivation.LABEL_PROPERTY, labelProperty, dataset, entities)
    val filtered = withoutGeometry.filterNot { prop ->
      (prop.name == SurveyEditorDerivation.ID_PROPERTY && !hasExplicitId) ||
        (prop.name == SurveyEditorDerivation.LABEL_PROPERTY && !hasExplicitLabel)
    }
    val normalizedProperties = normalizeSamplePlotProperties(dataset.isGenerated, filtered)
    return dataset.copy(
      keyProperty = keyProperty,
      labelProperty = labelProperty,
      properties = normalizedProperties,
    )
  }

  private fun normalizeSamplePlotKeyProperty(dataset: EntityDataset): String =
    if (dataset.isGenerated) {
      dataset.keyProperty.takeUnless { it.isBlank() || it == SurveyEditorDerivation.ID_PROPERTY }
        ?: SamplePlotProperties.PLOT_ID
    } else {
      dataset.keyProperty
    }

  private fun normalizeSamplePlotLabelProperty(
    dataset: EntityDataset,
    keyProperty: String,
  ): String =
    if (dataset.isGenerated) {
      dataset.labelProperty.takeUnless {
        it.isBlank() ||
          it == SurveyEditorDerivation.ID_PROPERTY ||
          it == SurveyEditorDerivation.LABEL_PROPERTY
      } ?: keyProperty
    } else {
      dataset.labelProperty
    }

  private fun hasExplicitProperty(
    propertyName: String,
    referencedName: String,
    dataset: EntityDataset,
    entities: List<GeospatialEntityItem>,
  ): Boolean =
    referencedName == propertyName ||
      entities.any { propertyName in it.properties } ||
      dataset.rows.any { !it.values[propertyName].isNullOrBlank() }

  private fun normalizeSamplePlotProperties(
    isGenerated: Boolean,
    filtered: List<EntityProperty>,
  ): List<EntityProperty> =
    if (isGenerated) {
      val byName = filtered.associateBy { it.name }
      val canonicalSampleProps =
        SamplePlotProperties.schema.map { schemaProp ->
          val existing = byName[schemaProp.name]
          if (existing?.conceptLink != null) {
            schemaProp.copy(conceptLink = existing.conceptLink)
          } else {
            schemaProp
          }
        }
      val extraProps = filtered.filterNot { it.name in SamplePlotProperties.all }
      canonicalSampleProps + extraProps
    } else {
      filtered.map { prop ->
        val needsPlotIdLabel =
          prop.name == SamplePlotProperties.PLOT_ID &&
            (prop.label.isBlank() || prop.label == SamplePlotProperties.PLOT_ID)
        if (needsPlotIdLabel) prop.copy(label = "Plot ID", required = true) else prop
      }
    }

  internal fun isSamplePlotEntities(entities: List<GeospatialEntityItem>): Boolean =
    entities.any { it.isGenerated } ||
      (entities.isNotEmpty() &&
        entities.all {
          !it.properties[SamplePlotProperties.PLOT_ID].isNullOrBlank() &&
            SurveyEditorDerivation.ID_PROPERTY !in it.properties
        })

  internal fun deriveSamplePlotDataset(
    layer: MapLayerItem,
    entities: List<GeospatialEntityItem>,
    geometryType: GeometryType,
  ): EntityDataset {
    val taken = SamplePlotProperties.all.toMutableSet()
    val extraKeys =
      entities
        .flatMap { it.properties.keys }
        .distinct()
        .filterNot {
          it in SurveyEditorDerivation.NON_PROPERTY_KEYS ||
            it in SamplePlotProperties.all ||
            it == SurveyEditorDerivation.ID_PROPERTY
        }
    val extraProperties = extraKeys.map { key ->
      val name = SurveyEditorDerivation.uniqueName(RuntimeEntityRows.propertyName(key), taken)
      EntityProperty(
        name,
        key,
        RuntimeEntityRows.inferType(entities.mapNotNull { it.properties[key] }),
      )
    }
    val dataset =
      EntityDataset(
        key = layer.id,
        kind = DatasetKind.MAP_LAYER,
        id = layer.datasetId ?: layer.id,
        displayName = layer.label,
        geometryType = geometryType,
        keyProperty = SamplePlotProperties.PLOT_ID,
        labelProperty = SamplePlotProperties.PLOT_ID,
        properties = SamplePlotProperties.schema + extraProperties,
        style =
          LayerStyle(
            colorHex = formatHexColorCss(layer.colorHex),
            visibleByDefault = layer.isVisible,
            iconName = layer.iconName,
          ),
      )
    val runtimeKeys = RuntimeEntityRows.runtimeKeysFor(dataset, entities)
    return dataset.copy(
      rows =
        entities.map { entity ->
          val values = RuntimeEntityRows.rowValues(dataset, entity, runtimeKeys)
          val plotId = values[SamplePlotProperties.PLOT_ID]?.takeIf { it.isNotBlank() }
          val rowKey =
            if (plotId != null && plotId != entity.id) "${layer.id}-$plotId" else entity.id
          EntityRow(
            key = rowKey,
            values = values,
            geometry = RuntimeEntityRows.rowGeometry(entity),
          )
        }
    )
  }
}
