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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.app.client.auth.FakeAuthClient
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.remote.GrpcSyncDataSource
import org.openforis.collectone.app.data.datasource.remote.SeedUserDataService
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.domain.model.UserDataSyncState
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.app.domain.repository.InitialSyncRepository
import org.openforis.collectone.proto.survey.ListOrganizationsRequest
import org.openforis.collectone.proto.survey.ListOrganizationsResponse
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsResponse
import org.openforis.collectone.proto.survey.OrganizationServiceServer
import org.openforis.collectone.proto.survey.SurveyServiceServer

@OptIn(ExperimentalCoroutinesApi::class)
class SyncCoordinatorConcurrencyTest {

  private fun TestScope.newCoordinator(
    store: InMemoryLocalStore = InMemoryLocalStore(),
    seed: SeedUserDataService = SeedUserDataService(),
    connectivity: ConnectivityRepository = ConnectivityRepository(initialIsOnline = true),
    onListOrganizations: suspend () -> Unit = {},
  ): SyncCoordinator {
    val orgService =
      object : OrganizationServiceServer by seed {
        override suspend fun ListOrganizations(
          request: ListOrganizationsRequest
        ): ListOrganizationsResponse {
          onListOrganizations()
          return seed.ListOrganizations(request)
        }
      }
    val client = CollectOneGrpcClient(seed, orgService, seed, seed)
    return SyncCoordinator(
      store = store,
      syncDataSource = GrpcSyncDataSource(client),
      drainer = OutboxDrainer(store, client),
      connectivity = connectivity,
      scope = backgroundScope,
      retryBackoff = RetryBackoff(jitterRatio = 0.0),
    )
  }

  @Test
  fun runInitialSync_concurrentCallersShareSingleInFlightSeed() = runTest {
    val coordinator = newCoordinator()
    val gate = CompletableDeferred<Unit>()
    var executions = 0

    val callers =
      List(3) {
        async {
          coordinator.runInitialSync {
            executions++
            gate.await()
          }
        }
      }
    runCurrent()

    assertEquals(1, executions)
    assertTrue(callers.none { it.isCompleted })

    gate.complete(Unit)
    callers.awaitAll()
    assertEquals(1, executions)

    // After completion, a subsequent call may run again.
    coordinator.runInitialSync { executions++ }
    assertEquals(2, executions)
  }

  @Test
  fun runInitialSync_concurrentCallersShareFailure_andAllowRetryAfter() = runTest {
    val coordinator = newCoordinator()
    val gate = CompletableDeferred<Unit>()
    var attempts = 0

    val first = async {
      assertFailsWith<IllegalStateException> {
        coordinator.runInitialSync {
          attempts++
          gate.await()
          error("boom")
        }
      }
    }
    val second = async {
      assertFailsWith<IllegalStateException> {
        coordinator.runInitialSync {
          attempts++
          error("should not run")
        }
      }
    }
    runCurrent()
    assertEquals(1, attempts)

    gate.complete(Unit)
    assertEquals("boom", first.await().message)
    assertEquals("boom", second.await().message)
    assertEquals(1, attempts)

    // Subsequent retry runs cleanly once the failed in-flight seed is cleared.
    coordinator.runInitialSync { attempts++ }
    assertEquals(2, attempts)
  }

  @Test
  fun runInitialSync_andSyncNow_doNotOverlap() = runTest {
    val events = mutableListOf<String>()
    val seedStarted = CompletableDeferred<Unit>()
    val releaseSeed = CompletableDeferred<Unit>()
    val coordinator =
      newCoordinator(
        onListOrganizations = {
          events += "pull"
        }
      )

    val seedJob = launch {
      coordinator.runInitialSync {
        events += "seed-start"
        seedStarted.complete(Unit)
        releaseSeed.await()
        events += "seed-end"
      }
    }
    seedStarted.await()

    val pullJob = launch { coordinator.syncNow() }
    runCurrent()
    assertEquals(listOf("seed-start"), events)

    releaseSeed.complete(Unit)
    seedJob.join()
    pullJob.join()
    assertEquals(listOf("seed-start", "seed-end", "pull"), events)
  }

  @Test
  fun syncNow_blocksRunInitialSeedUntilPullCompletes() = runTest {
    val events = mutableListOf<String>()
    val pullStarted = CompletableDeferred<Unit>()
    val releasePull = CompletableDeferred<Unit>()
    val coordinator =
      newCoordinator(
        onListOrganizations = {
          events += "pull-start"
          pullStarted.complete(Unit)
          releasePull.await()
          events += "pull-end"
        }
      )

    val pullJob = launch { coordinator.syncNow() }
    pullStarted.await()

    val seedJob = launch { coordinator.runInitialSync { events += "seed" } }
    runCurrent()
    assertEquals(listOf("pull-start"), events)

    releasePull.complete(Unit)
    pullJob.join()
    seedJob.join()
    assertEquals(listOf("pull-start", "pull-end", "seed"), events)
  }

