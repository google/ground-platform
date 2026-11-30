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
package org.openforis.collectone.v2.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.v2.app.domain.repository.SelectionRepository
import org.openforis.collectone.v2.app.domain.repository.SelectionState

/** In-memory [SelectionRepository] scoped to one client session. */
class InMemorySelectionRepository : SelectionRepository {
  private val mutableSelection = MutableStateFlow(SelectionState())

  override val selection: StateFlow<SelectionState> = mutableSelection.asStateFlow()

  override fun update(transform: (SelectionState) -> SelectionState) {
    mutableSelection.update(transform)
  }

  override fun selectEntity(entityId: String?, bumpEpoch: Boolean, clearPlace: Boolean) {
    mutableSelection.update { current ->
      current.copy(
        entityId = entityId,
        entitySelectionEpoch =
          if (bumpEpoch) current.entitySelectionEpoch + 1 else current.entitySelectionEpoch,
        selectedPlace = if (clearPlace) null else current.selectedPlace,
      )
    }
  }

  override fun selectSubmission(submissionId: String?, entityId: String?) {
    mutableSelection.update { current ->
      current.copy(
        submissionId = submissionId,
        entityId = entityId ?: current.entityId,
      )
    }
  }

  override fun selectCluster(clusterId: String?) {
    mutableSelection.update { current ->
      current.copy(
        selectedClusterId = clusterId,
        entityId = if (clusterId != null) null else current.entityId,
        selectedPlace = if (clusterId != null) null else current.selectedPlace,
      )
    }
  }

  override fun selectPlace(place: SurveyPlaceItem?) {
    mutableSelection.update { current ->
      current.copy(
        selectedPlace = place,
        entityId = if (place != null) null else current.entityId,
        selectedClusterId = if (place != null) null else current.selectedClusterId,
      )
    }
  }

  override fun clear() {
    mutableSelection.value = SelectionState()
  }
}
