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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.ui.map.DraftGeometry
import org.openforis.collectone.app.ui.map.FormGeometryOverlay
import org.openforis.collectone.app.ui.map.SavedImageryOnMap
import org.openforis.collectone.app.ui.map.SurveyBasemaps
import org.openforis.collectone.app.ui.map.SurveyMap
import org.openforis.collectone.app.ui.map.SurveyMapIds
import org.openforis.collectone.app.ui.map.SurveyMapImageryUiState
import org.openforis.collectone.app.ui.map.SurveyMapScene
import org.openforis.collectone.app.ui.map.SurveyMapUiState
import org.openforis.collectone.app.ui.map.SurveyMarker
import org.openforis.collectone.app.ui.text.nameText
import org.openforis.collectone.core.forms.ui.MapDrawingKind
import org.openforis.collectone.map.GeoJsonSource
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.MapContent
import org.openforis.collectone.map.MapFeature
import org.openforis.collectone.map.MapMarker
import org.openforis.collectone.map.MarkerAnchor

/**
 * Builds [SurveyMap]s from app state. Pure functions of their inputs: the platform renderers and
 * the Compose marker layer only draw what these return.
 */
object SurveyMapContent {
  const val ENTITY_SOURCE = "survey-entities"

  const val OVERLAY_SOURCE = "survey-overlay"

  /** Most cluster balloons drawn at once, to keep the marker layer light. */
  private const val MAX_CLUSTER_MARKERS = 120

  /**
   * The main survey map (mobile and web dashboard) from the map viewport's [uiState], over the
   * basemap and imagery of [imagery].
   *
   * @param pendingIds entities with pending uploads, drawn in the pending style.
   * @param draftGeometry the geometry being drawn for a form question, if any (web dashboard).
   * @param formGeometries geometry answers held by the open form, if any (web dashboard).
   * @param hoveredEntityId the map feature under the mouse pointer, if any (web dashboard).
   */
  fun main(
    uiState: SurveyMapUiState,
    imagery: SurveyMapImageryUiState,
    pendingIds: Set<String>,
    showNavigation: Boolean,
    draftGeometry: DraftGeometry? = null,
    formGeometries: List<FormGeometryOverlay> = emptyList(),
    hoveredEntityId: String? = null,
  ): SurveyMap =
    build(
      uiState
        .scene(
          imagery = imagery,
          entities = uiState.survey.visibleMapEntities,
          selectedEntityId = uiState.selectedEntity?.id,
          pendingIds = pendingIds,
          isFollowingUser = uiState.camera.isCameraFollowingUser,
        )
        .copy(
          clusters = if (uiState.isMapClusteringActive) uiState.survey.mapFeatureClusters else null,
          selectedClusterId = uiState.selection.selectedClusterId,
          clusterHeader = { uiState.clusterCountText(it.entityFeatureCount) },
          navigation = if (showNavigation) uiState.wayfinding.activeNavigation else null,
          place = uiState.selection.selectedPlace,
          draftGeometry = draftGeometry,
          formGeometries = formGeometries,
          hoveredEntityId = hoveredEntityId,
        )
    )

  /** The map in a form's entity-reference step, showing the form's candidate [entities]. */
  fun entityRefForm(
    uiState: SurveyMapUiState,
    imagery: SurveyMapImageryUiState,
    entities: List<GeospatialEntityItem>,
    selectedEntityId: String?,
    pendingIds: Set<String>,
  ): SurveyMap =
    build(
      uiState.scene(
        imagery = imagery,
        entities = entities,
        selectedEntityId = selectedEntityId,
        pendingIds = pendingIds,
        isFollowingUser = uiState.camera.isCameraFollowingUser,
      )
    )

