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
package org.openforis.collectone.v2.app.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.LocationLockState
import org.openforis.collectone.v2.app.domain.model.MapLayerItem
import org.openforis.collectone.v2.app.domain.model.OfflineRegionMode
import org.openforis.collectone.v2.app.domain.model.StraightLineVector
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.v2.app.domain.model.withLayerVisible
import org.openforis.collectone.v2.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.v2.app.domain.repository.LocationRepository
import org.openforis.collectone.v2.app.domain.repository.NavigationRepository
import org.openforis.collectone.v2.app.domain.repository.OfflineMapRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.PlaceRepository
import org.openforis.collectone.v2.app.domain.repository.SelectionRepository
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ClusterMapFeaturesUseCase
import org.openforis.collectone.v2.app.domain.usecase.ComputeWayfindingNavigationUseCase
import org.openforis.collectone.v2.app.ui.map.SurveyMapSession.Companion.ZOOM_STEP
import org.openforis.collectone.v2.app.ui.text.UiText
import org.openforis.collectone.v2.app.ui.text.wayfindingBadgeText
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.map.CameraPosition
import org.openforis.collectone.v2.map.LatLng as MapLatLng
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * ViewModel of the survey map viewport: camera, map layers, selection, and framing. Basemap and
 * imagery live in [SurveyMapImageryViewModel]; GPS and straight-line wayfinding live in
 * [SurveyMapWayfindingViewModel].
 */
