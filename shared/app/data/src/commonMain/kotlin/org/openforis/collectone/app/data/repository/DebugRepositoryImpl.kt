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
 */ package org.openforis.collectone.app.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import org.openforis.collectone.app.data.datasource.local.persistence.LocalDatabaseInspector
import org.openforis.collectone.app.data.datasource.local.session.DebugModeStore
import org.openforis.collectone.app.domain.model.debug.LocalTableContents
import org.openforis.collectone.app.domain.model.debug.LocalTableSummary
import org.openforis.collectone.app.domain.repository.DebugRepository

/**
 * [DebugRepository] that keeps the debug mode flag in [store] and reads the local database through
 * [inspector] (null on hosts without a local database).
 */
class DebugRepositoryImpl(
  private val store: DebugModeStore,
  private val inspector: LocalDatabaseInspector?,
) : DebugRepository {
  /** Whether debug mode is on, or null until first read from [store]. */
  private val debugMode = MutableStateFlow<Boolean?>(null)

  override fun observeDebugMode(): Flow<Boolean> = flow {
    if (debugMode.value == null) debugMode.compareAndSet(null, store.load())
    emitAll(debugMode.filterNotNull())
  }

  override suspend fun setDebugMode(enabled: Boolean) {
    store.save(enabled)
    debugMode.value = enabled
  }

  override suspend fun localTables(): List<LocalTableSummary> = inspector?.tables().orEmpty()

  override suspend fun localTable(name: String): LocalTableContents? = inspector?.table(name)
}
