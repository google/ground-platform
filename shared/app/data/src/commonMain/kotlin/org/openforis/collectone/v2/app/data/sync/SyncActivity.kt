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
package org.openforis.collectone.v2.app.data.sync

import com.squareup.wire.Instant
import org.openforis.collectone.v2.app.domain.error.DomainError

/** What the [SyncCoordinator] is doing, for status indicators. */
data class SyncActivity(
  val isSyncing: Boolean = false,
  /**
   * Whether this sync is sending outbox mutations: from its first send until its drain ends, or,
   * when a send found a stale base, until the pull and the drain that resends it end. False for
   * syncs (polls, catch-ups) that send nothing, even while mutations wait in the outbox.
   */
  val isSending: Boolean = false,
  /**
   * Why the last sync attempt failed, cleared by the next successful one. The raw detail is only
   * logged.
   */
  val lastError: DomainError? = null,
  /** When the last sync finished without an error, or null if none has. */
  val lastSyncedAt: kotlin.time.Instant? = null,
)
