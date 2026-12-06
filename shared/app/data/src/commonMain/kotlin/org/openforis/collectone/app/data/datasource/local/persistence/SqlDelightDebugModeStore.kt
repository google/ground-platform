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
 */ package org.openforis.collectone.app.data.datasource.local.persistence

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import org.openforis.collectone.app.data.datasource.local.session.DebugModeStore

/** [DebugModeStore] in the local database's `debug_mode` table (one row). */
class SqlDelightDebugModeStore(private val connection: LocalDatabaseConnection) : DebugModeStore {
  override suspend fun load(): Boolean = connection.withDatabase { db ->
    db.debugModeQueries.select().awaitAsOneOrNull() == 1L
  }

  override suspend fun save(enabled: Boolean) {
    connection.withDatabase { db -> db.debugModeQueries.put(if (enabled) 1L else 0L) }
  }
}
