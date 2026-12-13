/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.data.sync

import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.client.grpc.GrpcWebException
import org.openforis.collectone.app.client.grpc.GrpcWebTransport
import org.openforis.collectone.app.client.push.PushSubscriptionClient
import org.openforis.collectone.app.client.push.surveyDefTopic
import org.openforis.collectone.app.client.push.surveyEntitiesTopic
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.remote.GrpcSyncDataSource
import org.openforis.collectone.app.data.datasource.remote.SeedUserDataService
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.model.ImpactEvent
import org.openforis.collectone.app.domain.model.ImpactEventType
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.DataMutationResult
import org.openforis.collectone.proto.data.DataServiceServer
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.MutateDataResponse
import org.openforis.collectone.proto.data.RecordImpactEventsRequest
import org.openforis.collectone.proto.data.RecordImpactEventsResponse
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.SurveyServiceServer

/** The sync loop: drain then pull, and nothing while offline. */
class SyncCoordinatorTest {
  private val store = InMemoryLocalStore()
  private val seed = SeedUserDataService()
  private val sent = mutableListOf<MutateDataRequest>()
  private var sendAttempts = 0
  private val dataService =
    object : DataServiceServer by seed {
      override suspend fun MutateData(request: MutateDataRequest) =
        MutateDataResponse(
            results =
              request.mutations.map {
                DataMutationResult(
                  entity =
                    EntityRecord(
                      entity_id = it.entity_mutation!!.entity_id,
                      survey_id = request.survey_id,
                      revision = 1,
                      commit_timestamp = ofEpochSecond(1_900_000_000L, 0L),
                    )
                )
              }
          )
          .also { sent += request }
    }
  private val client = CollectOneGrpcClient(seed, seed, seed, dataService)
  private val connectivity = ConnectivityRepository(initialIsOnline = false)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
  private val coordinator =
    SyncCoordinator(
      store = store,
      syncDataSource = GrpcSyncDataSource(client),
      drainer = OutboxDrainer(store, client),
      connectivity = connectivity,
      scope = scope,
    )

  private fun recordEdit() = runNow {
    store.transaction {
      OutboxRecorder()
        .record(
          this,
          MutationTarget.Data("s1"),
          Rebaser.entityKey("e1"),
          MutationPayload.Data(
            DataMutation(
              entity_mutation = EntityMutation(entity_id = "e1", upsert = EntityRecord(label = "A"))
            )
          ),
        )
    }
  }

  @Test
  fun offline_syncNowDoesNothing() {
    recordEdit()

    runNow { coordinator.syncNow() }

    assertTrue(sent.isEmpty())
    assertEquals(1, runNow { store.transaction { outbox() } }.size)
    scope.cancel()
  }

  @Test
  fun online_syncNowDrainsThenPulls() {
    recordEdit()
    connectivity.setOnline(true)

    runNow { coordinator.syncNow() }

    assertEquals(1, sent.size)
    assertEquals(emptyList(), runNow { store.transaction { outbox() } })
    // The pull ran: the seed's surveys are in the store.
    assertTrue(runNow { store.transaction { surveys() } }.isNotEmpty())
    assertNull(coordinator.activity.value.lastError)
    scope.cancel()
  }

  /** A coordinator whose service answers each `MutateData` call with the next of [failures]. */
  private fun coordinatorWithSendFailures(
    failures: MutableList<GrpcWebException?>
  ): SyncCoordinator {
    val failingDataService =
      object : DataServiceServer by dataService {
        override suspend fun MutateData(request: MutateDataRequest): MutateDataResponse {
          sendAttempts++
          failures.removeFirstOrNull()?.let { throw it }
          return dataService.MutateData(request)
        }
      }
    val failingClient = CollectOneGrpcClient(seed, seed, seed, failingDataService)
    return SyncCoordinator(
      store = store,
      syncDataSource = GrpcSyncDataSource(failingClient),
      drainer = OutboxDrainer(store, failingClient),
      connectivity = connectivity,
      scope = scope,
    )
  }

