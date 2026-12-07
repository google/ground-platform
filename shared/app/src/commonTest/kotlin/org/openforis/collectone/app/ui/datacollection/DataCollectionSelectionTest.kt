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
package org.openforis.collectone.app.ui.datacollection

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.app.testing.takeReceivedItems

class DataCollectionSelectionTest {
  @Test
  fun selectSubmissionDetail_ofAnotherFeature_framesIt_andSwitchesTable() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.onEntitySelected("00000007-640e-5ed7-9874-4d6b6717f21d")
    val target = f.uiState.survey.entities.first { it.id == "00000008-15d0-51f2-84eb-a72dfea5a747" }
    val submission = target.submissions.first()
    f.viewModel.events.test {
      f.viewModel.selectSubmissionDetail(submission.id)

      assertEquals(submission.id, f.uiState.selection.selectedSubmissionId)
      assertEquals("00000008-15d0-51f2-84eb-a72dfea5a747", f.uiState.selection.selectedEntityId)
      assertEquals(submission, f.uiState.selectedSubmission)
      assertTrue(f.uiState.hasSelectedRecord)
      assertEquals(
        listOf(
          DataCollectionEvent.EntityBottomSheetExpanded(true),
          DataCollectionEvent.SubmissionOpened(target.datasetId),
        ),
        takeReceivedItems(),
      )

      // Opening a submission of the already selected feature neither frames nor switches the table.
      f.viewModel.selectSubmissionDetail(submission.id)
      assertEquals(
        listOf(
          DataCollectionEvent.EntityBottomSheetExpanded(true),
          DataCollectionEvent.SubmissionOpened(null),
        ),
        takeReceivedItems(),
      )

      f.viewModel.selectSubmissionDetail(null)
      assertNull(f.uiState.selection.selectedSubmissionId)
      assertEquals("00000008-15d0-51f2-84eb-a72dfea5a747", f.uiState.selection.selectedEntityId)
      expectNoEvents()
    }
  }

  @Test
  fun selectSubmissionGeometry_selectsItsSubmissionAndFeature() = runTest {
    val f = DataCollectionFixture()
    val geom = f.uiState.survey.submissionGeometries.first { it.entityId.isNotBlank() }
    f.viewModel.events.test {
      f.viewModel.selectSubmissionGeometry(geom.id)
      assertEquals(geom.submissionId, f.uiState.selection.selectedSubmissionId)
      assertEquals(geom.entityId, f.uiState.selection.selectedEntityId)
      assertEquals(
        listOf(
          DataCollectionEvent.PlaceSelectionCleared,
          DataCollectionEvent.EntityBottomSheetExpanded(true),
          DataCollectionEvent.LayersSheetClosed,
        ),
        takeReceivedItems(),
      )
    }
  }

  @Test
  fun returnToBottomSheetList_clearsSelection_andShowsList() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.onEntitySelected("00000007-640e-5ed7-9874-4d6b6717f21d")
    f.viewModel.selectSubmissionDetail(
      f.uiState.survey.entities
        .first { it.id == "00000007-640e-5ed7-9874-4d6b6717f21d" }
        .submissions
        .first()
        .id
    )
    f.viewModel.events.test {
      f.viewModel.returnToBottomSheetList()

      assertNull(f.uiState.selection.selectedEntityId)
      assertNull(f.uiState.selection.selectedSubmissionId)
      assertEquals(
        listOf(
          DataCollectionEvent.DetailsReturnedToProperties,
          DataCollectionEvent.ListShown,
          DataCollectionEvent.LayersSheetClosed,
        ),
        takeReceivedItems(),
      )
    }
  }

  @Test
  fun showEntityProperties_closesSubmission_butKeepsFeature() = runTest {
    val f = DataCollectionFixture()
    val entity = f.uiState.survey.entities.first { it.id == "00000007-640e-5ed7-9874-4d6b6717f21d" }
    f.viewModel.selectSubmissionDetail(entity.submissions.first().id)
    f.viewModel.events.test {
      f.viewModel.showEntityProperties()
      assertNull(f.uiState.selection.selectedSubmissionId)
      assertEquals("00000007-640e-5ed7-9874-4d6b6717f21d", f.uiState.selection.selectedEntityId)
      assertEquals(DataCollectionEvent.DetailsReturnedToProperties, awaitItem())
    }
  }

  @Test
  fun mapSelections_flowIn_withoutEvents() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.selectSubmissionDetail(
      f.uiState.survey.entities
        .first { it.id == "00000007-640e-5ed7-9874-4d6b6717f21d" }
        .submissions
        .first()
        .id
    )
    f.viewModel.events.test {
      f.viewModel.onEntitySelected("00000009-1699-51bb-b7a3-f90a60bedd4d")
      assertEquals("00000009-1699-51bb-b7a3-f90a60bedd4d", f.uiState.selection.selectedEntityId)
      assertNull(f.uiState.selection.selectedSubmissionId)

      f.selectionRepository.selectEntity("00000008-15d0-51f2-84eb-a72dfea5a747")
      f.viewModel.onNavigationStarted("sub-x")
      assertEquals("00000008-15d0-51f2-84eb-a72dfea5a747", f.uiState.selection.selectedEntityId)
      assertEquals("sub-x", f.uiState.selection.selectedSubmissionId)

      f.viewModel.onEntitySelected(null)
      assertFalse(f.uiState.hasSelectedRecord)
      expectNoEvents()
    }
  }
}
