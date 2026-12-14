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
package org.openforis.collectone.app.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.ui.session.TestAppSession

/** The searchable list's search: map features filtered by the query and the status filter. */
class SearchableListSearchTest {
  private val dataHolder = sampleDataHolder()
  private val session = TestAppSession(dataHolder)

  @Test
  fun blankQuery_listsEveryMapFeatureGroupedByDataset() {
    assertEquals(5, session.viewModels.listSearch.uiState.value.entities.size)
    assertEquals(
      listOf(
        "Smallholder Coffee Parcels",
        "Shade Tree Monitoring Plots",
        "Cooperative Washing Stations",
      ),
      session.viewModels.listSearch.uiState.value.entityGroups.map { it.datasetName },
    )
  }

  @Test
  fun query_matchesMapFeaturesByPropertyValue() {
    session.searchableListActions.updateListSearchQuery("Kamau")

    assertEquals(
      listOf("Plot NYR-104 • Kamau Family Parcel"),
      session.viewModels.listSearch.uiState.value.entities.map { it.label },
    )
  }

  @Test
  fun clearListSearchQuery_listsEveryMapFeatureAgain() {
    session.searchableListActions.updateListSearchQuery("Kamau")

    session.searchableListActions.clearListSearchQuery()

    assertEquals("", session.viewModels.listSearch.uiState.value.query)
    assertEquals(5, session.viewModels.listSearch.uiState.value.entities.size)
  }

  @Test
  fun offline_searchesMapFeatures() {
    dataHolder.connectivityRepository.setOnline(false)

    session.searchableListActions.updateListSearchQuery("Kamau")
    assertEquals(1, session.viewModels.listSearch.uiState.value.entities.size)
  }

  @Test
  fun statusFilter_filtersEveryDatasetAndHidesChipsWhenSurveyDoesNotUseStatus() {
    val listSearch = session.viewModels.listSearch.uiState
    assertTrue(listSearch.value.usesEntityStatus)
    val chipLabels = listSearch.value.statusFilterChips.map { it.status }
    assertTrue(chipLabels.containsAll(listOf("Completed", "In progress", "Pending")))
    assertEquals(chipLabels.sortedBy { it.lowercase() }, chipLabels)
    val completed = listSearch.value.entities.filter { it.workflowStatus == "Completed" }
    assertTrue(completed.isNotEmpty())

    session.searchableListActions.toggleListStatusFilter("Completed")
    assertEquals("Completed", listSearch.value.selectedStatus)
    // Every dataset is filtered to its Completed entities.
    assertEquals(completed, listSearch.value.entities)
    assertEquals(completed, listSearch.value.entityGroups.flatMap { it.entities })

    session.searchableListActions.clearListStatusFilter()
    assertEquals(null, listSearch.value.selectedStatus)
    assertEquals(5, listSearch.value.entities.size)

    // Switch to Simple Point & Land Use Survey, where entities do not use workflow status.
    session.searchableListActions.toggleListStatusFilter("Completed")
    session.viewModels.onboarding.openSurvey("00000036-1a1c-5c51-997f-28b67d813aa3")
    assertFalse(listSearch.value.usesEntityStatus)
    assertEquals(null, listSearch.value.selectedStatus)
  }
}
