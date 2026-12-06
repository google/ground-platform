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
 */ package org.openforis.collectone.app.data.datasource.local.session

/**
 * Keeps whether the mobile app's hidden debug mode is on between launches, so it stays on until the
 * user turns it off in Settings.
 */
interface DebugModeStore {
  /** Whether debug mode was left on; false when it was never turned on. */
  suspend fun load(): Boolean

  /** Stores whether debug mode is on. */
  suspend fun save(enabled: Boolean)
}

/**
 * [DebugModeStore] that keeps the flag only while the app runs, for hosts without a local database
 * (the web console, tests, the workbench).
 */
class InMemoryDebugModeStore(private var stored: Boolean = false) : DebugModeStore {
  override suspend fun load(): Boolean = stored

  override suspend fun save(enabled: Boolean) {
    stored = enabled
  }
}
