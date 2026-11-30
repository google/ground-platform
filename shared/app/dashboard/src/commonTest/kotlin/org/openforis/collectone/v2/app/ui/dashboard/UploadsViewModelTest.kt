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
package org.openforis.collectone.v2.app.ui.dashboard

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.v2.app.domain.model.MutationSyncState
import org.openforis.collectone.v2.app.domain.model.UploadStatusFilter

/** The `Uploads` screen's filters, lists, counts and sync, on [DashboardFixture]. */
class UploadsViewModelTest {
  @Test
  fun uploads_filterByStatusChipAndEntity_andReportCounts() = runTest {
    val f = DashboardFixture()
    f.uploads.events.test {
      f.uploads.showUploads()
      assertEquals(UploadsEvent.Opened, expectMostRecentItem())
      assertNull(f.uploadsState.selectedUploadStatusFilter)
      assertEquals(9, f.uploadsState.filteredUploadMutations.size)
      assertEquals(1, f.uploadsState.uploadCountForFilter(UploadStatusFilter.PENDING))
      assertEquals(2, f.uploadsState.uploadCountForFilter(UploadStatusFilter.IN_PROGRESS))
      assertEquals(5, f.uploadsState.uploadCountForFilter(UploadStatusFilter.UPLOADED))
      assertEquals(1, f.uploadsState.uploadCountForFilter(UploadStatusFilter.FAILED))

      f.uploads.toggleUploadStatusFilter(UploadStatusFilter.PENDING)
      assertEquals(listOf("mut-outbox-02"), f.uploadsState.filteredUploadMutations.map { it.id })
      f.uploads.toggleUploadStatusFilter(UploadStatusFilter.PENDING)
      assertNull(f.uploadsState.selectedUploadStatusFilter)
      assertEquals(
        listOf("mut-outbox-04", "mut-outbox-03", "mut-outbox-02", "mut-outbox-01"),
        f.uploadsState.outboxMutations.map { it.id },
      )

      val entityId = f.uploadsState.mutations.first().entityId
      val expected = f.uploadsState.mutations.count { it.entityId == entityId }
      f.uploads.selectUploadStatusFilter(UploadStatusFilter.UPLOADED)
      f.uploads.openUploadsForEntity(entityId)
      assertEquals(UploadsEvent.Opened, expectMostRecentItem())
      assertNull(
        f.uploadsState.selectedUploadStatusFilter,
        "entity filter clears the status chip",
      )
      assertEquals(entityId, f.uploadsState.uploadsEntityFilter?.id)
      assertEquals(expected, f.uploadsState.filteredUploadMutations.size)
      assertEquals(expected, f.uploadsState.uploadCountForEntity(entityId))
      assertTrue(
        f.uploadsState.pendingUploadEntityIds.contains("00000008-15d0-51f2-84eb-a72dfea5a747")
      )
      assertEquals(
        2,
        f.uploadsState.pendingUploadCountForEntity("00000008-15d0-51f2-84eb-a72dfea5a747"),
      )

      f.uploads.clearUploadsEntityFilter()
      assertEquals(9, f.uploadsState.filteredUploadMutations.size)
      f.uploads.showUploads(UploadStatusFilter.FAILED)
      assertEquals(UploadStatusFilter.FAILED, f.uploadsState.selectedUploadStatusFilter)
      assertEquals("mut-outbox-01", f.uploadsState.filteredUploadMutations.single().id)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun syncMutations_moveOutboxToUploaded_andEmitNotices() = runTest {
    val f = DashboardFixture()
    f.uploads.events.test {
      f.uploads.syncMutationNow("mut-outbox-04")
      assertEquals(3, f.uploadsState.outboxMutationCount)
      assertEquals(6, f.uploadsState.uploadedMutationCount)
      assertEquals("mut-outbox-04", f.uploadsState.uploadedMutations.first().id)
      assertEquals(MutationSyncState.UPLOADED, f.uploadsState.uploadedMutations.first().state)
      val notice = assertIs<UploadsEvent.Notice>(expectMostRecentItem())
      assertTrue(notice.message.startsWith("Uploaded mutation "))

      f.uploads.syncAllOutboxMutations()
      assertEquals(0, f.uploadsState.outboxMutationCount)
      assertEquals(9, f.uploadsState.uploadedMutationCount)
      assertTrue(f.uploadsState.pendingUploadEntityIds.isEmpty())
      assertTrue(
        assertIs<UploadsEvent.Notice>(expectMostRecentItem()).message.startsWith("Uploaded all ")
      )

      // Nothing left to sync: no notice.
      f.uploads.syncAllOutboxMutations()
      expectNoEvents()
    }
  }

  @Test
  fun uploads_areScopedToTheActiveSurvey() {
    val f = DashboardFixture()
    assertEquals(9, f.uploadsState.allMutationsSorted.size)
    assertEquals(4, f.uploadsState.outboxMutationCount)

    val otherSurvey = f.uiState.survey.surveys.first { it.id != f.uiState.survey.activeSurveyId }
    f.viewModel.openSurveyOnWeb(otherSurvey.id)

    assertEquals(otherSurvey.id, f.uiState.survey.activeSurveyId)
    assertTrue(f.uploadsState.mutations.isEmpty())
    assertTrue(f.uploadsState.filteredUploadMutations.isEmpty())
    assertEquals(0, f.uploadsState.outboxMutationCount)
    assertEquals(0, f.uploadsState.uploadedMutationCount)
    assertTrue(f.uploadsState.pendingUploadEntityIds.isEmpty())
  }
}