  @Test
  fun start_calledMultipleTimes_doesNotLaunchDuplicateLoops() = runTest {
    var pulls = 0
    val connectivity = ConnectivityRepository(initialIsOnline = false)
    val coordinator = newCoordinator(connectivity = connectivity, onListOrganizations = { pulls++ })

    repeat(5) { coordinator.start() }
    runCurrent()
    assertEquals(0, pulls)

    connectivity.setOnline(true)
    runCurrent()
    assertEquals(1, pulls)
  }

  @Test
  fun stopDuringInFlightSyncNow_discardsStaleActivityAndRetryTimer() = runTest {
    val pullStarted = CompletableDeferred<Unit>()
    val releasePull = CompletableDeferred<Unit>()
    var pulls = 0
    val coordinator =
      newCoordinator(
        onListOrganizations = {
          pulls++
          pullStarted.complete(Unit)
          releasePull.await()
          error("transient failure")
        }
      )

    val syncJob = launch { coordinator.syncNow() }
    pullStarted.await()
    assertTrue(coordinator.activity.value.isSyncing)

    coordinator.stop()
    assertEquals(SyncActivity(), coordinator.activity.value)

    releasePull.complete(Unit)
    syncJob.join()
    assertFalse(coordinator.activity.value.isSyncing)
    assertNull(coordinator.activity.value.lastError)

    advanceTimeBy(120_000L)
    runCurrent()
    assertEquals(1, pulls)
  }

  @Test
  fun sampleDataSeeder_concurrentSeedIfNeeded_executesSingleSeedPull() = runTest {
    val store = InMemoryLocalStore()
    val seed = SeedUserDataService()
    val gate = CompletableDeferred<Unit>()
    var overviewCalls = 0
    val surveyService =
      object : SurveyServiceServer by seed {
        override suspend fun ListSurveyOverviews(
          request: ListSurveyOverviewsRequest
        ): ListSurveyOverviewsResponse {
          overviewCalls++
          gate.await()
          return seed.ListSurveyOverviews(request)
        }
      }
    val client = CollectOneGrpcClient(surveyService, seed, seed, seed)
    val seeder = InitialSyncLoader(store, GrpcSyncDataSource(client))

    val jobs = List(3) { async { seeder.syncIfNeeded() } }
    runCurrent()
    assertEquals(1, overviewCalls)

    gate.complete(Unit)
    jobs.awaitAll()
    assertEquals(1, overviewCalls)
    assertEquals(
      InitialSyncLoader.INITIAL_SYNC_VERSION,
      store.transaction { preferences().initialSyncVersion },
    )
  }

  @Test
  fun userDataSynchronizer_duplicateStartAndRetryWhileSyncing_runSingleSeed() = runTest {
    val store = InMemoryLocalStore()
    val client = SeedUserDataService().client()
    val syncDataSource = GrpcSyncDataSource(client)
    val gate = CompletableDeferred<Unit>()
    var seeds = 0
    val sampleData =
      object : InitialSyncRepository {
        override suspend fun syncIfNeeded() {
          seeds++
          gate.await()
        }

        override suspend fun resetLocalStore() = Unit
      }
    val coordinator =
      SyncCoordinator(
        store = store,
        syncDataSource = syncDataSource,
        drainer = OutboxDrainer(store, client),
        connectivity = ConnectivityRepository(initialIsOnline = false),
        scope = backgroundScope,
      )
    val synchronizer =
      UserDataSynchronizer(
        serviceUrl = "http://service.test",
        syncDataSource = syncDataSource,
        authClient = FakeAuthClient(),
        localStore = store,
        initialSyncRepository = sampleData,
        surveyRepository = SurveyRepositoryImpl(store),
        syncEngine =
          UserDataSynchronizer.SyncEngine(
            coordinator = coordinator,
            topicSubscriptionManager = null,
            statePersistence = { null },
          ),
        scope = backgroundScope,
      )

    synchronizer.start()
    synchronizer.start()
    runCurrent()
    assertEquals(UserDataSyncState.Syncing, synchronizer.state.value)
    assertEquals(1, seeds)

    // Calling retry() while the initial seed is actively in flight does not start a duplicate seed.
    synchronizer.retry()
    runCurrent()
    assertEquals(1, seeds)

    gate.complete(Unit)
    runCurrent()
    assertEquals(UserDataSyncState.Synced, synchronizer.state.value)
    assertEquals(1, seeds)
  }
}
