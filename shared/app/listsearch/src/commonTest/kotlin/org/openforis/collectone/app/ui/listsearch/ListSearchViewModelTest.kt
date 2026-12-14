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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder

/** The searchable list's search: its query, status filter, saved state, and reset. */
class ListSearchViewModelTest {
  private val holder = sampleDataHolder()
  private val viewModel = ListSearchViewModel(surveyRepository = holder.surveyRepository)

  private val uiState
    get() = viewModel.uiState.value

  @Test
  fun reset_clearsTheQuery() {
    viewModel.updateQuery("Aberdare")

    viewModel.reset()

    assertEquals("", uiState.query)
  }

  @Test
  fun query_matchesMapFeaturesByGeoId() {
    val feature = uiState.entities.first()

    viewModel.updateQuery(feature.geoId)

    assertTrue(uiState.entities.any { it.id == feature.id })
    assertTrue(uiState.entityGroups.flatMap { it.entities }.any { it.id == feature.id })
  }

  @Test
  fun clearQuery_listsEveryMapFeatureAgain() {
    val all = uiState.entities
    viewModel.updateQuery("no-such-feature-xyz")
    assertTrue(uiState.entities.isEmpty())

    viewModel.clearQuery()

    assertEquals(all, uiState.entities)
  }

  @Test
  fun savedState_restoresAndUpdatesQuery() {
    val savedState = SavedStateHandle()
    val feature = uiState.entities.first()
    val first =
      ListSearchViewModel(
        surveyRepository = holder.surveyRepository,
        savedState = savedState,
      )
    first.updateQuery(feature.geoId)
    assertEquals(feature.geoId, savedState["listSearchQuery"])

    val restored =
      ListSearchViewModel(
        surveyRepository = holder.surveyRepository,
        savedState = savedState,
      )
    assertEquals(feature.geoId, restored.uiState.value.query)
    assertTrue(restored.uiState.value.entities.any { it.id == feature.id })
  }

  @Test
  fun statusFilterChips_areTheUniqueStatusLabelsOfEveryDatasetSortedAlphabetically() {
    assertTrue(uiState.usesEntityStatus)
    val statuses = uiState.entities.map { it.workflowStatus }.filter { it.isNotEmpty() }.distinct()
    assertEquals(statuses.sortedBy { it.lowercase() }, uiState.statusFilterChips.map { it.status })
    assertTrue(uiState.statusFilterChips.none { it.isSelected })
  }

  @Test
  fun statusFilter_filtersEveryDatasetAndCombinesWithSearchQuery() {
    val allEntities = uiState.entities
    assertEquals(5, allEntities.size)
    val pending = allEntities.filter { it.workflowStatus == "Pending" }
    assertTrue(pending.isNotEmpty())

    // Labels match ignoring case and surrounding whitespace.
    viewModel.toggleStatusFilter(" pending ")
    assertEquals("Pending", uiState.selectedStatus)
    assertEquals(
      listOf("Pending"),
      uiState.statusFilterChips.filter { it.isSelected }.map { it.status },
    )
    // Every dataset narrows to its Pending entities; datasets without any are not listed.
    assertEquals(pending, uiState.entities)
    assertEquals(pending.map { it.datasetId }.distinct(), uiState.entityGroups.map { it.datasetId })
    assertEquals(pending, uiState.entityGroups.flatMap { it.entities })

    // Toggling the same status again clears the filter.
    viewModel.toggleStatusFilter("Pending")
    assertNull(uiState.selectedStatus)
    assertEquals(5, uiState.entities.size)

    // Selecting another status adds it to the active multi-select filter.
    viewModel.toggleStatusFilter("Pending")
    viewModel.toggleStatusFilter("In progress")
    assertEquals(setOf("Pending", "In progress"), uiState.selectedStatuses)
    assertTrue(uiState.entities.isNotEmpty())
    assertTrue(uiState.entities.all { it.workflowStatus in setOf("Pending", "In progress") })

    // Toggling one status off leaves the other active.
    viewModel.toggleStatusFilter("Pending")
    assertEquals(setOf("In progress"), uiState.selectedStatuses)
    assertEquals("In progress", uiState.selectedStatus)
    assertTrue(uiState.entities.isNotEmpty())
    assertTrue(uiState.entities.all { it.workflowStatus == "In progress" })

    // Combining the status filter with a search query:
    viewModel.updateQuery("Njeri")
    assertEquals(1, uiState.entities.size)
    assertTrue(uiState.entities.single().label.contains("Njeri"))

    viewModel.clearQuery()
    viewModel.clearStatusFilter()
    assertNull(uiState.selectedStatus)
    assertEquals(5, uiState.entities.size)
  }

  @Test
  fun surveyWithoutEntityStatus_hidesStatusChipsAndClearsStatusFilter() = runTest {
    viewModel.toggleStatusFilter("Pending")
    assertEquals("Pending", uiState.selectedStatus)

    holder.surveyRepository.setActiveSurveyId("00000036-1a1c-5c51-997f-28b67d813aa3")

    assertFalse(uiState.usesEntityStatus)
    assertNull(uiState.selectedStatus)
    assertTrue(uiState.statusFilterChips.isEmpty())
    assertEquals(3, uiState.entities.size)
  }
}
