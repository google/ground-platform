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
package org.openforis.collectone.v2.app.domain.repository

import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem

/**
 * Shared selection state of one client session: the selected map feature, submission, cluster, or
 * search place.
 */
data class SelectionState(
  val entityId: String? = null,
  /**
   * Bumped when the map should frame the selected feature again, even if [entityId] is unchanged.
   */
  val entitySelectionEpoch: Long = 0L,
  val submissionId: String? = null,
  val selectedClusterId: String? = null,
  /** The place picked from search; search results may no longer contain it. */
  val selectedPlace: SurveyPlaceItem? = null,
) {
  val selectedPlaceId: String?
    get() = selectedPlace?.id
}

/**
 * Session-scoped repository holding the active [SelectionState] shared across the map, dashboard,
 * and data collection ViewModels.
 */
interface SelectionRepository {
  val selection: StateFlow<SelectionState>

  /** Atomically replaces the selection state with [transform] of the current state. */
  fun update(transform: (SelectionState) -> SelectionState)

  /**
   * Selects [entityId] (or clears it when `null`). When [clearPlace] is true, clears any selected
   * place. When [bumpEpoch] is true (or [entityId] is non-null when [bumpEpochOnSelect] is true),
   * increments [SelectionState.entitySelectionEpoch] so the map frames the feature.
   */
  fun selectEntity(
    entityId: String?,
    bumpEpoch: Boolean = entityId != null,
    clearPlace: Boolean = true,
  )

  /** Selects [submissionId] (and optionally its [entityId]). */
  fun selectSubmission(submissionId: String?, entityId: String? = null)

  /** Selects [clusterId] and clears any selected entity or place. */
  fun selectCluster(clusterId: String?)

  /** Selects [place] and clears any selected entity or cluster. */
  fun selectPlace(place: SurveyPlaceItem?)

  /** Clears all selection state back to defaults. */
  fun clear()
}
