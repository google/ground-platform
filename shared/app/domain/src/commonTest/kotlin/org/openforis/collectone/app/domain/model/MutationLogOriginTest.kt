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
package org.openforis.collectone.app.domain.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which submissions the local mutation log shows as created on, and uploaded from, this device. */
class MutationLogOriginTest {
  private fun mutation(
    kind: MutationOperationKind,
    state: MutationSyncState,
    submissionId: String? = "sub-1",
  ) =
    MutationLogItem(
      id = "mut-$kind-$state",
      surveyId = "survey-1",
      operationKind = kind,
      title = "Form submitted",
      targetLabel = "Plot 1",
      entityId = "plot-1",
      submissionId = submissionId,
      actorName = "Amina Osei",
      state = state,
      stateDetail = "",
      operationTimestamp = "2026-01-01 10:00:00 UTC",
    )

  @Test
  fun aSubmissionWhoseCreationThisDeviceUploaded_isFromThisDevice() {
    val log = listOf(mutation(MutationOperationKind.CREATE_SUBMISSION, MutationSyncState.UPLOADED))

    assertTrue(log.hasUploadedCreationOfSubmission("sub-1"))
  }

  @Test
  fun aSubmissionTheLogDoesNotMention_cameFromAnotherDevice() {
    val log = listOf(mutation(MutationOperationKind.CREATE_SUBMISSION, MutationSyncState.UPLOADED))

    assertFalse(log.hasUploadedCreationOfSubmission("sub-2"))
    assertFalse(emptyList<MutationLogItem>().hasUploadedCreationOfSubmission("sub-1"))
  }

  @Test
  fun aCreationStillWaitingToUpload_doesNotCountYet() {
    for (state in MutationSyncState.entries.filter { it.isOutbox }) {
      val log = listOf(mutation(MutationOperationKind.CREATE_SUBMISSION, state))

      assertFalse(log.hasUploadedCreationOfSubmission("sub-1"), "$state")
    }
  }

  @Test
  fun editingHereASubmissionCreatedElsewhere_doesNotMakeItThisDevices() {
    val log =
      listOf(
        mutation(MutationOperationKind.UPDATE_SUBMISSION, MutationSyncState.UPLOADED),
        mutation(MutationOperationKind.CREATE_ENTITY, MutationSyncState.UPLOADED),
        mutation(MutationOperationKind.UPLOAD_MEDIA, MutationSyncState.UPLOADED),
      )

    assertFalse(log.hasUploadedCreationOfSubmission("sub-1"))
  }
}
