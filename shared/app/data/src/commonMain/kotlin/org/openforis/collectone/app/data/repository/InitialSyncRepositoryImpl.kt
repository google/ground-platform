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
package org.openforis.collectone.app.data.repository

import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.datasource.remote.GrpcSyncDataSource
import org.openforis.collectone.app.data.sync.InitialSyncLoader
import org.openforis.collectone.app.domain.repository.InitialSyncRepository

/**
 * [InitialSyncRepository] that loads the [LocalStore] from the remote service via
 * [InitialSyncLoader], or does nothing when no service is configured ([syncDataSource] is null).
 */
class InitialSyncRepositoryImpl(store: LocalStore, syncDataSource: GrpcSyncDataSource?) :
  InitialSyncRepository {
  private val loader = InitialSyncLoader(store, syncDataSource)

  override suspend fun syncIfNeeded() = loader.syncIfNeeded()

  override suspend fun resetLocalStore() = loader.reset()
}
