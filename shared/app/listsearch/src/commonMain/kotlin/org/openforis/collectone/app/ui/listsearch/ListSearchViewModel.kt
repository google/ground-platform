/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.ui.listsearch

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.EntityDatasetFeaturesGroup
import org.openforis.collectone.app.domain.model.EntityStatusFilterOption
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.configuredDatasetStatusOptions
import org.openforis.collectone.app.domain.model.entityDatasetLayersIn
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.domain.model.statusLabelKey
import org.openforis.collectone.app.domain.model.surveyStatusFilterChips
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.app.domain.repository.PlaceRepository
import org.openforis.collectone.app.domain.repository.SurveyContent
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.SearchPlacesUseCase
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.saveInto
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn

/** Intents of the searchable list's search field and status filter. */
interface ListSearchActions {
  /** Searches the map features and places for [query]; places are looked up live while online. */
  fun updateQuery(query: String)

  /** Clears the query, listing every entity matching the active status filter again. */
  fun clearQuery()

  /**
   * Filters the entities of every dataset to those whose workflow status has the label [status], or
   * shows all statuses when `null` or blank.
   */
  fun updateStatusFilter(status: String?)

  /**
   * Toggles filtering the entities of every dataset by the status label [status] (selecting it, or
   * clearing the filter if it is already the active one).
   */
  fun toggleStatusFilter(status: String)

  /** Clears the active status filter. */
  fun clearStatusFilter()
}

