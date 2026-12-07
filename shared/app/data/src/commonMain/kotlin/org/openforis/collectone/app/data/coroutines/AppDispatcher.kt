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
package org.openforis.collectone.app.data.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/**
 * Default [CoroutineDispatcher] backing the app's background scope (`AppScope`) and fallback
 * data-layer scopes when a host or test does not override `AppDispatcher` in Koin or pass an
 * explicit [CoroutineScope].
 *
 * - Android and iOS use [kotlinx.coroutines.Dispatchers.Default] so sync, persistence, and
 *   repository observers run on the shared worker pool (including when initialized off the main
 *   thread, such as from background push workers) rather than remaining unconfined.
 * - JVM and single-threaded WasmJS use [kotlinx.coroutines.Dispatchers.Unconfined], matching
 *   `ViewModelDispatcher`: non-suspending in-memory store writes complete and propagate to
 *   `StateFlow` observers synchronously before the calling function returns, keeping unit tests
 *   deterministic.
 */
expect val DefaultAppDispatcher: CoroutineDispatcher

/**
 * Creates a standalone supervised [CoroutineScope] on [dispatcher] (defaults to
 * [DefaultAppDispatcher]).
 */
internal fun defaultAppScope(
  dispatcher: CoroutineDispatcher = DefaultAppDispatcher
): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)
