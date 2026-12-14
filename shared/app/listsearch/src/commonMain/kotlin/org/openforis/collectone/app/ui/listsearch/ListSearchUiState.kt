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

import org.openforis.collectone.app.domain.model.EntityDatasetFeaturesGroup
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.StatusFilterChip

/**
 * State of the searchable list's search (see `ListSearchViewModel`): the query, the workflow status
 * filter, and the active survey's map features and data table records they match.
 */
data class ListSearchUiState(
  val query: String = "",
  /**
   * Label of the first selected workflow status across every dataset (e.g. `"Pending"`), or `null`
   * when all statuses are shown.
   */
  val selectedStatus: String? = null,
  /** Labels of all selected workflow statuses (multi-select). Empty when all statuses are shown. */
  val selectedStatuses: Set<String> = setOfNotNull(selectedStatus),
  /**
   * One chip per distinct status label across every dataset of the active survey, sorted
   * alphabetically, with the one matching [selectedStatus] selected. Empty when the survey does not
   * use workflow status.
   */
  val statusFilterChips: List<StatusFilterChip> = emptyList(),
  /** Entities matching [query] and [selectedStatus]: every one while both are unset. */
  val entities: List<GeospatialEntityItem> = emptyList(),
  /** [entities] grouped by their entity dataset (map layer or data table). */
  val entityGroups: List<EntityDatasetFeaturesGroup> = emptyList(),
) {
  /** Whether the active survey offers workflow status filter chips. */
  val usesEntityStatus: Boolean
    get() = statusFilterChips.isNotEmpty()
}