  private fun clearSendBackoff() = runNow {
    store.transaction { putOutbox(outbox().map { it.copy(notBefore = null) }) }
  }

  @Test
  fun transientFailureThenStaleBase_pullsAndRetriesInOneSync() {
    val staleBase =
      GrpcWebException(GrpcWebTransport.FAILED_PRECONDITION, "/MutateData", "Stale base version")
    val failingCoordinator =
      coordinatorWithSendFailures(
        mutableListOf(GrpcWebException(GrpcWebTransport.UNAVAILABLE, "/MutateData", "x"), staleBase)
      )
    recordEdit()
    connectivity.setOnline(true)

    // The outage: the mutation waits out its backoff.
    runNow { failingCoordinator.syncNow() }
    assertEquals(OutboxState.RETRYING, runNow { store.transaction { outbox() } }.single().state)

    // The stale base on the second attempt: the sync pulls and resends, and the resend succeeds.
    clearSendBackoff()
    runNow { failingCoordinator.syncNow() }

    assertEquals(3, sendAttempts)
    assertEquals(1, sent.size)
    assertEquals(emptyList(), runNow { store.transaction { outbox() } })
    assertNull(failingCoordinator.activity.value.lastError)
    scope.cancel()
  }

  @Test
  fun preconditionThatPersistsAfterThePull_rejectsTheMutationAsNotEditable() {
    val closed =
      GrpcWebException(GrpcWebTransport.FAILED_PRECONDITION, "/MutateData", "This survey is closed")
    val failingCoordinator = coordinatorWithSendFailures(mutableListOf(closed, closed, closed))
    recordEdit()
    connectivity.setOnline(true)

    runNow { failingCoordinator.syncNow() }

    // One send, the pull, and one resend.
    assertEquals(2, sendAttempts)
    val rejected = runNow { store.transaction { outbox() } }.single()
    assertEquals(OutboxState.REJECTED, rejected.state)
    assertEquals(DomainError.NotEditable, rejected.lastError)
    assertTrue(runNow { store.transaction { surveys() } }.isNotEmpty())
    scope.cancel()
  }

  @Test
  fun closedSurvey_afterATransientFailure_stillEndsNotEditable() {
    val closed =
      GrpcWebException(GrpcWebTransport.FAILED_PRECONDITION, "/MutateData", "This survey is closed")
    val failingCoordinator =
      coordinatorWithSendFailures(
        mutableListOf(
          GrpcWebException(GrpcWebTransport.UNAVAILABLE, "/MutateData", "x"),
          closed,
          closed,
          closed,
        )
      )
    recordEdit()
    connectivity.setOnline(true)

    runNow { failingCoordinator.syncNow() }
    clearSendBackoff()
    runNow { failingCoordinator.syncNow() }

    assertEquals(3, sendAttempts)
    val rejected = runNow { store.transaction { outbox() } }.single()
    assertEquals(OutboxState.REJECTED, rejected.state)
    assertEquals(DomainError.NotEditable, rejected.lastError)
    scope.cancel()
  }

  /** A coordinator whose service answers `RecordImpactEvents` with [recordImpactEvents]. */
  private fun coordinatorWithImpactUpload(
    recordImpactEvents: (RecordImpactEventsRequest) -> RecordImpactEventsResponse
  ): SyncCoordinator {
    val impactDataService =
      object : DataServiceServer by dataService {
        override suspend fun RecordImpactEvents(request: RecordImpactEventsRequest) =
          recordImpactEvents(request)
      }
    val impactClient = CollectOneGrpcClient(seed, seed, seed, impactDataService)
    return SyncCoordinator(
      store = store,
      syncDataSource = GrpcSyncDataSource(impactClient),
      drainer = OutboxDrainer(store, impactClient),
      connectivity = connectivity,
      scope = scope,
    )
  }

