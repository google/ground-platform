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
package org.openforis.collectone.app.data.mapper

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.PendingMutation
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.SaveStatus
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.userdata.PendingMutationRecord

class OutboxStateMapperTest {

  private fun mutation(
    id: String,
    state: OutboxState,
    lastError: DomainError? = null,
  ): PendingMutation =
    PendingMutation(
      mutationId = id,
      clientSeq = 1L,
      target = MutationTarget.Data("s1"),
      recordKey = "entity/e1",
      payload = MutationPayload.Data(DataMutation()),
      state = state,
      lastError = lastError,
    )

  @Test
  fun toSyncStatus_mapsEveryOutboxState() {
    assertEquals(SyncStatus.UPLOADING, OutboxStateMapper.toSyncStatus(OutboxState.QUEUED))
    assertEquals(SyncStatus.UPLOADING, OutboxStateMapper.toSyncStatus(OutboxState.IN_FLIGHT))
    assertEquals(SyncStatus.UPLOADING, OutboxStateMapper.toSyncStatus(OutboxState.RETRYING))
    assertEquals(SyncStatus.FAILED, OutboxStateMapper.toSyncStatus(OutboxState.REJECTED))
  }

  @Test
  fun toMutationSyncState_mapsEveryOutboxState() {
    assertEquals(
      MutationSyncState.QUEUED,
      OutboxStateMapper.toMutationSyncState(OutboxState.QUEUED),
    )
    assertEquals(
      MutationSyncState.UPLOADING,
      OutboxStateMapper.toMutationSyncState(OutboxState.IN_FLIGHT),
    )
    assertEquals(
      MutationSyncState.RETRYING,
      OutboxStateMapper.toMutationSyncState(OutboxState.RETRYING),
    )
    assertEquals(
      MutationSyncState.FAILED,
      OutboxStateMapper.toMutationSyncState(OutboxState.REJECTED),
    )
  }

  @Test
  fun recordState_roundTripsEveryOutboxState_andDefaultsUnspecifiedToQueued() {
    for (state in OutboxState.entries) {
      val proto = OutboxStateMapper.toRecordState(state)
      assertEquals(state, OutboxStateMapper.fromRecordState(proto))
    }
    assertEquals(
      OutboxState.QUEUED,
      OutboxStateMapper.fromRecordState(PendingMutationRecord.State.STATE_UNSPECIFIED),
    )
  }

  @Test
  fun dominantState_followsStrictPrecedenceRegardlessOfOrder() {
    assertNull(OutboxStateMapper.dominantState(emptyList()))
    assertEquals(
      OutboxState.REJECTED,
      OutboxStateMapper.dominantState(
        listOf(
          OutboxState.QUEUED,
          OutboxState.RETRYING,
          OutboxState.IN_FLIGHT,
          OutboxState.REJECTED,
        )
      ),
    )
    assertEquals(
      OutboxState.IN_FLIGHT,
      OutboxStateMapper.dominantState(
        listOf(OutboxState.QUEUED, OutboxState.RETRYING, OutboxState.IN_FLIGHT)
      ),
    )
    assertEquals(
      OutboxState.RETRYING,
      OutboxStateMapper.dominantState(listOf(OutboxState.QUEUED, OutboxState.RETRYING)),
    )
    assertEquals(OutboxState.QUEUED, OutboxStateMapper.dominantState(listOf(OutboxState.QUEUED)))
  }

  @Test
  fun deriveMutationSyncState_aggregatesPrecedenceAndFallback() {
    assertNull(OutboxStateMapper.deriveMutationSyncStateOrNull(emptyList()))
    assertEquals(
      MutationSyncState.UPLOADED,
      OutboxStateMapper.deriveMutationSyncState(emptyList()),
    )
    assertEquals(
      MutationSyncState.QUEUED,
      OutboxStateMapper.deriveMutationSyncState(emptyList(), fallback = MutationSyncState.QUEUED),
    )
    assertEquals(
      MutationSyncState.FAILED,
      OutboxStateMapper.deriveMutationSyncState(
        listOf(
          mutation("1", OutboxState.QUEUED),
          mutation("2", OutboxState.IN_FLIGHT),
          mutation("3", OutboxState.RETRYING),
          mutation("4", OutboxState.REJECTED),
        )
      ),
    )
    assertEquals(
      MutationSyncState.UPLOADING,
      OutboxStateMapper.deriveMutationSyncState(
        listOf(
          mutation("1", OutboxState.QUEUED),
          mutation("2", OutboxState.RETRYING),
          mutation("3", OutboxState.IN_FLIGHT),
        )
      ),
    )
    assertEquals(
      MutationSyncState.RETRYING,
      OutboxStateMapper.deriveMutationSyncState(
        listOf(mutation("1", OutboxState.QUEUED), mutation("2", OutboxState.RETRYING))
      ),
    )
    assertEquals(
      MutationSyncState.QUEUED,
      OutboxStateMapper.deriveMutationSyncState(listOf(mutation("1", OutboxState.QUEUED))),
    )
  }

  @Test
  fun deriveSyncStatus_aggregatesPrecedenceAndExcludesDroppedIds() {
    assertEquals(SyncStatus.SYNCED, OutboxStateMapper.deriveSyncStatus(emptyList()))

    val mixed =
      listOf(
        mutation("queued", OutboxState.QUEUED),
        mutation("rejected", OutboxState.REJECTED),
      )
    assertEquals(SyncStatus.FAILED, OutboxStateMapper.deriveSyncStatus(mixed))
    assertEquals(
      SyncStatus.UPLOADING,
      OutboxStateMapper.deriveSyncStatus(mixed, droppedIds = setOf("rejected")),
    )
    assertEquals(
      SyncStatus.SYNCED,
      OutboxStateMapper.deriveSyncStatus(mixed, droppedIds = setOf("queued", "rejected")),
    )
    assertEquals(
      SyncStatus.UPLOADING,
      OutboxStateMapper.deriveSyncStatus(listOf(mutation("retrying", OutboxState.RETRYING))),
    )
    assertEquals(
      SyncStatus.UPLOADING,
      OutboxStateMapper.deriveSyncStatus(listOf(mutation("inflight", OutboxState.IN_FLIGHT))),
    )
  }

  @Test
  fun deriveSaveStatus_prioritizesSendingOverRetryingWithErrorOverIdle() {
    val retryingWithError = mutation("r1", OutboxState.RETRYING, lastError = DomainError.Network)
    val retryingNoError = mutation("r2", OutboxState.RETRYING, lastError = null)
    val rejected = mutation("x1", OutboxState.REJECTED, lastError = DomainError.Validation)
    val queued = mutation("q1", OutboxState.QUEUED)

    assertEquals(
      SaveStatus.SAVING,
      OutboxStateMapper.deriveSaveStatus(isSending = true, outbox = listOf(retryingWithError)),
    )
    assertEquals(
      SaveStatus.FAILED,
      OutboxStateMapper.deriveSaveStatus(
        isSending = false,
        outbox = listOf(queued, rejected, retryingWithError),
      ),
    )
    assertEquals(
      SaveStatus.IDLE,
      OutboxStateMapper.deriveSaveStatus(
        isSending = false,
        outbox = listOf(queued, rejected, retryingNoError),
      ),
    )
    assertEquals(
      SaveStatus.IDLE,
      OutboxStateMapper.deriveSaveStatus(isSending = false, outbox = emptyList()),
    )
  }
}
