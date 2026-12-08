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
package org.openforis.collectone.app.domain.model.thumbnail

import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyAreaGeometry
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.derivation.RuntimeEntityRows
import org.openforis.collectone.map.LatLng

/**
 * Generates [SurveyThumbnail] instances client-side from a survey's selected [SurveyArea], map
 * layers, and map features (either from an editor [SurveyEditorDraft] or from runtime collections).
 */
object SurveyThumbnailGenerator {
  /** Cap stored thumbnail features so large layers keep thumbnails lightweight. */
  const val MAX_THUMBNAIL_FEATURES: Int = 150

  /** Max vertices per simplified area-of-interest polygon ring stored on the thumbnail. */
  const val MAX_AREA_RING_VERTICES: Int = 120

  /** Max place labels rendered on an offline fallback survey thumbnail. */
  const val MAX_PLACE_LABELS: Int = 2

  /** Minimum geographic span (~1.3 km) when framing map features so small clusters stay legible. */
  const val MIN_FEATURE_FRAME_SPAN_DEG: Double = 0.012

  internal const val MIN_BOUNDS_SPAN_DEG: Double = 0.0035

  const val MAX_THUMBNAIL_LAT: Double = 85.0

  /**
   * Generates a default [SurveyThumbnail] for a newly created survey before any custom survey area
   * or map features have been added.
   */
  fun forNewSurvey(
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL
  ): SurveyThumbnail =
    fromRuntime(
      surveyArea = null,
      mapLayers = emptyList(),
      entities = emptyList(),
      tileUrlTemplate = tileUrlTemplate,
    )

  /**
   * Generates a [SurveyThumbnail] from a [SurveyEditorDraft] alone (used when previewing or saving
   * from the Survey Creation Wizard or Survey Editor).
   */
  fun fromDraft(
    draft: SurveyEditorDraft,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor = SurveyMapAnchor.fromSurveyArea(draft.details.surveyArea)
    val features = ThumbnailFeatureExtraction.extractFeaturesFromDraft(draft)
    return buildThumbnail(
      anchor = anchor,
      surveyArea = draft.details.surveyArea,
      features = features,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Generates a [SurveyThumbnail] combining the editor [draft]'s [SurveyArea] and custom-drawn row
   * geometries with the projected runtime [mapLayers] and [entities].
   */
  fun fromDraftAndRuntime(
    surveyId: String,
    draft: SurveyEditorDraft,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor =
      draft.details.surveyArea?.let(SurveyMapAnchor::fromSurveyArea)
        ?: SurveyMapAnchor.fromSurvey(survey = null, entities = entities)
    val draftRowGeometriesById = mutableMapOf<String, List<LatLng>>()
    draft.datasets
      .filter { it.kind == DatasetKind.MAP_LAYER }
      .forEach { dataset ->
        dataset.rows.forEach { row ->
          if (row.geometry.isNotEmpty()) {
            val entityId = RuntimeEntityRows.entityIdOf(dataset, row, surveyId)
            draftRowGeometriesById[entityId] = row.geometry
          }
        }
      }

    val features =
      if (entities.isNotEmpty()) {
        ThumbnailFeatureExtraction.extractFeaturesFromRuntime(
            mapLayers = mapLayers,
            entities = entities,
            customGeometriesById = draftRowGeometriesById,
          )
          .ifEmpty { ThumbnailFeatureExtraction.extractFeaturesFromDraft(draft) }
      } else {
        ThumbnailFeatureExtraction.extractFeaturesFromDraft(draft)
      }

    return buildThumbnail(
      anchor = anchor,
      surveyArea = draft.details.surveyArea,
      features = features,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Generates a [SurveyThumbnail] from runtime survey collections ([surveyArea], [mapLayers], and
   * [entities]).
   */
  fun fromRuntime(
    surveyArea: SurveyArea?,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor =
      surveyArea?.let(SurveyMapAnchor::fromSurveyArea)
        ?: SurveyMapAnchor.fromSurvey(survey = null, entities = entities)
    val features =
      ThumbnailFeatureExtraction.extractFeaturesFromRuntime(
        mapLayers = mapLayers,
        entities = entities,
        customGeometriesById = emptyMap(),
      )
    return buildThumbnail(
      anchor = anchor,
      surveyArea = surveyArea,
      features = features,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Generates a [SurveyThumbnail] from a catalog overview's [surveyArea] and pre-extracted
   * [features] before full entity datasets are downloaded.
   */
  fun fromOverviewFeatures(
    surveyArea: SurveyArea?,
    features: List<SurveyThumbnailFeature>,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor = SurveyMapAnchor.fromSurveyArea(surveyArea)
    return buildThumbnail(
      anchor = anchor,
      surveyArea = surveyArea,
      features = features.sampleEvenly(MAX_THUMBNAIL_FEATURES),
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Refreshes the map features on an [existing] [SurveyThumbnail] when runtime [entities] change
   * (for example after field form submissions or random site generation), preserving any survey
   * area already stored on [existing].
   */
  fun updateFeatures(
    existing: SurveyThumbnail,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
  ): SurveyThumbnail {
    val preservedArea =
      if (existing.areaParts.isNotEmpty() || existing.areaName.isNotBlank()) {
        SurveyArea(
          name = existing.areaName,
          center = existing.center,
          zoom = existing.zoom,
          parts = existing.areaParts,
        )
      } else {
        null
      }
    return fromRuntime(
      surveyArea = preservedArea,
      mapLayers = mapLayers,
      entities = entities,
      tileUrlTemplate = existing.tileUrlTemplate,
    )
  }

  private fun buildThumbnail(
    anchor: SurveyMapAnchor,
    surveyArea: SurveyArea?,
    features: List<SurveyThumbnailFeature>,
    tileUrlTemplate: String,
  ): SurveyThumbnail {
    val explicitParts =
      surveyArea
        ?.parts
        ?.map(::stripClosingVertex)
        ?.let { SurveyAreaGeometry.displayParts(it, maxVerticesPerPart = MAX_AREA_RING_VERTICES) }
        ?.filter { it.size >= 3 }
        .orEmpty()

    val framed =
      if (surveyArea != null) {
        ThumbnailFraming.frameWithSurveyArea(surveyArea, explicitParts, features)
      } else {
        ThumbnailFraming.frameWithoutSurveyArea(anchor, features)
      }

    val placeLabels =
      ThumbnailPlaceLabels.resolvePlaceLabels(
        anchor = anchor,
        surveyArea = surveyArea,
        bounds = framed.bounds,
        center = framed.center,
      )

    return SurveyThumbnail(
      areaName = surveyArea?.name?.trim().orEmpty(),
      areaParts = framed.areaParts,
      features = framed.features,
      placeLabels = placeLabels,
      center = framed.center,
      bounds = framed.bounds,
      zoom = framed.zoom,
      tileUrlTemplate = tileUrlTemplate,
    )
  }
}