  private fun recordImpactEvent() = runNow {
    store.transaction {
      putImpactEvents(
        listOf(
          ImpactEvent(
            id = "ie1",
            type = ImpactEventType.entries.first(),
            surveyId = "s1",
            organizationId = null,
            occurredAt = "2026-01-01T00:00:00Z",
            actorUserId = "u1",
          )
        )
      )
    }
  }

  private fun impactEvents() = runNow { store.transaction { impactEvents() } }

  @Test
  fun impactEventUpload_marksEventsUploaded() {
    val uploaded = mutableListOf<RecordImpactEventsRequest>()
    val impactCoordinator = coordinatorWithImpactUpload {
      uploaded += it
      RecordImpactEventsResponse()
    }
    recordImpactEvent()
    connectivity.setOnline(true)

    runNow { impactCoordinator.syncNow() }

    assertEquals(1, uploaded.single().events.size)
    assertTrue(impactEvents().single().isUploaded)
    scope.cancel()
  }

  @Test
  fun failingImpactEventUpload_stillPulls_andLeavesEventsForTheNextSync() {
    var uploadAttempts = 0
    var failUpload = true
    val impactCoordinator = coordinatorWithImpactUpload {
      uploadAttempts++
      if (failUpload) throw GrpcWebException(GrpcWebTransport.INTERNAL, "/RecordImpactEvents", "x")
      RecordImpactEventsResponse()
    }
    recordEdit()
    recordImpactEvent()
    connectivity.setOnline(true)

    runNow { impactCoordinator.syncNow() }

    // The edit was sent and the pull ran (the seed's surveys are in the store), without an error.
    assertEquals(1, sent.size)
    assertTrue(runNow { store.transaction { surveys() } }.isNotEmpty())
    assertNull(impactCoordinator.activity.value.lastError)
    assertFalse(impactCoordinator.activity.value.isSyncing)
    assertEquals(1, uploadAttempts)
    assertFalse(impactEvents().single().isUploaded)

    // The next sync sends the events again.
    failUpload = false
    runNow { impactCoordinator.syncNow() }

    assertEquals(2, uploadAttempts)
    assertTrue(impactEvents().single().isUploaded)
    scope.cancel()
  }

  @Test
  fun openSurveyList_pollsAtTheCollaborativeInterval() {
    assertEquals(SyncCoordinator.IDLE_POLL_MS, coordinator.pollIntervalMillis())
    coordinator.setSurveyListOpen(true)
    assertEquals(SyncCoordinator.COLLABORATIVE_POLL_MS, coordinator.pollIntervalMillis())
    coordinator.setSurveyListOpen(false)
    assertEquals(SyncCoordinator.IDLE_POLL_MS, coordinator.pollIntervalMillis())
    scope.cancel()
  }

  @Test
  fun pushSubscriptionsActive_suppressesIdleForegroundPollOnly() {
    coordinator.setForeground(true)
    assertTrue(coordinator.shouldPollInForeground())

    coordinator.setPushSubscriptionsActive(true)
    assertFalse(coordinator.shouldPollInForeground())

    coordinator.setSurveyListOpen(true)
    assertTrue(coordinator.shouldPollInForeground())
    coordinator.setSurveyListOpen(false)
    assertFalse(coordinator.shouldPollInForeground())

    coordinator.setCollaborativeView(true)
    assertTrue(coordinator.shouldPollInForeground())
    coordinator.setCollaborativeView(false)
    assertFalse(coordinator.shouldPollInForeground())
    scope.cancel()
  }

