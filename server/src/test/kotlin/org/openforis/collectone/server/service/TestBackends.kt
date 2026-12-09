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
package org.openforis.collectone.server.service

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.server.app.loadSeed
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.data.TestSpannerEmulator
import org.openforis.collectone.server.media.MediaStore

/**
 * JUnit tag of the tests that need the Spanner emulator. `./gradlew test` skips them, and
 * `./gradlew spannerTest` runs them (see [TestSpannerEmulator]).
 */
const val SPANNER_TAG = "spanner"

/**
 * The context of a test whose calls run as the development fallback caller
 * ([Authenticator.DEFAULT_DEV_CALLER]): an administrator for whom request fields such as `user_id`
 * name the user. RPC handlers refuse calls without a caller, so tests of what a service does,
 * rather than of who may call it, pass this to `runTest`; tests about access name their callers.
 */
val asDevelopmentCaller: CoroutineContext = CallerElement(Authenticator.DEFAULT_DEV_CALLER)

/** `runTest` with [asDevelopmentCaller]: [block]'s calls run as the development fallback caller. */
fun devTest(block: suspend TestScope.() -> Unit): TestResult =
  runTest(asDevelopmentCaller) { block() }

/**
 * A backend over an [InMemoryDataStore] loaded with the bundled sample seed, for unit tests that
 * don't need Spanner.
 */
fun sampleBackend(mediaStore: MediaStore? = null): CollectOneBackend =
  CollectOneBackend(InMemoryDataStore(loadSeed(null)), mediaStore = mediaStore)
