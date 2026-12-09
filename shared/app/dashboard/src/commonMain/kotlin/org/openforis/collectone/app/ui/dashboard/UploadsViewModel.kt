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
package org.openforis.collectone.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.MutationLogItem
import org.openforis.collectone.app.domain.model.UploadStatusFilter
import org.openforis.collectone.app.domain.model.matchesUploadsFilters
import org.openforis.collectone.app.domain.model.newestFirst
import org.openforis.collectone.app.domain.model.outboxNewestFirst
import org.openforis.collectone.app.domain.model.uploadedNewestFirst
import org.openforis.collectone.app.domain.repository.ImpactEventRepository
import org.openforis.collectone.app.domain.repository.MutationRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.SyncMutationsUseCase
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn

/** The Uploads screen: pending changes and sending them. */
interface UploadsActions {
  /** Opens the `Uploads` screen showing every entity's mutations, filtered to [filter] if set. */
  fun showUploads(filter: UploadStatusFilter? = null)

  /** Opens the `Uploads` screen filtered to the mutations of the entity with [entityId]. */
  fun openUploadsForEntity(entityId: String)

  fun selectUploadStatusFilter(filter: UploadStatusFilter?)

  /** Toggles [filter] (selecting it, or clearing it if already active). */
  fun toggleUploadStatusFilter(filter: UploadStatusFilter)

  fun clearUploadsEntityFilter()

  /** Uploads a single Outbox mutation now. */
  fun syncMutationNow(mutationId: String)

  /** Uploads every pending, in-progress, or failed mutation of the active survey. */
  fun syncAllOutboxMutations()
}

/**
 * ViewModel of the `Uploads` screen: the active survey's local changes waiting to be sent or
 * already sent, the screen's status and entity filters, and sending the changes.
 *
 * It observes the mutation log, the active survey (its ID and records, which scope the log and
 * resolve the entity filter) and the activity records waiting to upload, and keeps the filters as
 * [UploadsFilters] that last as long as the ViewModel. Opening the screen and the outcome of a sync
 * are published as [UploadsEvent]s for the app shell.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UploadsViewModel(
  surveyRepository: SurveyRepository,
  mutationRepository: MutationRepository,
  private val syncMutationsUseCase: SyncMutationsUseCase,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  /** Activity records (e.g. receipts) waiting to upload, shown on the `Uploads` screen. */
  impactEventRepository: ImpactEventRepository? = null,
) : ViewModel(viewModelScopeOn(dispatcher)), UploadsActions {
  /** Everything the screen reads from the local data store, as one snapshot. */
  private data class Data(
    val activeSurveyId: String = "",
    val entities: List<GeospatialEntityItem> = emptyList(),
    val mapLayers: List<MapLayerItem> = emptyList(),
    val mutations: List<MutationLogItem> = emptyList(),
    val pendingActivityRecordCount: Int = 0,
  )

  private val data: StateFlow<Data> =
    combine(
        surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
          surveyRepository.observeSurveyContent(id).map { id to it }
        },
        mutationRepository.observeMutations(),
        impactEventRepository?.observeEvents()?.map { events -> events.count { !it.isUploaded } }
          ?: flowOf(0),
      ) { (activeId, content), mutations, pendingActivityRecords ->
        Data(
          activeSurveyId = activeId,
          entities = content.entities,
          mapLayers = content.mapLayers,
          mutations = mutations,
          pendingActivityRecordCount = pendingActivityRecords,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, Data())

  private val filters = MutableStateFlow(UploadsFilters())

  private val mutableEvents =
    MutableSharedFlow<UploadsEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of uploads actions that the app shell applies outside this slice. */
  val events: Flow<UploadsEvent> = mutableEvents.asSharedFlow()

  val uiState: StateFlow<UploadsUiState> =
    combine(data, filters, ::buildUiState)
      .stateIn(viewModelScope, SharingStarted.Eagerly, UploadsUiState())

  private fun buildUiState(data: Data, filters: UploadsFilters): UploadsUiState {
    val mutations =
      if (data.activeSurveyId.isBlank()) {
        emptyList()
      } else {
        data.mutations.filter { it.surveyId == data.activeSurveyId }
      }
    return UploadsUiState(
      selectedUploadStatusFilter = filters.selectedUploadStatusFilter,
      uploadsEntityFilterId = filters.uploadsEntityFilterId,
      uploadsEntityFilter =
        filters.uploadsEntityFilterId?.let { id -> data.entities.firstOrNull { it.id == id } },
      mutations = mutations,
      allMutationsSorted = mutations.newestFirst(),
      filteredUploadMutations =
        mutations.newestFirst().filter {
          it.matchesUploadsFilters(
            filters.selectedUploadStatusFilter,
            filters.uploadsEntityFilterId,
          )
        },
      outboxMutations = mutations.outboxNewestFirst(),
      uploadedMutations = mutations.uploadedNewestFirst(),
      pendingUploadEntityIds =
        mutations.filter { it.isOutbox }.mapTo(mutableSetOf()) { it.entityId },
      entitiesById = data.entities.associateBy { it.id },
      mapLayersById = data.mapLayers.associateBy { it.id },
      pendingActivityRecordCount = data.pendingActivityRecordCount,
    )
  }

  /** Returns the filters to their defaults (used by the workbench's Reset). */
  fun reset() {
    filters.value = UploadsFilters()
  }

  override fun showUploads(filter: UploadStatusFilter?) {
    filters.update { it.copy(selectedUploadStatusFilter = filter, uploadsEntityFilterId = null) }
    mutableEvents.tryEmit(UploadsEvent.Opened)
  }

  override fun openUploadsForEntity(entityId: String) {
    filters.update { it.copy(selectedUploadStatusFilter = null, uploadsEntityFilterId = entityId) }
    mutableEvents.tryEmit(UploadsEvent.Opened)
  }

  override fun selectUploadStatusFilter(filter: UploadStatusFilter?) {
    filters.update { it.copy(selectedUploadStatusFilter = filter) }
  }

  override fun toggleUploadStatusFilter(filter: UploadStatusFilter) {
    filters.update { it.withUploadStatusFilterToggled(filter) }
  }

  override fun clearUploadsEntityFilter() {
    filters.update { it.copy(uploadsEntityFilterId = null) }
  }

  /** The use case answers with a notice only when there is something to tell the user. */
  override fun syncMutationNow(mutationId: String) {
    viewModelScope.launch {
      val notice = syncMutationsUseCase.syncSingleMutation(mutationId) ?: return@launch
      mutableEvents.tryEmit(UploadsEvent.Notice(notice))
    }
  }

  override fun syncAllOutboxMutations() {
    val surveyId = data.value.activeSurveyId
    viewModelScope.launch {
      val notice = syncMutationsUseCase.syncAllOutboxMutations(surveyId) ?: return@launch
      mutableEvents.tryEmit(UploadsEvent.Notice(notice))
    }
  }
}
