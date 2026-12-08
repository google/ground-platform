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
package org.openforis.collectone.mobile.ui.uploads

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.domain.model.MutationLogItem
import org.openforis.collectone.app.domain.model.MutationOperationKind
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.SyncStatus

class UploadStatusCountsTest {

  @Test
  fun noRecords_countsNothing() {
    assertEquals(UploadStatusCounts(), UploadStatusCounts.of(emptyList()))
    assertEquals(UploadStatusCounts(), UploadStatusCounts.fromMutations(emptyList()))
  }

  @Test
  fun mixedRecords_areCountedByUploadState() {
    val counts =
      UploadStatusCounts.of(
        listOf(
          SyncStatus.UPLOADING,
          SyncStatus.SYNCED,
          SyncStatus.FAILED,
          SyncStatus.SYNCED,
          SyncStatus.UPLOADING,
          SyncStatus.SYNCED,
        )
      )

    assertEquals(UploadStatusCounts(uploading = 2, synced = 3, failed = 1), counts)
  }

  @Test
  fun fromMutations_countsQueuedUploadingAndRetryingAsUploading_uploadedAsSynced_andFailedAsFailed() {
    fun mutation(id: String, state: MutationSyncState) =
      MutationLogItem(
        id = id,
        surveyId = "survey-1",
        operationKind = MutationOperationKind.CREATE_SUBMISSION,
        title = "Form",
        targetLabel = "Plot 1",
        entityId = "entity-1",
        actorName = "Collector",
        state = state,
        stateDetail = "",
        operationTimestamp = "2026-10-01 10:00:00 UTC",
      )

    val counts =
      UploadStatusCounts.fromMutations(
        listOf(
          mutation("m1", MutationSyncState.QUEUED),
          mutation("m2", MutationSyncState.UPLOADING),
          mutation("m3", MutationSyncState.RETRYING),
          mutation("m4", MutationSyncState.UPLOADED),
          mutation("m5", MutationSyncState.UPLOADED),
          mutation("m6", MutationSyncState.FAILED),
        )
      )

    assertEquals(UploadStatusCounts(uploading = 3, synced = 2, failed = 1), counts)
  }

  @Test
  fun fromMutations_countsSubmissionAndEntityMutationsSharingSubmissionIdAsOneTransaction() {
    fun mutation(
      id: String,
      kind: MutationOperationKind,
      submissionId: String?,
      state: MutationSyncState,
    ) =
      MutationLogItem(
        id = id,
        surveyId = "survey-1",
        operationKind = kind,
        title = "Form",
        targetLabel = "Plot 1",
        entityId = "entity-1",
        submissionId = submissionId,
        actorName = "Collector",
        state = state,
        stateDetail = "",
        operationTimestamp = "2026-10-01 10:00:00 UTC",
      )

    val counts =
      UploadStatusCounts.fromMutations(
        listOf(
          // Transaction 1: submission + entity update both uploading -> 1 uploading
          mutation(
            "m1",
            MutationOperationKind.CREATE_SUBMISSION,
            "sub-1",
            MutationSyncState.UPLOADING,
          ),
          mutation("m2", MutationOperationKind.UPDATE_ENTITY, "sub-1", MutationSyncState.QUEUED),
          // Transaction 2: submission + entity update both uploaded -> 1 synced
          mutation(
            "m3",
            MutationOperationKind.CREATE_SUBMISSION,
            "sub-2",
            MutationSyncState.UPLOADED,
          ),
          mutation("m4", MutationOperationKind.UPDATE_ENTITY, "sub-2", MutationSyncState.UPLOADED),
          // Transaction 3: one uploaded, one failed -> 1 failed
          mutation(
            "m5",
            MutationOperationKind.CREATE_SUBMISSION,
            "sub-3",
            MutationSyncState.UPLOADED,
          ),
          mutation("m6", MutationOperationKind.UPDATE_ENTITY, "sub-3", MutationSyncState.FAILED),
        )
      )

    assertEquals(UploadStatusCounts(uploading = 1, synced = 1, failed = 1), counts)
  }
}
