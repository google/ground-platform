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

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.openforis.collectone.v2.app.domain.model.OfflineRegionMode
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.v2.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.v2.app.domain.repository.LocationRepository
import org.openforis.collectone.v2.app.domain.repository.OfflineMapRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.OverlayTileUrlRepository
import org.openforis.collectone.v2.app.domain.repository.PlaceRepository
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ClusterMapFeaturesUseCase
import org.openforis.collectone.v2.app.domain.usecase.ComputeWayfindingNavigationUseCase

/**
 * What the survey map's parts share: what the map reads from the local data store, its own session
 * (camera, selection, navigation), the screen state derived from both, the events it publishes, and
 * the repositories and use cases it works through.
 */
internal class SurveyMapState(
  val scope: CoroutineScope,
  val surveyRepository: SurveyRepository,
  val organizationRepository: OrganizationRepository,
  val settingsRepository: SettingsRepository,
  val locationRepository: LocationRepository,
  val placeRepository: PlaceRepository,
  val connectivityRepository: ConnectivityRepository,
  val clusterMapFeatures: ClusterMapFeaturesUseCase,
  val computeWayfindingNavigation: ComputeWayfindingNavigationUseCase,
  val overlayTileUrls: OverlayTileUrlRepository? = null,
  val offlineMapRepository: OfflineMapRepository? = null,
) {
  private val viewModelScope
    get() = scope

  val uiStateBuilder =
    SurveyMapUiStateBuilder(
      clusterMapFeatures = clusterMapFeatures,
      computeWayfindingNavigation = computeWayfindingNavigation,
      canSaveMapAreas =
        offlineMapRepository != null &&
          offlineMapRepository.regionMode != OfflineRegionMode.UNAVAILABLE,
    )

  val wayfinding = SurveyMapWayfinding(computeWayfindingNavigation)

  val data: StateFlow<SurveyMapData> =
    observeSurveyMapData(
        surveyRepository = surveyRepository,
        organizationRepository = organizationRepository,
        settingsRepository = settingsRepository,
        placeRepository = placeRepository,
        connectivityRepository = connectivityRepository,
        offlineMapRepository = offlineMapRepository,
      )
      .stateIn(viewModelScope, SharingStarted.Eagerly, SurveyMapData())

  val session =
    MutableStateFlow(SurveyMapSession(location = locationRepository.getLocationSnapshot()))

  // Events are fire-and-forget notices for the shell; when nobody collects (e.g. between sessions)
  // the oldest are dropped rather than suspending an action.
  val mutableEvents =
    MutableSharedFlow<SurveyMapEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of map actions that the app shell applies outside the map slice. */
  val events: Flow<SurveyMapEvent> = mutableEvents.asSharedFlow()

  val uiState: StateFlow<SurveyMapUiState> =
    combine(data, session, uiStateBuilder::build)
      .stateIn(viewModelScope, SharingStarted.Eagerly, SurveyMapUiState())

  init {
    if (overlayTileUrls != null) {
      OverlayTileUrlRefresher(viewModelScope, overlayTileUrls, session).start(data)
    }
  }

  /**
   * Resolves a [SurveyPlaceItem] by [placeId] among the selected or navigated-to place and the
   * survey's local places.
   */
  fun findPlaceById(placeId: String): SurveyPlaceItem? =
    findPlaceById(placeId, data.value, session.value)

  /** Returns session state to its defaults and the device location to its default reading. */
  fun reset() {
    connectivityRepository.reset()
    session.value = SurveyMapSession(location = locationRepository.resetToDefaults())
  }

  companion object {
    /** Zoom change of one zoom button press (and of tapping an unknown cluster). */
    const val ZOOM_STEP = 0.75f

    /** Bounds of the simulated GPS location in normalized map space. */
    const val GPS_MIN = 0.10f
    const val GPS_MAX = 0.90f

    /** Distance from the target under which a navigation step lands on it. */
    const val ARRIVAL_METERS = 18
  }
}