  @Test
  fun scopedSync_defAndEntities_onlyCallsTargetedRpcs() {
    var batchOverviewCalls = 0
    var getSurveyCalls = 0
    var listEntitiesCalls = 0
    var listSubmissionsCalls = 0

    val trackingSurveyService =
      object : SurveyServiceServer by seed {
        override suspend fun BatchGetSurveyOverviews(request: BatchGetSurveyOverviewsRequest) =
          seed.BatchGetSurveyOverviews(request).also { batchOverviewCalls++ }

        override suspend fun GetSurvey(request: GetSurveyRequest) =
          seed.GetSurvey(request).also { getSurveyCalls++ }
      }
    val trackingDataService =
      object : DataServiceServer by seed {
        override suspend fun ListEntities(request: ListEntitiesRequest) =
          seed.ListEntities(request).also { listEntitiesCalls++ }

        override suspend fun ListSubmissions(request: ListSubmissionsRequest) =
          seed.ListSubmissions(request).also { listSubmissionsCalls++ }
      }
    val trackingClient =
      CollectOneGrpcClient(trackingSurveyService, seed, seed, trackingDataService)
    val mobileDataSource = GrpcSyncDataSource(trackingClient, downloadedSurveysOnly = true)
    val mobileCoordinator =
      SyncCoordinator(
        store = store,
        syncDataSource = mobileDataSource,
        drainer = OutboxDrainer(store, trackingClient),
        connectivity = connectivity,
        scope = scope,
      )
    connectivity.setOnline(true)
    runNow {
      mobileDataSource.pullInitialSync(store, defaultActiveSurveyId = "", initialSyncVersion = 1)
    }
    val downloadedId = runNow { store.transaction { syncState().downloadedSurveyIds.first() } }
    val storedVersion = runNow {
      store.transaction { surveyBase(downloadedId)?.let(Rebaser::recordVersionOf) ?: 1L }
    }

    batchOverviewCalls = 0
    getSurveyCalls = 0
    listEntitiesCalls = 0
    listSubmissionsCalls = 0

    // Definition tickle with current record_version: skipped without RPCs.
    runNow {
      mobileCoordinator.syncScopedNow(
        surveyId = downloadedId,
        scope = SurveySyncScope.DEFINITION,
        minRecordVersion = storedVersion,
      )
    }
    assertEquals(0, batchOverviewCalls)
    assertEquals(0, listEntitiesCalls)
    assertEquals(0, listSubmissionsCalls)

    // Definition tickle with higher record_version: calls BatchGetSurveyOverviews only (no
    // ListEntities / ListSubmissions).
    runNow {
      mobileCoordinator.syncScopedNow(
        surveyId = downloadedId,
        scope = SurveySyncScope.DEFINITION,
        minRecordVersion = storedVersion + 1,
      )
    }
    assertEquals(1, batchOverviewCalls)
    assertEquals(0, listEntitiesCalls)
    assertEquals(0, listSubmissionsCalls)

    // Entities tickle: calls ListEntities only (no BatchGetSurveyOverviews / GetSurvey /
    // ListSubmissions).
    batchOverviewCalls = 0
    runNow {
      mobileCoordinator.syncScopedNow(
        surveyId = downloadedId,
        scope = SurveySyncScope.ENTITIES,
      )
    }
    assertEquals(0, batchOverviewCalls)
    assertEquals(0, getSurveyCalls)
    assertEquals(1, listEntitiesCalls)
    assertEquals(0, listSubmissionsCalls)
    scope.cancel()
  }

  /** Survey IDs of the `ListEntities` and `ListSubmissions` calls, in order. */
  private val listEntitiesSurveyIds = mutableListOf<String>()
  private val listSubmissionsSurveyIds = mutableListOf<String>()

  private val trackingDataSource =
    GrpcSyncDataSource(
      CollectOneGrpcClient(
        seed,
        seed,
        seed,
        object : DataServiceServer by seed {
          override suspend fun ListEntities(request: ListEntitiesRequest) =
            seed.ListEntities(request).also { listEntitiesSurveyIds += request.survey_id }

          override suspend fun ListSubmissions(request: ListSubmissionsRequest) =
            seed.ListSubmissions(request).also { listSubmissionsSurveyIds += request.survey_id }
        },
      )
    )

  private val trackingCoordinator =
    SyncCoordinator(
      store = store,
      syncDataSource = trackingDataSource,
      drainer = OutboxDrainer(store, client),
      connectivity = connectivity,
      scope = scope,
    )

