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
package org.openforis.collectone.app.data.seed

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.datasource.remote.GrpcSyncDataSource

/**
 * Fills a [LocalStore] with the initial state of the user data service via [GrpcSyncDataSource].
 *
 * When no service is configured ([syncDataSource] is null), the store is left as is: the app starts
 * empty, and tests seed stores directly from the fixtures in `app-testing`.
 *
 * Concurrent [seedIfNeeded] and [reset] calls are serialized behind [seedMutex] so overlapping
 * callers do not issue duplicate full seed pulls.
 */
class SampleDataSeeder(
  private val store: LocalStore,
  private val syncDataSource: GrpcSyncDataSource?,
  private val defaultActiveSurveyId: String = "",
) {
  private val seedMutex = Mutex()

  /** Pulls the initial state unless the store already holds the current seed version. */
  suspend fun seedIfNeeded() {
    val syncDataSource = syncDataSource ?: return
    seedMutex.withLock {
      val currentVersion = store.transaction { preferences().seedVersion }
      if (currentVersion != SEED_VERSION) {
        syncDataSource.seedStoreFromGrpc(
          store = store,
          defaultActiveSurveyId = defaultActiveSurveyId,
          seedVersion = SEED_VERSION,
        )
      }
    }
  }

  /** Deletes everything in the store, then pulls the initial state again if a service is set. */
  suspend fun reset() {
    seedMutex.withLock {
      val previousActiveSurveyId = store.transaction { preferences().activeSurveyId }
      store.clear()
      val syncDataSource = syncDataSource ?: return
      syncDataSource.resetSyncTokens()
      syncDataSource.seedStoreFromGrpc(
        store = store,
        defaultActiveSurveyId = defaultActiveSurveyId.ifBlank { previousActiveSurveyId },
        seedVersion = SEED_VERSION,
      )
    }
  }

  companion object {
    /** Bump when the seed data changes shape, so existing stores are reseeded. */
    const val SEED_VERSION: Int = 23
  }
}
