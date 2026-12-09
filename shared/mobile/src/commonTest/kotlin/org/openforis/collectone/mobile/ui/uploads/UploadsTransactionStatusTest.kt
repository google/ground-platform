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
package org.openforis.collectone.mobile.ui.uploads

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.domain.model.MutationLogItem
import org.openforis.collectone.app.domain.model.MutationOperationKind
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.UploadStatusFilter

class UploadsTransactionStatusTest {

  private fun mutation(
    id: String,
    kind: MutationOperationKind = MutationOperationKind.CREATE_SUBMISSION,
    state: MutationSyncState = MutationSyncState.QUEUED,
    submissionId: String? = "sub-1",
  ): MutationLogItem =
    MutationLogItem(
      id = id,
      surveyId = "survey-1",
      operationKind = kind,
      title = "Title $id",
      targetLabel = "Plot 1",
      entityId = "entity-1",
      submissionId = submissionId,
      actorName = "Collector",
      state = state,
      stateDetail = "",
      operationTimestamp = "2026-12-09 17:00:00 UTC",
    )

  @Test
  fun overallTransactionStatus_prioritizesFailedOverInProgressPendingAndUploaded() {
    val primary = mutation("m1", state = MutationSyncState.UPLOADED)
    val stepFailed =
      mutation("m2", kind = MutationOperationKind.UPDATE_ENTITY, state = MutationSyncState.FAILED)
    val stepUploading =
      mutation(
        "m3",
        kind = MutationOperationKind.UPLOAD_MEDIA,
        state = MutationSyncState.UPLOADING,
      )

    assertEquals(
      UploadStatusFilter.FAILED,
      overallTransactionStatus(primary, listOf(stepUploading, stepFailed)),
    )
  }

  @Test
  fun overallTransactionStatus_prioritizesInProgressOverPendingAndUploaded() {
    val primary = mutation("m1", state = MutationSyncState.QUEUED)
    val stepRetrying =
      mutation("m2", kind = MutationOperationKind.UPDATE_ENTITY, state = MutationSyncState.RETRYING)

    assertEquals(
      UploadStatusFilter.IN_PROGRESS,
      overallTransactionStatus(primary, listOf(stepRetrying)),
    )
  }

  @Test
  fun overallTransactionStatus_isPendingWhenAnyMutationIsQueuedAndNoneFailedOrInProgress() {
    val primary = mutation("m1", state = MutationSyncState.UPLOADED)
    val stepQueued =
      mutation("m2", kind = MutationOperationKind.UPDATE_ENTITY, state = MutationSyncState.QUEUED)

    assertEquals(UploadStatusFilter.PENDING, overallTransactionStatus(primary, listOf(stepQueued)))
  }

  @Test
  fun overallTransactionStatus_isUploadedOnlyWhenAllMutationsAreUploaded() {
    val primary = mutation("m1", state = MutationSyncState.UPLOADED)
    val stepUploaded =
      mutation("m2", kind = MutationOperationKind.UPDATE_ENTITY, state = MutationSyncState.UPLOADED)

    assertEquals(
      UploadStatusFilter.UPLOADED,
      overallTransactionStatus(primary, listOf(stepUploaded)),
    )
  }

  @Test
  fun groupMutationsBySubmission_computesOverallStatusAcrossPrimaryAndSteps() {
    val entityUpdate =
      mutation("m2", kind = MutationOperationKind.UPDATE_ENTITY, state = MutationSyncState.FAILED)
    val submissionCreate =
      mutation(
        "m1",
        kind = MutationOperationKind.CREATE_SUBMISSION,
        state = MutationSyncState.QUEUED,
      )

    val grouped = groupMutationsBySubmission(listOf(entityUpdate, submissionCreate))

    assertEquals(1, grouped.size)
    assertEquals("m1", grouped.single().primary.id)
    assertEquals(listOf("m2"), grouped.single().steps.map { it.id })
    assertEquals(UploadStatusFilter.FAILED, grouped.single().statusFilter)
  }
}
