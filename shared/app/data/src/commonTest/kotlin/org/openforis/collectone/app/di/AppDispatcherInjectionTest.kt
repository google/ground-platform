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
package org.openforis.collectone.app.di

import kotlin.coroutines.Continuation
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.remote.GrpcSyncDataSource
import org.openforis.collectone.app.data.datasource.remote.SeedUserDataService
import org.openforis.collectone.app.domain.repository.NoticeRepository

@OptIn(ExperimentalCoroutinesApi::class)
class AppDispatcherInjectionTest {

  @Test
  fun overridingAppDispatcher_controlsAppScopeNoticeRepositoryAndSyncDataSource() {
    val scheduler = TestCoroutineScheduler()
    val testDispatcher = StandardTestDispatcher(scheduler)
    val client = SeedUserDataService().client()
    val app = koinApplication {
      modules(
        platformModule(),
        dataModule(AppConfig(userDataClient = { client })),
        module { single<CoroutineDispatcher>(AppDispatcher) { testDispatcher } },
      )
    }
    try {
      val scope = app.koin.get<CoroutineScope>(AppScope)
      assertSame(testDispatcher, scope.coroutineContext[ContinuationInterceptor])

      val syncDataSource = app.koin.get<GrpcSyncDataSource>()
      assertSame(testDispatcher, syncDataSource.fallbackDispatcher)

      val notices = app.koin.get<NoticeRepository>()
      notices.showResolved { "Saved offline" }
      assertNull(notices.notice.value)

      scheduler.advanceUntilIdle()
      assertEquals("Saved offline", notices.notice.value)
    } finally {
      app.close()
    }
  }

  @Test
  fun seedStoreFromGrpc_usesInjectedFallbackDispatcherWhenCallerHasNone() {
    val scheduler = TestCoroutineScheduler()
    val testDispatcher = StandardTestDispatcher(scheduler)
    val store = InMemoryLocalStore()
    val syncDataSource =
      GrpcSyncDataSource(
        grpcClient = SeedUserDataService().client(),
        fallbackDispatcher = testDispatcher,
      )
    var completion: Result<Unit>? = null
    val block: suspend () -> Unit = {
      syncDataSource.pullInitialSync(store, defaultActiveSurveyId = "", initialSyncVersion = 1)
    }
    block.startCoroutine(Continuation(EmptyCoroutineContext) { completion = it })

    // Suspended on the injected StandardTestDispatcher rather than running unconfined.
    assertNull(completion)

    scheduler.advanceUntilIdle()
    assertEquals(Result.success(Unit), completion)
  }
}
