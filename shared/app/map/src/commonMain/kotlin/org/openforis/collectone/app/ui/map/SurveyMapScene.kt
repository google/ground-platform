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
package org.openforis.collectone.app.ui.map

import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.domain.model.MapFeatureCluster
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.StraightLineNavigationState
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.editor.toLatLng
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.core.forms.ui.MapDrawingKind
import org.openforis.collectone.core.forms.ui.isMapDrawingComplete
import org.openforis.collectone.map.LatLng

/**
 * A geometry being drawn on the map for a form question (web dashboard): the [vertices] clicked so
 * far, in order, and the [kind] they are meant to form. A polygon stays an open outline until
 * [isRingClosed]: the collector closed it by clicking its first vertex again. Drawn above the
 * entities in the draft style; see [SurveyMapContent.build].
 */
data class DraftGeometry(
  val kind: MapDrawingKind,
  val vertices: List<LatLng>,
  val isRingClosed: Boolean = false,
) {
  /**
   * True once this is a valid geometry of [kind]: enough distinct vertices and, for a polygon, a
   * closed ring.
   */
  val isComplete: Boolean
    get() = isMapDrawingComplete(kind, vertices.distinct().size, isRingClosed)

  /** True while this is a polygon that the collector can close by clicking its first vertex. */
  val canCloseRing: Boolean
    get() =
      kind == MapDrawingKind.POLYGON &&
        !isRingClosed &&
        vertices.distinct().size >= kind.minVertices
}

/**
 * A geometry answer held by the form open in the web dashboard panel (any `geopoint`, `geotrace`,
 * or `geoshape` field with a value): the question's canonical [path] and [title], the geometry
 * [kind], and its [vertices]. Drawn above the entities in the "in-flow" style, between them and the
 * draft being drawn; clicking one jumps to its question. See [SurveyMapContent.build]. The
 * question's title labels the geometry unless [showsLabel] is false.
 */
data class FormGeometryOverlay(
  val path: String,
  val title: String,
  val kind: MapDrawingKind,
  val vertices: List<LatLng>,
  val showsLabel: Boolean = true,
)

/**
 * What a survey map draws, for [SurveyMapContent.build].
 *
 * @property pendingIds entities with pending uploads, drawn in the pending style.
 * @property userGps the user's location, in normalized coordinates around [anchor].
 * @property clusters the clusters to draw instead of individual features, or `null` when the map
 *   isn't clustering.
 * @property layers the survey's map layers; each feature is drawn in its layer's color, and points
 *   show the layer's icon.
 * @property draftGeometry a geometry being drawn for a form question, drawn above everything else
 *   in the draft style: its vertices, the line through them, and (for a polygon with at least 3
 *   vertices) the closed shape.
 * @property formGeometries the geometry answers already held by the open form, drawn in the in-flow
 *   style above the entities and below [draftGeometry], each labelled with its question title.
 * @property imagerySources enabled organization imagery sources (`"All users"` and survey-specific
 *   organization XYZ tile URLs) rendered on top of the selected basemap.
 * @property savedImagery the map areas saved for offline use to outline and draw.
 */
data class SurveyMapScene(
  val anchor: SurveyMapAnchor,
  val basemapType: BasemapType,
  val entities: List<GeospatialEntityItem>,
  val selectedEntityId: String?,
  val pendingIds: Set<String>,
  val userGps: Pair<Float, Float>,
  val isFollowingUser: Boolean,
  val clusters: List<MapFeatureCluster>? = null,
  val selectedClusterId: String? = null,
  val clusterHeader: (MapFeatureCluster) -> UiText = { UiText.Plain("") },
  val navigation: StraightLineNavigationState? = null,
  val place: SurveyPlaceItem? = null,
  val layers: List<MapLayerItem> = emptyList(),
  val draftGeometry: DraftGeometry? = null,
  val formGeometries: List<FormGeometryOverlay> = emptyList(),
  val imagerySources: List<ImagerySource> = emptyList(),
  val savedImagery: SavedImageryOnMap = SavedImageryOnMap(),
  val userLatLng: LatLng? = null,
  /** The entity under the mouse pointer, drawn slightly emphasized (web dashboard). */
  val hoveredEntityId: String? = null,
) {
  /** The position at normalized coordinates ([nx], [ny]) around [anchor]. */
  internal fun at(nx: Float, ny: Float): LatLng = anchor.toLatLng(nx.toDouble(), ny.toDouble())

  /** Where the user is. */
  internal val userLocation: LatLng
    get() = userLatLng ?: at(userGps.first, userGps.second)
}
