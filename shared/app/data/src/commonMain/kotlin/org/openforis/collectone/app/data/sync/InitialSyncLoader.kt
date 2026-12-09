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
package org.openforis.collectone.app.data.sync

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.datasource.remote.GrpcSyncDataSource

/**
 * Fills a [LocalStore] with the initial state of the remote service via [GrpcSyncDataSource].
 *
 * When no service is configured ([syncDataSource] is null), the store is left as is: the app starts
 * empty, and tests populate stores directly from the fixtures in `app-testing`.
 *
 * Concurrent [syncIfNeeded] and [reset] calls are serialized behind [syncMutex] so overlapping
 * callers do not issue duplicate full initial sync pulls.
 */
class InitialSyncLoader(
  private val store: LocalStore,
  private val syncDataSource: GrpcSyncDataSource?,
  private val defaultActiveSurveyId: String = "",
) {
  private val syncMutex = Mutex()

  /** Pulls the initial state unless the store already holds the current initial sync version. */
  suspend fun syncIfNeeded() {
    val syncDataSource = syncDataSource ?: return
    syncMutex.withLock {
      val currentVersion = store.transaction { preferences().initialSyncVersion }
      if (currentVersion != INITIAL_SYNC_VERSION) {
        syncDataSource.pullInitialSync(
          store = store,
          defaultActiveSurveyId = defaultActiveSurveyId,
          initialSyncVersion = INITIAL_SYNC_VERSION,
        )
      }
    }
  }

  /** Deletes everything in the store, then pulls the initial state again if a service is set. */
  suspend fun reset() {
    syncMutex.withLock {
      val previousActiveSurveyId = store.transaction { preferences().activeSurveyId }
      store.clear()
      val syncDataSource = syncDataSource ?: return
      syncDataSource.resetSyncTokens()
      syncDataSource.pullInitialSync(
        store = store,
        defaultActiveSurveyId = defaultActiveSurveyId.ifBlank { previousActiveSurveyId },
        initialSyncVersion = INITIAL_SYNC_VERSION,
      )
    }
  }

  companion object {
    /** Bump when the initial sync snapshot shape changes so existing stores re-pull. */
    const val INITIAL_SYNC_VERSION: Int = 24
  }
}
