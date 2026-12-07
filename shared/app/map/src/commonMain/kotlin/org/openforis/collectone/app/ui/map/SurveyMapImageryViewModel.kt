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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.domain.model.OfflineImageryType
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.OverlayTileUrlRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn

/**
 * ViewModel of the survey map's basemap and imagery: the basemap type, which imagery sources of the
 * active survey's organizations are on, the pinned historical scene, and whether saved imagery
 * shows.
 *
 * It keeps the latest [SurveyMapImageryData] read from the repositories and its own
 * [SurveyMapImagerySession] (what the user switched on), and derives [uiState] from both. When
 * [overlayTileUrls] is given, an [OverlayTileUrlRefresher] keeps the tile URLs of the enabled Earth
 * Engine sources resolved.
 */
class SurveyMapImageryViewModel(
  surveyRepository: SurveyRepository,
  organizationRepository: OrganizationRepository,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  overlayTileUrls: OverlayTileUrlRepository? = null,
) : ViewModel(viewModelScopeOn(dispatcher)), SurveyMapImageryActions {

  private val data: StateFlow<SurveyMapImageryData> =
    observeSurveyMapImageryData(surveyRepository, organizationRepository)
      .stateIn(viewModelScope, SharingStarted.Eagerly, SurveyMapImageryData())

  private val session = MutableStateFlow(SurveyMapImagerySession())

  val uiState: StateFlow<SurveyMapImageryUiState> =
    combine(data, session, ::surveyMapImageryUiState)
      .stateIn(viewModelScope, SharingStarted.Eagerly, SurveyMapImageryUiState())

  init {
    if (overlayTileUrls != null) {
      OverlayTileUrlRefresher(viewModelScope, overlayTileUrls, session) { session.update(it) }
        .start(data)
    }
  }

  /** Returns the basemap and imagery choices to their defaults. */
  fun reset() {
    session.value = SurveyMapImagerySession()
  }

  override fun selectBasemapType(type: BasemapType) {
    session.update { it.copy(selectedBasemapType = type) }
  }

  override fun toggleBasemapType() {
    selectBasemapType(
      if (session.value.selectedBasemapType == BasemapType.SATELLITE) BasemapType.NORMAL
      else BasemapType.SATELLITE
    )
  }

  override fun toggleImagerySource(sourceId: String) {
    session.update {
      val ids = it.enabledImagerySourceIds
      it.copy(enabledImagerySourceIds = if (sourceId in ids) ids - sourceId else ids + sourceId)
    }
  }

  override fun toggleDownloadedImagery(type: OfflineImageryType) {
    session.update {
      val hidden = it.hiddenDownloadedImagery
      it.copy(hiddenDownloadedImagery = if (type in hidden) hidden - type else hidden + type)
    }
  }

  /**
   * Shows [overlay] (an XYZ tile source, e.g. a historical scene from the web dashboard's time
   * series) above every other imagery layer, replacing the previous one; `null` removes it.
   */
  fun showPinnedScene(overlay: ImagerySource?) {
    session.update { it.copy(pinnedSceneOverlay = overlay) }
  }
}

/**
 * Session state of the survey map's basemap and imagery: what the user switched on in this
 * ViewModel's lifetime. None of it is persisted.
 */
internal data class SurveyMapImagerySession(
  val selectedBasemapType: BasemapType = BasemapType.NORMAL,
  val enabledImagerySourceIds: Set<String> = emptySet(),
  val resolvedOverlayTileUrls: Map<String, String> = emptyMap(),
  val pinnedSceneOverlay: ImagerySource? = null,
  val hiddenDownloadedImagery: Set<OfflineImageryType> = emptySet(),
)

/** What the map's imagery reads from the local data store, as one snapshot. */
internal data class SurveyMapImageryData(
  val surveys: List<SurveyPreviewItem> = emptyList(),
  val activeSurveyId: String = "",
  val organizations: List<Organization> = emptyList(),
) {
  /** The active survey, or the first one while the active ID is unknown or stale. */
  val activeSurvey: SurveyPreviewItem?
    get() = surveys.firstOrNull { it.id == activeSurveyId } ?: surveys.firstOrNull()
}

/** Observes the [SurveyMapImageryData] snapshot. */
internal fun observeSurveyMapImageryData(
  surveyRepository: SurveyRepository,
  organizationRepository: OrganizationRepository,
): Flow<SurveyMapImageryData> =
  combine(
    surveyRepository.observeSurveys(),
    surveyRepository.observeActiveSurveyId(),
    organizationRepository.observeOrganizations(),
    ::SurveyMapImageryData,
  )

/** Derives [SurveyMapImageryUiState] from the store snapshot and the session state. */
internal fun surveyMapImageryUiState(
  data: SurveyMapImageryData,
  session: SurveyMapImagerySession,
): SurveyMapImageryUiState {
  val organizations = data.organizations
  val allUsersOrganization =
    organizations.firstOrNull { it.id == Organization.ALL_USERS_ID }
      ?: organizations.firstOrNull { it.isSynthetic }
  // The survey's own organization; a survey shared with all users has none to show.
  val surveyOrganization =
    data.activeSurvey
      ?.organizationId
      ?.let { id -> organizations.firstOrNull { it.id == id } }
      ?.takeIf { !it.isAllUsers }
  val configuredIds = data.activeSurvey?.imagerySourceIds.orEmpty().toSet()
  return SurveyMapImageryUiState(
    selectedBasemapType = session.selectedBasemapType,
    allUsersImagerySources =
      allUsersOrganization?.imagerySources.orEmpty().filter { it.id in configuredIds },
    activeSurveyOrganizationImagerySources =
      surveyOrganization?.imagerySources.orEmpty().filter { it.id in configuredIds },
    enabledImagerySourceIds = session.enabledImagerySourceIds,
    resolvedOverlayTileUrls = session.resolvedOverlayTileUrls,
    pinnedSceneOverlay = session.pinnedSceneOverlay,
    isDownloadedSatelliteVisible = OfflineImageryType.SATELLITE !in session.hiddenDownloadedImagery,
    isDownloadedTerrainVisible = OfflineImageryType.TERRAIN !in session.hiddenDownloadedImagery,
  )
}