  /**
   * The map behind a GeoPoint question, highlighting the form's [selectedEntityId] and drawing the
   * question's answer ([capturedPoint], if any) as a feature of the map, so it stays on its
   * location however the map moves.
   */
  fun geoPointForm(
    uiState: SurveyMapUiState,
    imagery: SurveyMapImageryUiState,
    selectedEntityId: String?,
    pendingIds: Set<String>,
    isFollowingUser: Boolean,
    capturedPoint: FormGeometryOverlay? = null,
    userLatLng: LatLng? = null,
  ): SurveyMap =
    build(
      uiState
        .scene(
          imagery = imagery,
          entities = uiState.survey.visibleMapEntities,
          selectedEntityId = selectedEntityId,
          pendingIds = pendingIds,
          isFollowingUser = isFollowingUser,
        )
        .let { scene ->
          scene.copy(
            formGeometries = listOfNotNull(capturedPoint),
            userLatLng = userLatLng ?: scene.userLatLng,
          )
        }
    )

  /** A scene of [entities] over the basemap, layers, and imagery of the map viewport. */
  private fun SurveyMapUiState.scene(
    imagery: SurveyMapImageryUiState,
    entities: List<GeospatialEntityItem>,
    selectedEntityId: String?,
    pendingIds: Set<String>,
    isFollowingUser: Boolean,
  ) =
    SurveyMapScene(
      anchor = survey.anchor,
      basemapType = imagery.selectedBasemapType,
      entities = entities,
      selectedEntityId = selectedEntityId,
      pendingIds = pendingIds,
      userGps = camera.userGpsNormalizedX to camera.userGpsNormalizedY,
      isFollowingUser = isFollowingUser,
      layers = survey.mapLayers,
      imagerySources = imagery.enabledImagerySources,
      savedImagery = savedImageryOnMap(imagery),
      userLatLng = camera.userLatLng,
    )

  /**
   * The saved areas the map shows: those whose layers sheet switch is on, and every one while the
   * user frames a new area (outlined only, unless its switch is on too).
   */
  private fun SurveyMapUiState.savedImageryOnMap(imagery: SurveyMapImageryUiState) =
    SavedImageryOnMap(
      satellite =
        offline.savedSatelliteAreas
          .takeIf { imagery.isDownloadedSatelliteVisible || offline.isSelectingOfflineArea }
          .orEmpty(),
      terrain =
        offline.savedTerrainAreas
          .takeIf { imagery.isDownloadedTerrainVisible || offline.isSelectingOfflineArea }
          .orEmpty(),
      drawSatellite = imagery.isDownloadedSatelliteVisible,
      drawTerrain = imagery.isDownloadedTerrainVisible,
    )

  /** The native content and marker UI of [scene]. */
  fun build(scene: SurveyMapScene): SurveyMap {
    val satellite = scene.basemapType == BasemapType.SATELLITE
    val entities = SurveyMapEntityFeatures.EntityParts(scene)
    val overlays = SurveyMapOverlayFeatures.overlayParts(scene)
    val allMarkers =
      entities.markers + clusterMarkers(scene) + overlays.markers + userAndPlaceMarkers(scene)
    val baseTiles = if (satellite) SurveyBasemaps.Satellite else SurveyBasemaps.Streets
    val content =
      MapContent(
        basemap =
          SurveyBasemaps.withImagerySources(
            SurveyBasemaps.withSavedImagery(baseTiles, scene.savedImagery),
            scene.imagerySources,
          ),
        sources =
          listOf(
            GeoJsonSource(
              OVERLAY_SOURCE,
              SurveyMapOverlayFeatures.savedAreaOutlines(scene.savedImagery) +
                SurveyMapHover.features(scene, entities.features) +
                overlays.features,
            ),
            GeoJsonSource(ENTITY_SOURCE, entities.features),
          ),
        layers =
          SurveyMapStyleLayers.layers(satellite, entities.palette, entities.icons.keys.toList()),
        icons = entities.icons.values.toList(),
        markers = allMarkers.map { it.first },
        userLocation = scene.userLocation,
      )
    return SurveyMap(content, allMarkers.associate { (marker, ui) -> marker.id to ui })
  }

