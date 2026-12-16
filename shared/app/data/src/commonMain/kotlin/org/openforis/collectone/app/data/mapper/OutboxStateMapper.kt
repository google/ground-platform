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

import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.PendingMutation
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.SaveStatus
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.proto.userdata.PendingMutationRecord

/**
 * Single source of truth for mapping the internal outbox lifecycle ([OutboxState]) to derived
 * domain/UI sync statuses ([SyncStatus], [MutationSyncState], [SaveStatus]) and persisted wire
 * states ([PendingMutationRecord.State]).
 *
 * When multiple [PendingMutation] entries exist for one entity or submission, states aggregate by
 * highest precedence (`REJECTED` > `IN_FLIGHT` > `RETRYING` > `QUEUED`):
 * - [MutationSyncState] (`Uploads` drawer): `FAILED` (`REJECTED`) > `UPLOADING` (`IN_FLIGHT`) >
 *   `RETRYING` (`RETRYING`) > `QUEUED` (`QUEUED`), falling back to [MutationSyncState.UPLOADED] (or
 *   the caller's fallback) when no pending mutations remain.
 * - [SyncStatus] (entity/submission record badge): `FAILED` (any `REJECTED`) > `UPLOADING` (any
 *   `IN_FLIGHT`, `RETRYING`, or `QUEUED`) > `SYNCED` (no remaining pending mutations).
 * - [SaveStatus] (global save indicator): `SAVING` while the sync engine is actively sending, else
 *   `FAILED` while any mutation is `RETRYING` with a recorded error, else `IDLE`. Permanent
 *   rejections are surfaced separately by
 *   [org.openforis.collectone.app.data.sync.BackendErrorMonitor].
 */
object OutboxStateMapper {
  /** Maps a single [OutboxState] to the domain record [SyncStatus]. */
  fun toSyncStatus(state: OutboxState): SyncStatus =
    when (state) {
      OutboxState.REJECTED -> SyncStatus.FAILED
      OutboxState.IN_FLIGHT,
      OutboxState.RETRYING,
      OutboxState.QUEUED -> SyncStatus.UPLOADING
    }

  /** Maps a single [OutboxState] to the `Uploads` log [MutationSyncState]. */
  fun toMutationSyncState(state: OutboxState): MutationSyncState =
    when (state) {
      OutboxState.REJECTED -> MutationSyncState.FAILED
      OutboxState.IN_FLIGHT -> MutationSyncState.UPLOADING
      OutboxState.RETRYING -> MutationSyncState.RETRYING
      OutboxState.QUEUED -> MutationSyncState.QUEUED
    }

  /** Maps a single [OutboxState] to its persisted proto [PendingMutationRecord.State]. */
  fun toRecordState(state: OutboxState): PendingMutationRecord.State =
    when (state) {
      OutboxState.QUEUED -> PendingMutationRecord.State.STATE_QUEUED
      OutboxState.IN_FLIGHT -> PendingMutationRecord.State.STATE_IN_FLIGHT
      OutboxState.RETRYING -> PendingMutationRecord.State.STATE_RETRYING
      OutboxState.REJECTED -> PendingMutationRecord.State.STATE_REJECTED
    }

  /**
   * Maps a persisted proto [PendingMutationRecord.State] back to [OutboxState]. Unspecified entries
   * default to [OutboxState.QUEUED] so restored mutations are safely retried.
   */
  fun fromRecordState(state: PendingMutationRecord.State): OutboxState =
    when (state) {
      PendingMutationRecord.State.STATE_IN_FLIGHT -> OutboxState.IN_FLIGHT
      PendingMutationRecord.State.STATE_RETRYING -> OutboxState.RETRYING
      PendingMutationRecord.State.STATE_REJECTED -> OutboxState.REJECTED
      PendingMutationRecord.State.STATE_QUEUED,
      PendingMutationRecord.State.STATE_UNSPECIFIED -> OutboxState.QUEUED
    }

  /**
   * Returns the highest-precedence [OutboxState] in [states] (`REJECTED` > `IN_FLIGHT` >
   * `RETRYING` > `QUEUED`), or `null` when [states] is empty.
   */
  fun dominantState(states: Iterable<OutboxState>): OutboxState? =
    states.minByOrNull(::precedenceOf)

  /**
   * Derives the aggregate record [SyncStatus] for [pending] mutations, excluding any mutation IDs
   * in [droppedIds] (such as no-ops dropped during rebase). Returns [SyncStatus.SYNCED] when no
   * pending mutations remain.
   */
  fun deriveSyncStatus(
    pending: Iterable<PendingMutation>,
    droppedIds: Set<String> = emptySet(),
  ): SyncStatus {
    val dominant =
      dominantState(
        pending.asSequence().filterNot { it.mutationId in droppedIds }.map { it.state }.asIterable()
      )
    return dominant?.let(::toSyncStatus) ?: SyncStatus.SYNCED
  }

  /**
   * Derives the aggregate [MutationSyncState] for [pending] mutations using precedence `FAILED` >
   * `UPLOADING` > `RETRYING` > `QUEUED`, or returns `null` when [pending] is empty.
   */
  fun deriveMutationSyncStateOrNull(pending: Iterable<PendingMutation>): MutationSyncState? =
    dominantState(pending.map { it.state })?.let(::toMutationSyncState)

  /**
   * Derives the aggregate [MutationSyncState] for [pending] mutations, returning [fallback] when
   * [pending] is empty.
   */
  fun deriveMutationSyncState(
    pending: Iterable<PendingMutation>,
    fallback: MutationSyncState = MutationSyncState.UPLOADED,
  ): MutationSyncState = deriveMutationSyncStateOrNull(pending) ?: fallback

  /**
   * Derives the global [SaveStatus] from whether the sync engine is currently sending ([isSending])
   * and the current [outbox] mutations.
   */
  fun deriveSaveStatus(isSending: Boolean, outbox: Iterable<PendingMutation>): SaveStatus =
    when {
      isSending -> SaveStatus.SAVING
      outbox.any { it.state == OutboxState.RETRYING && it.lastError != null } -> SaveStatus.FAILED
      else -> SaveStatus.IDLE
    }

  private fun precedenceOf(state: OutboxState): Int =
    when (state) {
      OutboxState.REJECTED -> 0
      OutboxState.IN_FLIGHT -> 1
      OutboxState.RETRYING -> 2
      OutboxState.QUEUED -> 3
    }
}
