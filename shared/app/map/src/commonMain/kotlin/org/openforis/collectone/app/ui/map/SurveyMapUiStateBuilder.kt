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

import org.openforis.collectone.app.domain.model.LayerSourceType
import org.openforis.collectone.app.domain.model.MapFeatureCluster
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.StraightLineNavigationState
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.toClusterFeatures
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.app.domain.repository.NavigationTargetState
import org.openforis.collectone.app.domain.repository.SelectionState
import org.openforis.collectone.app.domain.usecase.ClusterMapFeaturesUseCase
import org.openforis.collectone.app.domain.usecase.ComputeWayfindingNavigationUseCase
import org.openforis.collectone.app.domain.usecase.WayfindingOrigin

/**
 * Derives [SurveyMapUiState] from [SurveyMapData], [SurveyMapSession], [SelectionState],
 * [DeviceLocationSnapshot], and [NavigationTargetState], memoizing clusters across pans.
 *
 * @param canSaveMapAreas whether this device can save map areas; fixed for the ViewModel's life.
 */
internal class SurveyMapUiStateBuilder(
  private val clusterMapFeatures: ClusterMapFeaturesUseCase,
  private val computeWayfindingNavigation: ComputeWayfindingNavigationUseCase,
  private val canSaveMapAreas: Boolean,
) {
  private var cachedClustersKey: String = ""
  private var cachedClustersResult: List<MapFeatureCluster> = emptyList()

  fun build(
    data: SurveyMapData,
    session: SurveyMapSession,
    selection: SelectionState = SelectionState(),
    location: DeviceLocationSnapshot = DeviceLocationSnapshot(),
    navigationTarget: NavigationTargetState? = null,
  ): SurveyMapUiState {
    val organizations = data.organizations
    val surveyOrganization =
      data.activeSurvey
        ?.organizationId
        ?.let { id -> organizations.firstOrNull { it.id == id } }
        ?.takeIf { !it.isAllUsers }
    return SurveyMapUiState(
      survey = surveyState(data, session, surveyOrganization),
      isLayersSheetOpen = session.isLayersSheetOpen,
      offline = offlineState(data, session),
      camera = cameraState(data, session, location),
      selection =
        SurveyMapSelectionState(
          selectedEntityId = selection.entityId,
          entitySelectionEpoch = selection.entitySelectionEpoch,
          isEntityBottomSheetExpanded = session.isEntityBottomSheetExpanded,
          selectedClusterId = selection.selectedClusterId,
          selectedPlace =
            selection.selectedPlaceId?.let {
              findPlaceById(it, data, selection, navigationTarget)
            },
          isOnline = data.isOnline,
        ),
      wayfinding =
        SurveyMapWayfindingState(
          navigationTargetKind = navigationTarget?.kind,
          navigationTargetId = navigationTarget?.targetId,
          activeNavigation = activeNavigation(data, selection, location, navigationTarget),
        ),
    )
  }

  private fun surveyState(
    data: SurveyMapData,
    session: SurveyMapSession,
    surveyOrganization: Organization?,
  ): SurveyMapDataState {
    val visibleLayerIds = data.visibleLayerIds
    val entities = data.entities
    return SurveyMapDataState(
      activeSurveyId = data.activeSurveyId,
      anchor = data.anchor,
      surveyLocationLabel = data.activeSurvey?.location.orEmpty(),
      activeSurveyOrganizationName = surveyOrganization?.name,
      mapLayers = data.mapLayers,
      entities = entities,
      visibleMapEntities = entities.filter { it.layerId in visibleLayerIds },
      mapFeatureClusters = clustersFor(data, session),
      activeEntitiesCountNoun = countNoun(data),
    )
  }

  private fun offlineState(data: SurveyMapData, session: SurveyMapSession) =
    SurveyMapOfflineState(
      canSaveMapAreas = canSaveMapAreas,
      savedSatelliteAreas = data.savedImagery.satellite,
      savedTerrainAreas = data.savedImagery.terrain,
      isSelectingOfflineArea = session.isSelectingOfflineArea,
      framedBounds = session.framedBounds,
      framingEpoch = session.framingEpoch,
    )

  private fun cameraState(
    data: SurveyMapData,
    session: SurveyMapSession,
    location: DeviceLocationSnapshot,
  ) =
    SurveyMapCameraState(
      userGpsNormalizedX = location.normalizedX,
      userGpsNormalizedY = location.normalizedY,
      userLatLng = location.latLngOrNull(),
      hasKnownLocation = location.hasLocation,
      userGpsCoordinatesLabel = location.coordinatesLabel,
      gnssAccuracyMeters = location.gnssAccuracyMeters,
      unitSystem = data.unitSystem,
      isCameraFollowingUser = session.isCameraFollowingUser,
      locationLockState = session.locationLockState,
      mapPanOffsetX = session.mapPanOffsetX,
      mapPanOffsetY = session.mapPanOffsetY,
      mapZoomDelta = session.mapZoomDelta,
      mapScaleBarSpec =
        clusterMapFeatures.computeScaleBarSpec(
          baseZoom = data.anchor.zoom,
          latitudeDeg = session.desiredCamera(data.anchor, location).center.latitude,
          mapZoomDelta = session.mapZoomDelta,
        ),
    )

  private fun countNoun(data: SurveyMapData): MapFeatureNoun {
    val entities = data.entities
    if (entities.isEmpty()) return MapFeatureNoun.Generic
    return data.mapLayers
      .filter { layer ->
        layer.isVisible &&
          layer.sourceType == LayerSourceType.ENTITY_DATASET &&
          entities.any { it.layerId == layer.id }
      }
      .singleOrNull()
      ?.takeIf { it.singularNoun.isNotBlank() && it.pluralNoun.isNotBlank() }
      ?.let { MapFeatureNoun.OfLayer(it.singularNoun, it.pluralNoun) } ?: MapFeatureNoun.Generic
  }

  /**
   * Clusters of the visible map features at the session's zoom (none while zoomed in past
   * clustering), memoized on the features, the visible layers, the anchor, and the zoom.
   */
  fun clustersFor(data: SurveyMapData, session: SurveyMapSession): List<MapFeatureCluster> {
    if (!clusterMapFeatures.isClusteringActive(session.mapZoomDelta)) return emptyList()
    val key =
      "${data.entities.hashCode()}:${data.visibleLayerIds.hashCode()}:${data.anchor.hashCode()}:" +
        "${session.mapZoomDelta}"
    if (key == cachedClustersKey) return cachedClustersResult
    val visibleLayerIds = data.visibleLayerIds
    val visibleFeatures =
      data.entities.filter { it.layerId in visibleLayerIds }.toClusterFeatures(data.anchor)
    val computed =
      clusterMapFeatures(
        features = visibleFeatures,
        radiusNormalized =
          clusterMapFeatures.clusterRadiusNormalized(session.mapZoomDelta, visibleFeatures.size),
      )
    cachedClustersKey = key
    cachedClustersResult = computed
    return computed
  }

  /** The navigation line to [navigationTarget], or `null` when not navigating or unresolved. */
  fun activeNavigation(
    data: SurveyMapData,
    selection: SelectionState,
    location: DeviceLocationSnapshot,
    navigationTarget: NavigationTargetState?,
  ): StraightLineNavigationState? {
    if (!location.hasLocation) return null
    return computeWayfindingNavigation.resolveActiveNavigationState(
      navigationTargetKind = navigationTarget?.kind,
      navigationTargetId = navigationTarget?.targetId,
      origin =
        WayfindingOrigin(
          hasLocation = location.hasLocation,
          latLng = location.latLngOrNull(),
          normalizedX = location.normalizedX,
          normalizedY = location.normalizedY,
          anchor = data.anchor,
          unitSystem = data.unitSystem,
        ),
      entities = data.entities,
      allSubmissions = data.allSubmissions,
      submissionGeometries = data.submissionGeometries,
      findPlaceById = { findPlaceById(it, data, selection, navigationTarget) },
    )
  }
}

/**
 * Resolves a place by [placeId]: the selected place first, then the navigation target (both are
 * snapshots, so they survive the search results changing), then the survey's local places.
 */
internal fun findPlaceById(
  placeId: String,
  data: SurveyMapData,
  selection: SelectionState,
  navigationTarget: NavigationTargetState?,
): SurveyPlaceItem? =
  selection.selectedPlace?.takeIf { it.id == placeId }
    ?: navigationTarget?.place?.takeIf { it.id == placeId }
    ?: data.localPlaces.firstOrNull { it.id == placeId }