  private fun clusterMarkers(scene: SurveyMapScene): List<Pair<MapMarker, SurveyMarker>> =
    scene.clusters
      .orEmpty()
      .take(MAX_CLUSTER_MARKERS)
      .sortedBy { it.id == scene.selectedClusterId }
      .map { cluster ->
        MapMarker(
          SurveyMapIds.cluster(cluster.id),
          scene.at(cluster.normalizedX, cluster.normalizedY),
        ) to
          SurveyMarker.ClusterBalloon(
            header = scene.clusterHeader(cluster),
            chips =
              cluster.entityFeatureSymbolGroups.map { group ->
                SurveyMarker.ClusterChip(
                  symbol = if (group.isNoSymbolGroup) "" else group.markerSymbol,
                  color = Color(0xFF000000 or (group.colorHex and 0xFFFFFF)),
                  count = group.count,
                )
              },
            selected = cluster.id == scene.selectedClusterId,
          )
      }

  /** The user's location chip and the place picked from search, if any. */
  private fun userAndPlaceMarkers(scene: SurveyMapScene): List<Pair<MapMarker, SurveyMarker>> {
    val navigation = scene.navigation
    val userChip =
      when {
        navigation != null ->
          SurveyMarker.UserChip(
            SurveyMarker.UserChipMode.NAVIGATING,
            bearing = "${navigation.vector.bearingDegrees}° ${navigation.vector.cardinalDirection}",
          )
        scene.isFollowingUser -> SurveyMarker.UserChip(SurveyMarker.UserChipMode.CENTERED)
        else -> SurveyMarker.UserChip(SurveyMarker.UserChipMode.GPS)
      }
    val user =
      MapMarker(SurveyMapIds.USER, scene.userLocation, MarkerAnchor.TOP, DpOffset(0.dp, 12.dp)) to
        userChip
    val place =
      scene.place?.let {
        MapMarker(SurveyMapIds.place(it.id), it.position, MarkerAnchor.CENTER) to
          SurveyMarker.Place(it.nameText())
      }
    return listOfNotNull(user, place)
  }

  /**
   * Overlay features for a [draft] being drawn: every vertex, the line through them (also the open
   * outline of a polygon whose ring isn't closed yet), and the filled polygon once its ring is
   * closed. The first vertex of a polygon that can be closed is marked as the one to click
   * ([KIND_DRAFT_CLOSING_VERTEX]).
   */
  fun draftFeatures(draft: DraftGeometry): List<MapFeature> {
    val vertices = draft.vertices
    val features = mutableListOf<MapFeature>()
    when {
      draft.kind == MapDrawingKind.POLYGON && draft.isComplete ->
        features +=
          MapFeature(
            DRAFT_SHAPE_ID,
            Geometry.Polygon(listOf(vertices)),
            mapOf(PROP_KIND to KIND_DRAFT_POLYGON),
          )
      draft.kind != MapDrawingKind.POINT && vertices.size >= 2 ->
        features +=
          MapFeature(
            DRAFT_SHAPE_ID,
            Geometry.LineString(vertices),
            mapOf(PROP_KIND to KIND_DRAFT_LINE),
          )
    }
    vertices.forEachIndexed { i, vertex ->
      val kind = if (i == 0 && draft.canCloseRing) KIND_DRAFT_CLOSING_VERTEX else KIND_DRAFT_VERTEX
      features += MapFeature(draftVertexId(i), Geometry.Point(vertex), mapOf(PROP_KIND to kind))
    }
    return features
  }

  /** Feature id of the draft's line or polygon. */
  const val DRAFT_SHAPE_ID = "draft-shape"

  /** Feature id of the draft's [index]th vertex. */
  fun draftVertexId(index: Int) = "$DRAFT_VERTEX_ID_PREFIX$index"

  /** The index of the draft vertex with feature id [featureId], or `null` if it isn't one. */
  fun draftVertexIndexOf(featureId: String): Int? =
    featureId
      .takeIf { it.startsWith(DRAFT_VERTEX_ID_PREFIX) }
      ?.removePrefix(DRAFT_VERTEX_ID_PREFIX)
      ?.toIntOrNull()

  private const val DRAFT_VERTEX_ID_PREFIX = "draft-vertex-"

