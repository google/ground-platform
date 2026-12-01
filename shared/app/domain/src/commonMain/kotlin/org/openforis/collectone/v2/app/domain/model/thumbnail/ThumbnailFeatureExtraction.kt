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
package org.openforis.collectone.v2.app.domain.model.thumbnail

import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MapLayerItem
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.derivation.RuntimeEntityRows
import org.openforis.collectone.v2.app.domain.model.editor.parseHexColor
import org.openforis.collectone.v2.app.domain.model.geometryType
import org.openforis.collectone.v2.app.domain.model.outline
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.map.LatLng

/**
 * Picks the map features a survey thumbnail draws, from an editor draft or from the survey's saved
 * features.
 */
internal object ThumbnailFeatureExtraction {
  private const val DEFAULT_LAYER_COLOR_HEX: Long = 0xFF2E7D32L

  internal fun extractFeaturesFromDraft(draft: SurveyEditorDraft): List<SurveyThumbnailFeature> {
    val allMapDatasets = draft.datasets.filter { it.kind == DatasetKind.MAP_LAYER }
    val datasetsToUse =
      allMapDatasets.filter { it.style.visibleByDefault }.ifEmpty { allMapDatasets }
    return datasetsToUse
      .flatMap { dataset ->
        val layerColor = resolveLayerColorHex(dataset)
        dataset.rows.mapNotNull { row -> draftRowFeature(dataset, row, layerColor) }
      }
      .sampleEvenly(SurveyThumbnailGenerator.MAX_THUMBNAIL_FEATURES)
  }

  private fun resolveLayerColorHex(dataset: EntityDataset): Long =
    0xFF000000L or
      ((parseHexColor(dataset.style.colorHex) ?: DEFAULT_LAYER_COLOR_HEX) and 0xFFFFFFL)

  private fun draftRowFeature(
    dataset: EntityDataset,
    row: EntityRow,
    layerColor: Long,
  ): SurveyThumbnailFeature? {
    val validVertices =
      when (dataset.geometryType) {
        GeometryType.POLYGON -> row.geometry.takeIf { it.size >= 3 }
        GeometryType.LINE_STRING -> row.geometry.takeIf { it.size >= 2 }
        GeometryType.POINT -> row.geometry.firstOrNull()?.let(::listOf)
      } ?: return null
    return SurveyThumbnailFeature(
      id = RuntimeEntityRows.entityIdOf(dataset, row),
      type = dataset.geometryType,
      vertices = validVertices,
      colorHex = layerColor,
    )
  }

  internal fun extractFeaturesFromRuntime(
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
    customGeometriesById: Map<String, List<LatLng>>,
  ): List<SurveyThumbnailFeature> {
    val layersById = mapLayers.associateBy { it.id }
    val visibleLayerIds = mapLayers.filter { it.isVisible }.map { it.id }.toSet()
    val filteredEntities = entities.filter {
      visibleLayerIds.isEmpty() || it.layerId in visibleLayerIds
    }
    val sourceEntities = filteredEntities.ifEmpty { entities }

    return sourceEntities
      .flatMap { entity -> runtimeEntityFeatures(entity, layersById, customGeometriesById) }
      .sampleEvenly(SurveyThumbnailGenerator.MAX_THUMBNAIL_FEATURES)
  }

  private fun runtimeEntityFeatures(
    entity: GeospatialEntityItem,
    layersById: Map<String, MapLayerItem>,
    customGeometriesById: Map<String, List<LatLng>>,
  ): Sequence<SurveyThumbnailFeature> {
    val geometry = entity.geometry ?: return emptySequence()
    val outlines =
      customGeometriesById[entity.id]?.takeIf { it.isNotEmpty() }?.let(::listOf)
        ?: geometry.parts.map { it.outline }
    val colorHex = entity.mapColorHex(layersById[entity.layerId])
    return outlines.asSequence().map { vertices ->
      SurveyThumbnailFeature(
        id = entity.id,
        type = geometry.type,
        vertices = vertices,
        colorHex = colorHex,
      )
    }
  }
}
