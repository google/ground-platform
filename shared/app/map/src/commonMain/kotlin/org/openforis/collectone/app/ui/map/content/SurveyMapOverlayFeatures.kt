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
package org.openforis.collectone.app.ui.map.content

import org.openforis.collectone.app.ui.map.SavedImageryArea
import org.openforis.collectone.app.ui.map.SavedImageryOnMap
import org.openforis.collectone.app.ui.map.SurveyMapIds
import org.openforis.collectone.app.ui.map.SurveyMapScene
import org.openforis.collectone.app.ui.map.SurveyMarker
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.MapFeature
import org.openforis.collectone.map.MapMarker

/**
 * What a survey map draws around its entities: the outlines of saved areas below them, and the
 * form's geometries and a draft above them.
 */
internal object SurveyMapOverlayFeatures {
  /** An outline of each saved area of [imagery], by its kind. */
  internal fun savedAreaOutlines(imagery: SavedImageryOnMap): List<MapFeature> =
    imagery.satellite.map { savedAreaOutline(it, SurveyMapContent.KIND_SAVED_SATELLITE) } +
      imagery.terrain.map { savedAreaOutline(it, SurveyMapContent.KIND_SAVED_TERRAIN) }

  private fun savedAreaOutline(area: SavedImageryArea, kind: String): MapFeature {
    val b = area.bounds
    val ring =
      listOf(
        LatLng(b.north, b.west),
        LatLng(b.north, b.east),
        LatLng(b.south, b.east),
        LatLng(b.south, b.west),
        LatLng(b.north, b.west),
      )
    return MapFeature(
      SurveyMapIds.savedArea(area.id, kind),
      Geometry.LineString(ring),
      mapOf(SurveyMapContent.PROP_KIND to kind),
    )
  }

  /** Features and markers drawn over the entities: the form's geometries and a draft. */
  internal class OverlayParts(
    val features: List<MapFeature>,
    val markers: List<Pair<MapMarker, SurveyMarker>>,
  )

  internal fun overlayParts(scene: SurveyMapScene): OverlayParts {
    val features = mutableListOf<MapFeature>()
    val markers = mutableListOf<Pair<MapMarker, SurveyMarker>>()
    scene.draftGeometry?.let { features += SurveyMapContent.draftFeatures(it) }
    for (formGeometry in scene.formGeometries) {
      features += SurveyMapContent.formGeometryFeatures(formGeometry)
      SurveyMapContent.formGeometryMarker(formGeometry)?.let { markers += it }
    }
    return OverlayParts(features, markers)
  }
}