class SurveyMapViewModel(
  private val surveyRepository: SurveyRepository,
  organizationRepository: OrganizationRepository,
  settingsRepository: SettingsRepository,
  private val locationRepository: LocationRepository,
  placeRepository: PlaceRepository,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  private val connectivityRepository: ConnectivityRepository,
  private val clusterMapFeatures: ClusterMapFeaturesUseCase = ClusterMapFeaturesUseCase(),
  computeWayfindingNavigation: ComputeWayfindingNavigationUseCase =
    ComputeWayfindingNavigationUseCase(),
  private val selectionRepository: SelectionRepository,
  private val navigationRepository: NavigationRepository,
  offlineMapRepository: OfflineMapRepository? = null,
) : ViewModel(viewModelScopeOn(dispatcher)), SurveyMapActions {

  private val uiStateBuilder =
    SurveyMapUiStateBuilder(
      clusterMapFeatures = clusterMapFeatures,
      computeWayfindingNavigation = computeWayfindingNavigation,
      canSaveMapAreas =
        offlineMapRepository != null &&
          offlineMapRepository.regionMode != OfflineRegionMode.UNAVAILABLE,
    )

  private val data: StateFlow<SurveyMapData> =
    observeSurveyMapData(
        surveyRepository = surveyRepository,
        organizationRepository = organizationRepository,
        settingsRepository = settingsRepository,
        placeRepository = placeRepository,
        connectivityRepository = connectivityRepository,
        offlineMapRepository = offlineMapRepository,
      )
      .stateIn(viewModelScope, SharingStarted.Eagerly, SurveyMapData())

  private val session = MutableStateFlow(SurveyMapSession())

  private val mutableEvents =
    MutableSharedFlow<SurveyMapEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of map actions that the app shell applies outside the map slice. */
  val events: Flow<SurveyMapEvent> = mutableEvents.asSharedFlow()

  val uiState: StateFlow<SurveyMapUiState> =
    combine(
        data,
        session,
        selectionRepository.selection,
        locationRepository.location,
        navigationRepository.target,
        uiStateBuilder::build,
      )
      .stateIn(viewModelScope, SharingStarted.Eagerly, SurveyMapUiState())

  init {
    var previousLocation = locationRepository.getLocationSnapshot()
    viewModelScope.launch {
      locationRepository.location.collect { next ->
        if (next != previousLocation) {
          val prev = previousLocation
          previousLocation = next
          session.update { it.withLocationDelta(prev, next) }
        }
      }
    }
    viewModelScope.launch {
      navigationRepository.target.collect { target ->
        if (target != null) {
          session.update {
            it.recentered().copy(isEntityBottomSheetExpanded = false, isLayersSheetOpen = false)
          }
        }
      }
    }
  }

  private fun emit(event: SurveyMapEvent) {
    mutableEvents.tryEmit(event)
  }

  /**
   * Resolves a [SurveyPlaceItem] by [placeId] among the selected or navigated-to place and the
   * survey's local places.
   */
  fun findPlaceById(placeId: String): SurveyPlaceItem? =
    findPlaceById(
      placeId,
      data.value,
      selectionRepository.selection.value,
      navigationRepository.target.value,
    )

  /** Returns session state, selection, navigation, and device location to their defaults. */
  fun reset() {
    connectivityRepository.reset()
    selectionRepository.clear()
    navigationRepository.clear()
    locationRepository.resetToDefaults()
    session.value = SurveyMapSession()
  }

  // --- Camera ---

  override fun panMap(deltaNormalizedX: Float, deltaNormalizedY: Float) {
    if (deltaNormalizedX == 0f && deltaNormalizedY == 0f) return
    session.update { it.pannedBy(deltaNormalizedX, deltaNormalizedY) }
  }

  override fun recenterMapOnUser() {
    session.update { it.recentered() }
  }

  override fun recenterMapOnEntity(entity: GeospatialEntityItem, targetScreenY: Float) {
    val (lng, lat) = entity.lngLatOr(data.value.anchor)
    val (nx, ny) = data.value.anchor.toNormalized(MapLatLng(lat, lng))
    val loc = locationRepository.location.value
    session.update { it.pannedTo(nx.toFloat(), ny.toFloat(), loc, targetScreenY) }
  }

  override fun recenterMapOnEntity(entityId: String, targetScreenY: Float) {
    val entity = data.value.entities.firstOrNull { it.id == entityId } ?: return
    recenterMapOnEntity(entity, targetScreenY)
  }

  override fun desiredMapCamera(): CameraPosition =
    session.value.desiredCamera(data.value.anchor, locationRepository.location.value)

  override fun syncMapCamera(camera: CameraPosition) {
    val anchor = data.value.anchor
    val loc = locationRepository.location.value
    val next = session.value.syncedTo(camera, anchor, loc)
    session.value = next
    if (!clusterMapFeatures.isClusteringActive(next.mapZoomDelta)) {
      selectionRepository.update { it.copy(selectedClusterId = null) }
    }
  }

  override fun syncMapZoomDelta(zoomDelta: Float) {
    if (zoomDelta.isNaN()) return
    val next = session.value.zoomedTo(zoomDelta, SurveyMapSession.SYNC_ZOOM_RANGE)
    session.value = next
    if (!clusterMapFeatures.isClusteringActive(next.mapZoomDelta)) {
      selectionRepository.update { it.copy(selectedClusterId = null) }
    }
  }

  override fun zoomMapBy(deltaZoom: Float) {
    if (deltaZoom == 0f) return
    val next =
      session.value.zoomedTo(
        session.value.mapZoomDelta + deltaZoom,
        SurveyMapSession.STEP_ZOOM_RANGE,
      )
    session.value = next
    if (!clusterMapFeatures.isClusteringActive(next.mapZoomDelta)) {
      selectionRepository.update { it.copy(selectedClusterId = null) }
    }
  }

  override fun zoomInMap() = zoomMapBy(ZOOM_STEP)

  override fun zoomOutMap() = zoomMapBy(-ZOOM_STEP)

  override fun resetMapZoom() {
    session.update { it.copy(mapZoomDelta = 0f) }
    selectionRepository.update { it.copy(selectedClusterId = null) }
  }

  // --- Layers sheet, layer visibility & framing ---

  override fun updateLayersSheetOpen(open: Boolean) {
    session.update { it.copy(isLayersSheetOpen = open) }
  }

  /**
   * Turns the area selection mode on or off: while on, the map outlines every saved area and the
   * layers sheet closes.
   */
  fun setOfflineAreaSelectionActive(active: Boolean) {
    session.update {
      it.copy(
        isSelectingOfflineArea = active,
        isLayersSheetOpen = if (active) false else it.isLayersSheetOpen,
      )
    }
  }

  /** Asks the map to frame [bounds] (e.g. a saved area shown from Offline maps). */
  fun frameBounds(bounds: LngLatBounds) {
    session.update {
      it.copy(
        framedBounds = bounds,
        framingEpoch = it.framingEpoch + 1,
        isCameraFollowingUser = false,
        locationLockState = LocationLockState.PANNED,
      )
    }
  }

  override fun clearFramedBounds() {
    session.update { it.copy(framedBounds = null) }
  }

  override fun toggleLayerVisibility(layerId: String) {
    val current = data.value
    val layers = current.mapLayers
    val layer = layers.firstOrNull { it.id == layerId } ?: return
    val nextVisible = !layer.isVisible
    val selectedEntity =
      selectionRepository.selection.value.entityId?.let { id ->
        current.entities.firstOrNull { it.id == id && it.layerId in current.visibleLayerIds }
      }
    if (!nextVisible && selectedEntity?.layerId == layerId) {
      selectionRepository.selectEntity(null, bumpEpoch = false, clearPlace = false)
      session.update { it.copy(isEntityBottomSheetExpanded = false) }
      emit(SurveyMapEvent.SelectionCleared)
    }
    storeMapLayers(layers.withLayerVisible(layerId, nextVisible))
  }

  private fun storeMapLayers(layers: List<MapLayerItem>) {
    viewModelScope.launch { surveyRepository.setMapLayers(layers) }
  }

  // --- Selection ---

  override fun selectEntity(entityId: String?) {
    selectionRepository.selectEntity(entityId, bumpEpoch = entityId != null, clearPlace = true)
    session.update {
      it.copy(
        isEntityBottomSheetExpanded = false,
        isLayersSheetOpen = if (entityId != null) false else it.isLayersSheetOpen,
      )
    }
    emit(SurveyMapEvent.EntitySelected(entityId))
  }

  /**
   * Shows [entityId] as the selected map feature without the side effects of [selectEntity], for
   * selections made from a list, a submission, or a form. Bumping the selection epoch makes the map
   * frame the feature again.
   */
  fun setSelectedEntity(entityId: String?, bumpSelectionEpoch: Boolean = false) {
    selectionRepository.selectEntity(entityId, bumpEpoch = bumpSelectionEpoch, clearPlace = false)
  }

  override fun updateEntityBottomSheetExpanded(expanded: Boolean) {
    session.update { it.copy(isEntityBottomSheetExpanded = expanded) }
  }

  override fun toggleEntityBottomSheetExpanded() {
    session.update { it.copy(isEntityBottomSheetExpanded = !it.isEntityBottomSheetExpanded) }
  }

  override fun selectCluster(clusterId: String?) {
    if (clusterId == null) {
      selectionRepository.update { it.copy(selectedClusterId = null) }
      return
    }
    val target =
      uiStateBuilder.clustersFor(data.value, session.value).firstOrNull { it.id == clusterId }
    if (target != null) {
      emit(SurveyMapEvent.ClusterSelected(target))
      zoomIntoCluster(clusterId)
    } else {
      selectionRepository.update { it.copy(selectedClusterId = null) }
    }
  }

  override fun zoomIntoCluster(clusterId: String) {
    val current = data.value
    val before = session.value
    val loc = locationRepository.location.value
    val clusters = uiStateBuilder.clustersFor(current, before)
    val target = clusters.firstOrNull { it.id == clusterId }
    if (target == null) {
      session.update {
        before.zoomedTo(before.mapZoomDelta + ZOOM_STEP, SurveyMapSession.STEP_ZOOM_RANGE)
      }
      selectionRepository.update { it.copy(selectedClusterId = null) }
      return
    }
    val visibleCount = clusters.sumOf { it.totalCount }
    val targetZoom =
      clusterMapFeatures.expansionZoomDelta(
        cluster = target,
        currentZoomDelta = before.mapZoomDelta,
        featureCount = visibleCount,
      )
    val next =
      before
        .pannedTo(target.normalizedX, target.normalizedY, loc)
        .zoomedTo(targetZoom, SurveyMapSession.STEP_ZOOM_RANGE)
    val refreshed =
      if (clusterMapFeatures.isClusteringActive(next.mapZoomDelta)) {
        uiStateBuilder.clustersFor(current, next).firstOrNull {
          it.id == target.id && it.totalCount == target.totalCount
        }
      } else {
        null
      }
    session.value = next
    selectionRepository.update { it.copy(selectedClusterId = refreshed?.id, entityId = null) }
  }

  override fun selectPlace(place: SurveyPlaceItem) {
    val resolved = place.resolvedForSelection()
    val anchor = data.value.anchor
    val (placeNx, placeNy) = anchor.toNormalized(resolved.position)
    val loc = locationRepository.location.value
    selectionRepository.selectPlace(resolved)
    session.update {
      it.copy(
        isCameraFollowingUser = false,
        locationLockState = LocationLockState.PANNED,
        mapPanOffsetX = (loc.normalizedX - placeNx).toFloat(),
        mapPanOffsetY = (loc.normalizedY - placeNy).toFloat(),
        mapZoomDelta =
          (resolved.targetZoom - anchor.zoom.toFloat()).coerceIn(SurveyMapSession.PLACE_ZOOM_RANGE),
        isEntityBottomSheetExpanded = false,
        isLayersSheetOpen = false,
      )
    }
    emit(SurveyMapEvent.PlaceSelected(resolved))
  }

  override fun clearSelectedPlace() {
    selectionRepository.update { it.copy(selectedPlace = null) }
  }
}

/** The distance and bearing a navigation notice shows, or nothing without a [vector]. */
internal fun wayfindingNoticeBadge(vector: StraightLineVector?): UiText =
  vector?.let(::wayfindingBadgeText) ?: UiText.Plain("")