/**
 * ViewModel of the searchable list's search (the mobile Main Survey's list and the web dashboard's
 * left-hand panel): the query and status filter, kept across Android process death, the active
 * survey's map features they match, and the places [query] matches in the survey's gazetteer and
 * the live geocoder. Going offline drops the geocoder's results; coming back online searches the
 * current query again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListSearchViewModel(
  surveyRepository: SurveyRepository,
  private val placeRepository: PlaceRepository,
  private val connectivityRepository: ConnectivityRepository,
  private val searchPlaces: SearchPlacesUseCase,
  /**
   * Whether the client ignores the device's connectivity and is always online (the web console):
   * then places are searched even while the device reports being offline.
   */
  private val isAlwaysOnline: Boolean = false,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  /** Keeps the query and status filter across Android process death. */
  savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel(viewModelScopeOn(dispatcher)), ListSearchActions {
  /** Everything the search reads from the local data store. */
  private data class Data(
    val surveys: List<SurveyPreviewItem> = emptyList(),
    val activeSurveyId: String = "",
    val content: SurveyContent = SurveyContent(),
    val localPlaces: List<SurveyPlaceItem> = emptyList(),
    val isOnline: Boolean = true,
  ) {
    /** The active survey, or the first one when none is active. */
    val activeSurvey: SurveyPreviewItem?
      get() = surveys.firstOrNull { it.id == activeSurveyId } ?: surveys.firstOrNull()

    /** The longitude and latitude the active survey's map centers on. */
    val center: Pair<Double, Double>
      get() =
        SurveyMapAnchor.fromSurvey(activeSurvey, content.entities).center.let {
          it.longitude to it.latitude
        }
  }

  /** Session (non-persisted, except the query and status filter) state. */
  private data class Session(
    val query: String = "",
    val selectedStatuses: Set<String> = emptySet(),
    val isSearchingPlaces: Boolean = false,
    val geocoderPlaces: List<SurveyPlaceItem> = emptyList(),
  )

  private val data: StateFlow<Data> =
    combine(
        surveyRepository.observeSurveys(),
        surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
          surveyRepository.observeSurveyContent(id).map { id to it }
        },
        placeRepository.observeLocalPlaces(),
        connectivityRepository.observeIsOnline(),
      ) { surveys, (activeId, content), places, isOnline ->
        Data(
          surveys = surveys,
          activeSurveyId = activeId,
          content = content,
          localPlaces = places,
          isOnline = isAlwaysOnline || isOnline,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, Data())

  private val session =
    MutableStateFlow(
      Session(
        query = savedState[QUERY_KEY] ?: "",
        selectedStatuses = decodeSavedStatuses(savedState.get<String?>(STATUS_FILTER_KEY)),
      )
    )

  // Built on every change rather than with `combine`, because the geocoder delivers its results on
  // another thread: each change publishes a state built from the latest data and session, so the
  // caller reads its own change right away.
  private val _uiState = MutableStateFlow(buildUiState(data.value, session.value))

  val uiState: StateFlow<ListSearchUiState> = _uiState.asStateFlow()

  init {
    saveInto(savedState, QUERY_KEY, session) { it.query }
    saveInto(savedState, STATUS_FILTER_KEY, session) { encodeSavedStatuses(it.selectedStatuses) }
    var previousSurveyId = data.value.activeSurveyId
    viewModelScope.launch {
      data.collect { latest ->
        if (
          previousSurveyId.isNotEmpty() &&
            latest.activeSurveyId.isNotEmpty() &&
            latest.activeSurveyId != previousSurveyId
        ) {
          session.update { it.copy(selectedStatuses = emptySet()) }
        }
        previousSurveyId = latest.activeSurveyId
        publish()
      }
    }
    if (!isAlwaysOnline) {
      viewModelScope.launch {
        // Skip the initial connectivity snapshot; only transitions after launch clear or retry
        // remote place lookups.
        connectivityRepository.observeIsOnline().drop(1).collect(::onConnectivityChanged)
      }
    }
  }

  private fun buildUiState(data: Data, session: Session): ListSearchUiState {
    val content = data.content
    val datasetLayers = content.entities.entityDatasetLayersIn(content.mapLayers)
    val statusFilterChips =
      if (content.entities.isEmpty()) {
        emptyList()
      } else {
        content.entities.surveyStatusFilterChips(
          configuredOptions = configuredStatusOptions(content),
          selectedStatuses = session.selectedStatuses,
        )
      }
    // No chip is selected in a survey that does not use status, so a status kept from another
    // survey filters nothing there.
    val selectedStatuses = statusFilterChips.filter { it.isSelected }.map { it.status }.toSet()
    val selectedStatus = selectedStatuses.firstOrNull()
    val matchedIds = HashSet<String>()
    val entityGroups = mutableListOf<EntityDatasetFeaturesGroup>()

    content.entities
      .groupBy { it.datasetId.ifBlank { it.datasetName } }
      .forEach { (datasetKey, allDatasetEntities) ->
        val matched = matchingEntities(allDatasetEntities, session.query, selectedStatuses)
        if (matched.isEmpty()) return@forEach
        matched.forEach { matchedIds += it.id }
        val first = allDatasetEntities.first()
        val layer = datasetLayers.firstOrNull { it.id == first.layerId }
        entityGroups +=
          EntityDatasetFeaturesGroup(
            layer = layer,
            datasetName = first.datasetName,
            entities = matched,
            datasetId = first.datasetId.ifBlank { datasetKey },
            isMapLayer = layer != null || allDatasetEntities.any { it.hasGeometry },
          )
      }

    val entities = content.entities.filter { it.id in matchedIds }
    return ListSearchUiState(
      query = session.query,
      selectedStatus = selectedStatus,
      selectedStatuses = selectedStatuses,
      statusFilterChips = statusFilterChips,
      isOnline = data.isOnline,
      isSearchingPlaces = session.isSearchingPlaces,
      geocoderPlaces = session.geocoderPlaces,
      entities = entities,
      entityGroups = entityGroups,
      places = matchingPlaces(data, session),
    )
  }

  /** The status options the forms of [content] configure for any of its datasets. */
  private fun configuredStatusOptions(content: SurveyContent): List<EntityStatusFilterOption> =
    content.entities
      .map { it.datasetId.ifBlank { it.datasetName } }
      .distinct()
      .flatMap { datasetId ->
        configuredDatasetStatusOptions(
          datasetId = datasetId,
          forms = content.forms,
          config = content.config,
        )
      }

  private fun matchingEntities(
    entities: List<GeospatialEntityItem>,
    query: String,
    selectedStatuses: Set<String>,
  ): List<GeospatialEntityItem> {
    val statusFiltered =
      if (selectedStatuses.isEmpty()) {
        entities
      } else {
        entities.filter { entity -> selectedStatuses.any { entity.matchesStatusFilter(it) } }
      }
    val q = query.trim()
    if (q.isEmpty()) return statusFiltered
    return statusFiltered.filter { entity ->
      entity.label.contains(q, ignoreCase = true) ||
        entity.geoId.contains(q, ignoreCase = true) ||
        entity.datasetName.contains(q, ignoreCase = true) ||
        // Matches the English status name (e.g. "synced"), as before the labels were localized.
        entity.syncStatus.name.contains(q, ignoreCase = true) ||
        entity.properties.values.any { it.contains(q, ignoreCase = true) }
    }
  }

  private fun matchingPlaces(data: Data, session: Session): List<SurveyPlaceItem> {
    val (longitude, latitude) = data.center
    return searchPlaces(
      query = session.query,
      isOnline = data.isOnline,
      // A live geocoder already searches the survey's region; the gazetteer stands in for it.
      localPlaces = if (placeRepository.hasLiveGeocoder) emptyList() else data.localPlaces,
      remoteApiPlaces = session.geocoderPlaces,
      surveyBaseLng = longitude,
      surveyBaseLat = latitude,
      surveyLocationLabel = data.activeSurvey?.location.orEmpty(),
    )
  }

  override fun updateQuery(query: String) {
    updateSession { it.copy(query = query) }
    searchGeocoder(query.trim())
  }

  override fun clearQuery() {
    updateSession { it.copy(query = "") }
    clearGeocoderResults()
  }

  override fun updateStatusFilter(status: String?) {
    val resolved = resolveStatusLabel(status)
    updateSession { it.copy(selectedStatuses = setOfNotNull(resolved)) }
  }

  override fun toggleStatusFilter(status: String) {
    val resolved = resolveStatusLabel(status) ?: return
    val resolvedKey = statusLabelKey(resolved)
    updateSession { current ->
      val existing = current.selectedStatuses.firstOrNull { statusLabelKey(it) == resolvedKey }
      val next =
        if (existing != null) current.selectedStatuses - existing
        else current.selectedStatuses + resolved
      current.copy(selectedStatuses = next)
    }
  }

  override fun clearStatusFilter() {
    updateSession { it.copy(selectedStatuses = emptySet()) }
  }

  /** Clears the active status filter when switching surveys. */
  fun onSurveyActivated() {
    clearStatusFilter()
  }

  /**
   * The label of the status filter chip [status] names (see [statusLabelKey]), [status] itself
   * (trimmed) when no chip has that label, or `null` when it is `null` or blank.
   */
  private fun resolveStatusLabel(status: String?): String? {
    val trimmed = status?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val key = statusLabelKey(trimmed)
    return uiState.value.statusFilterChips.firstOrNull { statusLabelKey(it.status) == key }?.status
      ?: trimmed
  }

  /** Looks [query] up with the live geocoder while online, or drops the previous results. */
  private fun searchGeocoder(query: String) {
    val data = data.value
    if (!data.isOnline || !SearchPlacesUseCase.hasMinQueryLength(query)) {
      clearGeocoderResults()
      return
    }
    updateSession { it.copy(isSearchingPlaces = true) }
    val (longitude, latitude) = data.center
    placeRepository.searchRemotePlaces(
      surveyId = data.activeSurveyId,
      query = query,
      defaultRegionSubtitle = data.activeSurvey?.location.orEmpty(),
      centerLongitude = longitude,
      centerLatitude = latitude,
    ) { results ->
      onPlacesSearchResults(query, results)
    }
  }

  /**
   * Shows the geocoder's [results] for [query], unless the query changed since or the device went
   * offline. May be invoked from a background callback thread, so state updates are atomic.
   */
  fun onPlacesSearchResults(query: String, results: List<SurveyPlaceItem>) {
    updateSession {
      val isCurrent = data.value.isOnline && it.query.trim() == query.trim()
      it.copy(
        isSearchingPlaces = false,
        geocoderPlaces = if (isCurrent) results else it.geocoderPlaces,
      )
    }
  }

  private fun clearGeocoderResults() {
    updateSession { it.copy(isSearchingPlaces = false, geocoderPlaces = emptyList()) }
  }

  private fun updateSession(transform: (Session) -> Session) {
    session.update(transform)
    publish()
  }

  /** Publishes the state of the latest data and session, retrying if another thread published. */
  private fun publish() {
    _uiState.update { buildUiState(data.value, session.value) }
  }

  /** Going offline drops the geocoder's results; coming back online searches again. */
  private fun onConnectivityChanged(isOnline: Boolean) {
    if (isOnline) searchGeocoder(session.value.query.trim()) else clearGeocoderResults()
  }

  /**
   * Resets session search state (used by the workbench's Reset); [SavedStateHandle] mirrors the
   * cleared query and status filter automatically.
   */
  fun reset() {
    updateSession { Session() }
  }

  private companion object {
    const val QUERY_KEY = "listSearchQuery"
    const val STATUS_FILTER_KEY = "listSearchStatusFilter"
    const val STATUS_SEPARATOR = "\n"

    fun encodeSavedStatuses(statuses: Set<String>): String? =
      statuses.takeIf { it.isNotEmpty() }?.joinToString(STATUS_SEPARATOR)

    fun decodeSavedStatuses(raw: String?): Set<String> =
      raw
        ?.split(STATUS_SEPARATOR)
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.toSet()
        .orEmpty()
  }
}