  /**
   * Overlay features for a geometry answer of the open form: the shape (a point, a line, or a
   * closed polygon; a polygon short of 3 vertices draws as a line) plus a circle per vertex of
   * lines and polygons. All ids map back to the question with [SurveyMapIds.formGeometryPathOf].
   */
  internal fun formGeometryFeatures(overlay: FormGeometryOverlay): List<MapFeature> {
    val vertices = overlay.vertices
    if (vertices.isEmpty()) return emptyList()
    val shapeId = SurveyMapIds.formGeometry(overlay.path)
    val features = mutableListOf<MapFeature>()
    when {
      overlay.kind == MapDrawingKind.POINT ->
        features +=
          MapFeature(shapeId, Geometry.Point(vertices.first()), mapOf(PROP_KIND to KIND_FORM_POINT))
      overlay.kind == MapDrawingKind.POLYGON && vertices.size >= 3 ->
        features +=
          MapFeature(
            shapeId,
            Geometry.Polygon(listOf(vertices)),
            mapOf(PROP_KIND to KIND_FORM_POLYGON),
          )
      vertices.size >= 2 ->
        features +=
          MapFeature(shapeId, Geometry.LineString(vertices), mapOf(PROP_KIND to KIND_FORM_LINE))
    }
    if (overlay.kind != MapDrawingKind.POINT) {
      vertices.forEachIndexed { i, vertex ->
        features +=
          MapFeature(
            SurveyMapIds.formGeometryVertex(overlay.path, i),
            Geometry.Point(vertex),
            mapOf(PROP_KIND to KIND_FORM_VERTEX),
          )
      }
    }
    return features
  }

  /**
   * The question-title label of a form geometry answer: under a point, at the vertex centroid of a
   * line or polygon. `null` for an empty answer, or one that shows no label.
   */
  internal fun formGeometryMarker(overlay: FormGeometryOverlay): Pair<MapMarker, SurveyMarker>? {
    val vertices = overlay.vertices
    if (vertices.isEmpty() || !overlay.showsLabel) return null
    val id = SurveyMapIds.formGeometry(overlay.path)
    val label = SurveyMarker.FormQuestion(overlay.title.ifBlank { overlay.path }, overlay.kind)
    val marker =
      if (overlay.kind == MapDrawingKind.POINT) {
        MapMarker(id, vertices.first(), MarkerAnchor.TOP, DpOffset(0.dp, 8.dp))
      } else {
        val center =
          LatLng(
            vertices.sumOf { it.latitude } / vertices.size,
            vertices.sumOf { it.longitude } / vertices.size,
          )
        MapMarker(id, center, MarkerAnchor.CENTER)
      }
    return marker to label
  }

  /** Feature properties the layers style by. */
  const val PROP_KIND = "kind"

  const val PROP_VARIANT = "variant"

  internal const val PROP_STROKE = "stroke"

  internal const val PROP_FILL = "fill"

  internal const val PROP_FILL_STYLE = "fillStyle"

  internal const val PROP_PIN = "pin"

  internal const val PROP_VERTEX_SIZE = "vertexSize"

  const val KIND_POINT = "point"

  const val KIND_LINE = "line"

  const val KIND_POLYGON = "polygon"

  const val KIND_VERTEX = "vertex"

  const val KIND_SUBPLOT = "subplot"

  internal const val KIND_SAVED_SATELLITE = "saved-satellite"

  internal const val KIND_SAVED_TERRAIN = "saved-terrain"

  internal const val KIND_NAV = "navigation"

  internal const val KIND_NAV_TARGET = "navigation-target"

  const val KIND_DRAFT_LINE = "draft-line"

  const val KIND_DRAFT_POLYGON = "draft-polygon"

  const val KIND_DRAFT_VERTEX = "draft-vertex"

  /** The first vertex of a draft polygon that is ready to be closed by clicking it. */
  const val KIND_DRAFT_CLOSING_VERTEX = "draft-closing-vertex"

  const val KIND_FORM_POINT = "form-point"

  const val KIND_FORM_LINE = "form-line"

  const val KIND_FORM_POLYGON = "form-polygon"

  const val KIND_FORM_VERTEX = "form-vertex"

  /** How a feature is emphasized. */
  object Variant {
    const val SELECTED = "selected"
    const val SELECTED_PENDING = "selected-pending"
    const val PENDING = "pending"
    const val NORMAL = "normal"
  }

  /** Fill-opacity overrides on top of [Variant]. */
  internal object FillStyle {
    const val SELECTED_SUBPLOTS = "selected-subplots"
  }
}
