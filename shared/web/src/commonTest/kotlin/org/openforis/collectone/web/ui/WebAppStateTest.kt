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
package org.openforis.collectone.web.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.ui.navigation.EntityDetailsPane

class WebAppStateTest {
  @Test
  fun webEntityDetailsTabs_openingSubmissionSelectsHistoryAndSwitchingTabsKeepsIt() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    val entity =
      state.viewModels.dataCollection.uiState.value.survey.entities.first {
        it.submissions.isNotEmpty()
      }
    val submission = entity.submissions.first()
    state.viewModels.surveyMap.selectEntity(entity.id)

    state.viewModels.dashboard.selectEntityDetailsTab(EntityDetailsPane.SUBMISSIONS)
    assertEquals(
      EntityDetailsPane.SUBMISSIONS,
      state.viewModels.dashboard.uiState.value.layout.entityDetailsPane,
    )

    // Opening a submission (e.g. from `Uploads`) lands on the `History` tab.
    state.viewModels.dashboard.selectEntityDetailsTab(EntityDetailsPane.PROPERTIES)
    state.viewModels.dataCollection.selectSubmissionDetail(submission.id)
    assertEquals(
      EntityDetailsPane.SUBMISSIONS,
      state.viewModels.dashboard.uiState.value.layout.entityDetailsPane,
    )

    // Switching to `Data` and back keeps the opened submission.
    state.viewModels.dashboard.selectEntityDetailsTab(EntityDetailsPane.PROPERTIES)
    assertEquals(
      EntityDetailsPane.PROPERTIES,
      state.viewModels.dashboard.uiState.value.layout.entityDetailsPane,
    )
    assertEquals(
      submission.id,
      state.viewModels.dataCollection.uiState.value.selection.selectedSubmissionId,
    )
    state.viewModels.dashboard.selectEntityDetailsTab(EntityDetailsPane.SUBMISSIONS)
    assertEquals(
      submission.id,
      state.viewModels.dataCollection.uiState.value.selection.selectedSubmissionId,
    )
  }
}
