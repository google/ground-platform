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

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.ui.map.SavedImageryArea
import org.openforis.collectone.app.ui.map.SavedImageryOnMap
import org.openforis.collectone.app.ui.map.SurveyMapIds
import org.openforis.collectone.app.ui.map.SurveyMapScene
import org.openforis.collectone.app.ui.map.SurveyMarker
import org.openforis.collectone.app.ui.text.wayfindingBadgeText
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.MapFeature
import org.openforis.collectone.map.MapMarker
import org.openforis.collectone.map.MarkerAnchor

/**
 * What a survey map draws around its entities: the outlines of saved areas below them, and
 * navigation, the form's geometries, and a draft above them.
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

  /** Features and markers drawn over the entities: navigation, the form's geometries, a draft. */
  internal class OverlayParts(
    val features: List<MapFeature>,
    val markers: List<Pair<MapMarker, SurveyMarker>>,
  )

  internal fun overlayParts(scene: SurveyMapScene): OverlayParts {
    val features = mutableListOf<MapFeature>()
    val markers = mutableListOf<Pair<MapMarker, SurveyMarker>>()
    scene.navigation?.let { navigation ->
      val v = navigation.vector
      val from = scene.userLocation
      val to = scene.at(v.toNormalizedX, v.toNormalizedY)
      features +=
        MapFeature(
          "navigation-line",
          Geometry.LineString(listOf(from, to)),
          mapOf(SurveyMapContent.PROP_KIND to SurveyMapContent.KIND_NAV),
        )
      features +=
        MapFeature(
          "navigation-target",
          Geometry.Point(to),
          mapOf(SurveyMapContent.PROP_KIND to SurveyMapContent.KIND_NAV_TARGET),
        )
      markers +=
        MapMarker(
          "${SurveyMapIds.NAVIGATION}-heading",
          from,
          MarkerAnchor.CENTER,
        ) to SurveyMarker.NavigationHeadingArrow(bearingDegrees = v.bearingDegrees.toDouble())
      markers +=
        MapMarker(
          "${SurveyMapIds.NAVIGATION}-destination",
          to,
          MarkerAnchor.BOTTOM,
        ) to
          SurveyMarker.NavigationDestinationPin(
            title = navigation.targetTitle,
            hasArrived = v.hasArrived,
          )
      markers +=
        MapMarker(
          SurveyMapIds.NAVIGATION,
          LatLng((from.latitude + to.latitude) / 2.0, (from.longitude + to.longitude) / 2.0),
          MarkerAnchor.CENTER,
          DpOffset(0.dp, (-10).dp),
        ) to SurveyMarker.NavigationPill(wayfindingBadgeText(v), hasArrived = v.hasArrived)
    }
    scene.draftGeometry?.let { features += SurveyMapContent.draftFeatures(it) }
    for (formGeometry in scene.formGeometries) {
      features += SurveyMapContent.formGeometryFeatures(formGeometry)
      SurveyMapContent.formGeometryMarker(formGeometry)?.let { markers += it }
    }
    return OverlayParts(features, markers)
  }
}