  private fun seedTrackingStore(): List<String> {
    runNow {
      trackingDataSource.pullInitialSync(store, defaultActiveSurveyId = "", initialSyncVersion = 1)
    }
    listEntitiesSurveyIds.clear()
    listSubmissionsSurveyIds.clear()
    return runNow { store.transaction { surveys().map { it.id } } }
  }

  @Test
  fun comingOnlineRightAfterSeed_skipsTheRedundantPull() {
    seedTrackingStore()
    trackingCoordinator.start()

    connectivity.setOnline(true)
    trackingCoordinator.setForeground(true)

    assertEquals(emptyList(), listEntitiesSurveyIds)
    assertEquals(emptyList(), listSubmissionsSurveyIds)
    trackingCoordinator.stop()
    scope.cancel()
  }

  @Test
  fun syncNow_pullsEvenRightAfterSeed() {
    val surveyIds = seedTrackingStore()
    connectivity.setOnline(true)

    runNow { trackingCoordinator.syncNow() }

    assertEquals(surveyIds.toSet(), listEntitiesSurveyIds.toSet())
    assertEquals(surveyIds.toSet(), listSubmissionsSurveyIds.toSet())
    scope.cancel()
  }

  @Test
  fun focusingSurveyInCollaborativeView_pullsOnlyThatSurveysData() {
    val surveyIds = seedTrackingStore()
    assertTrue(surveyIds.size > 1)
    val focused = surveyIds.last()
    trackingCoordinator.start()
    connectivity.setOnline(true)
    trackingCoordinator.setCollaborativeView(true)

    trackingCoordinator.setFocusedSurvey(focused)

    assertEquals(listOf(focused), listEntitiesSurveyIds)
    assertEquals(listOf(focused), listSubmissionsSurveyIds)

    // Focusing the same survey again doesn't pull again.
    trackingCoordinator.setFocusedSurvey(focused)
    assertEquals(listOf(focused), listEntitiesSurveyIds)
    trackingCoordinator.stop()
    scope.cancel()
  }

  @Test
  fun focusingSurveyOutsideCollaborativeView_doesNotPull() {
    val surveyIds = seedTrackingStore()
    trackingCoordinator.start()
    connectivity.setOnline(true)

    trackingCoordinator.setFocusedSurvey(surveyIds.first())

    assertEquals(emptyList(), listEntitiesSurveyIds)
    trackingCoordinator.stop()
    scope.cancel()
  }

  @Test
  fun topicSubscriptionManager_subscribesAndUnsubscribesDownloadedSurveys() {
    val subscribedTopics = mutableSetOf<String>()
    val fakePushClient =
      object : PushSubscriptionClient {
        override val isAvailable: Boolean = true

        override suspend fun subscribe(topic: String) {
          subscribedTopics += topic
        }

        override suspend fun unsubscribe(topic: String) {
          subscribedTopics -= topic
        }
      }
    val mobileDataSource = GrpcSyncDataSource(client, downloadedSurveysOnly = true)
    runNow {
      mobileDataSource.pullInitialSync(store, defaultActiveSurveyId = "", initialSyncVersion = 1)
    }
    val downloadedIds = runNow { store.transaction { syncState().downloadedSurveyIds } }
    assertTrue(downloadedIds.isNotEmpty())

    val manager =
      SurveyTopicSubscriptionManager(
        store = store,
        pushClient = fakePushClient,
        coordinator = coordinator,
        scope = scope,
      )
    manager.start()

    for (sid in downloadedIds) {
      assertTrue(surveyDefTopic(sid) in subscribedTopics)
      assertTrue(surveyEntitiesTopic(sid) in subscribedTopics)
    }

    val removedId = downloadedIds.first()
    runNow {
      store.transaction { updateSurvey(removedId) { it.copy(isDownloaded = false) } }
    }
    assertFalse(surveyDefTopic(removedId) in subscribedTopics)
    assertFalse(surveyEntitiesTopic(removedId) in subscribedTopics)
    manager.stop()
    scope.cancel()
  }
}
