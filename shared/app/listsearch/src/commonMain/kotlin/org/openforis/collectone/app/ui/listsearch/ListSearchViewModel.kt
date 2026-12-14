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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.EntityDatasetFeaturesGroup
import org.openforis.collectone.app.domain.model.EntityStatusFilterOption
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.configuredDatasetStatusOptions
import org.openforis.collectone.app.domain.model.entityDatasetLayersIn
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.domain.model.statusLabelKey
import org.openforis.collectone.app.domain.model.surveyStatusFilterChips
import org.openforis.collectone.app.domain.repository.SurveyContent
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.saveInto
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn

/** Intents of the searchable list's search field and status filter. */
interface ListSearchActions {
  /** Searches the map features for [query]. */
  fun updateQuery(query: String)

  /** Clears the query, listing every entity matching the active status filter again. */
  fun clearQuery()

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
 * left-hand panel): the query and status filter, kept across Android process death, and the active
 * survey's map features they match.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListSearchViewModel(
  surveyRepository: SurveyRepository,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  /** Keeps the query and status filter across Android process death. */
  savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel(viewModelScopeOn(dispatcher)), ListSearchActions {
  /** Everything the search reads from the local data store. */
  private data class Data(
    val activeSurveyId: String = "",
    val content: SurveyContent = SurveyContent(),
  )

  /** Session (non-persisted, except the query and status filter) state. */
  private data class Session(
    val query: String = "",
    val selectedStatuses: Set<String> = emptySet(),
  )

  private val data: StateFlow<Data> =
    surveyRepository
      .observeActiveSurveyId()
      .flatMapLatest { id ->
        surveyRepository.observeSurveyContent(id).map { Data(activeSurveyId = id, content = it) }
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, Data())

  private val session =
    MutableStateFlow(
      Session(
        query = savedState[QUERY_KEY] ?: "",
        selectedStatuses = decodeSavedStatuses(savedState.get<String?>(STATUS_FILTER_KEY)),
      )
    )

  // Built on every change rather than with `combine`: each change publishes a state built from the
  // latest data and session, so the caller reads its own change right away.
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
      entities = entities,
      entityGroups = entityGroups,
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

  override fun updateQuery(query: String) {
    updateSession { it.copy(query = query) }
  }

  override fun clearQuery() {
    updateSession { it.copy(query = "") }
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

  private fun updateSession(transform: (Session) -> Session) {
    session.update(transform)
    publish()
  }

  /** Publishes the state of the latest data and session, retrying if another thread published. */
  private fun publish() {
    _uiState.update { buildUiState(data.value, session.value) }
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
      raw?.split(STATUS_SEPARATOR)?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet().orEmpty()
  }
}
