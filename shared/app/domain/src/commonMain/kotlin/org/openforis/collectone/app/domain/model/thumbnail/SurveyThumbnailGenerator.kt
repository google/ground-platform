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
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.derivation.RuntimeEntityRows
import org.openforis.collectone.map.LatLng

/**
 * Generates [SurveyThumbnail] instances client-side from a survey's map layers and map features
 * (either from an editor [SurveyEditorDraft] or from runtime collections).
 */
object SurveyThumbnailGenerator {
  /** Cap stored thumbnail features so large layers keep thumbnails lightweight. */
  const val MAX_THUMBNAIL_FEATURES: Int = 150

  /** Max place labels rendered on an offline fallback survey thumbnail. */
  const val MAX_PLACE_LABELS: Int = 2

  /** Minimum geographic span (~1.3 km) when framing map features so small clusters stay legible. */
  const val MIN_FEATURE_FRAME_SPAN_DEG: Double = 0.012

  internal const val MIN_BOUNDS_SPAN_DEG: Double = 0.0035

  const val MAX_THUMBNAIL_LAT: Double = 85.0

  /**
   * Generates a default [SurveyThumbnail] for a newly created survey before any map features have
   * been added.
   */
  fun forNewSurvey(
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL
  ): SurveyThumbnail =
    fromRuntime(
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
    val features = ThumbnailFeatureExtraction.extractFeaturesFromDraft(draft)
    return buildThumbnail(
      anchor = SurveyMapAnchor.DEFAULT,
      features = features,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Generates a [SurveyThumbnail] combining the editor [draft]'s custom-drawn row geometries with
   * the projected runtime [mapLayers] and [entities].
   */
  fun fromDraftAndRuntime(
    surveyId: String,
    draft: SurveyEditorDraft,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor = SurveyMapAnchor.fromSurvey(survey = null, entities = entities)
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
      features = features,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /** Generates a [SurveyThumbnail] from runtime survey collections ([mapLayers] and [entities]). */
  fun fromRuntime(
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail {
    val anchor = SurveyMapAnchor.fromSurvey(survey = null, entities = entities)
    val features =
      ThumbnailFeatureExtraction.extractFeaturesFromRuntime(
        mapLayers = mapLayers,
        entities = entities,
        customGeometriesById = emptyMap(),
      )
    return buildThumbnail(
      anchor = anchor,
      features = features,
      tileUrlTemplate = tileUrlTemplate,
    )
  }

  /**
   * Generates a [SurveyThumbnail] from pre-extracted [features] before full entity datasets are
   * downloaded.
   */
  fun fromOverviewFeatures(
    features: List<SurveyThumbnailFeature>,
    tileUrlTemplate: String = SurveyThumbnail.DEFAULT_SATELLITE_TILE_URL,
  ): SurveyThumbnail =
    buildThumbnail(
      anchor = SurveyMapAnchor.DEFAULT,
      features = features.sampleEvenly(MAX_THUMBNAIL_FEATURES),
      tileUrlTemplate = tileUrlTemplate,
    )

  /**
   * Refreshes the map features on an [existing] [SurveyThumbnail] when runtime [entities] change
   * (for example after field form submissions or random site generation).
   */
  fun updateFeatures(
    existing: SurveyThumbnail,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
  ): SurveyThumbnail =
    fromRuntime(
      mapLayers = mapLayers,
      entities = entities,
      tileUrlTemplate = existing.tileUrlTemplate,
    )

  private fun buildThumbnail(
    anchor: SurveyMapAnchor,
    features: List<SurveyThumbnailFeature>,
    tileUrlTemplate: String,
  ): SurveyThumbnail {
    val framed = ThumbnailFraming.frame(anchor, features)

    val placeLabels =
      ThumbnailPlaceLabels.resolvePlaceLabels(
        anchor = anchor,
        bounds = framed.bounds,
        center = framed.center,
      )

    return SurveyThumbnail(
      features = framed.features,
      placeLabels = placeLabels,
      center = framed.center,
      bounds = framed.bounds,
      zoom = framed.zoom,
      tileUrlTemplate = tileUrlTemplate,
    )
  }
}
