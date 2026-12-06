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
 */ package org.openforis.collectone.app.domain.repository

import kotlinx.coroutines.flow.Flow
import org.openforis.collectone.app.domain.model.debug.LocalTableContents
import org.openforis.collectone.app.domain.model.debug.LocalTableSummary

/**
 * Domain repository contract for the mobile app's hidden debug mode: whether it is on, and the
 * device's local database for its inspector.
 */
interface DebugRepository {
  /** Whether debug mode is on; it stays on between launches until turned off. */
  fun observeDebugMode(): Flow<Boolean>

  suspend fun setDebugMode(enabled: Boolean)

  /** The tables of the local database, or none when the app keeps no local database. */
  suspend fun localTables(): List<LocalTableSummary>

  /** The contents of the local database table [name], or null when there is no such table. */
  suspend fun localTable(name: String): LocalTableContents?
}
