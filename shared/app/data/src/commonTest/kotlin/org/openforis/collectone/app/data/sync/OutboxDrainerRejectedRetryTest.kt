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

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.client.grpc.GrpcWebException
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.remote.GrpcSyncDataSource
import org.openforis.collectone.app.data.datasource.remote.SeedUserDataService
import org.openforis.collectone.app.data.repository.OutboxSyncRepositoryImpl
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.proto.data.AppliedMutationWatermark
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.DataMutationResult
import org.openforis.collectone.proto.data.DataServiceServer
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.GetAppliedMutationsRequest
import org.openforis.collectone.proto.data.GetAppliedMutationsResponse
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.MutateDataResponse
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord

/**
 * Second chances for rejected mutations, against a service that, like the real one, applies a batch
 * as a whole and skips mutations at or below the client's watermark as replays. Each
 * [OutboxDrainer] stands for one launch of an app build.
 */
class OutboxDrainerRejectedRetryTest {
  private val store = InMemoryLocalStore()
  private val recorder = OutboxRecorder()
  private val seed = SeedUserDataService()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

  /** Labels the service refuses, standing for a request only some app builds get right. */
  private val refusedLabels = mutableSetOf<String>()
  private var refusalStatus = INVALID_ARGUMENT
  private var watermarksFail = false

  /** Every `MutateData` call, refused ones included. */
  private var mutateCalls = 0
  private val accepted = mutableListOf<MutateDataRequest>()
  private var watermark = 0L
  private val serverLabels = mutableMapOf<String, String>()
  private val serverSubmissions = mutableSetOf<String>()
  private var serverRevision = 10L

  private val dataService =
    object : DataServiceServer by seed {
      override suspend fun MutateData(request: MutateDataRequest): MutateDataResponse {
        mutateCalls++
        val fresh = request.mutations.filter { it.client_seq > watermark }
        if (fresh.any { it.entity_mutation?.upsert?.label in refusedLabels }) {
          throw GrpcWebException(refusalStatus, "/MutateData", "refused")
        }
        accepted += request
        for (m in fresh) {
          m.entity_mutation?.let { serverLabels[it.entity_id] = it.upsert?.label.orEmpty() }
          m.submission_mutation?.let { serverSubmissions += it.submission_id }
          watermark = m.client_seq
        }
        return MutateDataResponse(results = request.mutations.map { resultOf(request, it) })
      }

      override suspend fun GetAppliedMutations(
        request: GetAppliedMutationsRequest
      ): GetAppliedMutationsResponse {
        if (watermarksFail) throw GrpcWebException(UNAVAILABLE, "/GetAppliedMutations", "down")
        return GetAppliedMutationsResponse(
          watermarks =
            listOf(AppliedMutationWatermark(scope = DATA_SCOPE, client_seq = watermark)).filter {
              watermark > 0L
            }
        )
      }
    }

  private fun resultOf(request: MutateDataRequest, m: DataMutation): DataMutationResult {
    val entityId = m.entity_mutation?.entity_id
    val submissionId = m.submission_mutation?.submission_id
    return DataMutationResult(
      entity =
        entityId?.let {
          EntityRecord(
            entity_id = it,
            survey_id = request.survey_id,
            label = serverLabels[it].orEmpty(),
            revision = ++serverRevision,
          )
        },
      submission =
        submissionId?.let {
          SubmissionRecord(
            submission_id = it,
            survey_id = request.survey_id,
            revision = ++serverRevision,
          )
        },
    )
  }

  private val client = CollectOneGrpcClient(seed, seed, seed, dataService)

  /** The outbox drainer of one launch of app build [build]. */
  private fun launch(build: String) = OutboxDrainer(store, client, appBuild = build)

  @AfterTest fun tearDown() = scope.cancel()

  private fun editLabel(entityId: String, label: String, baseRevision: Long = 0L) = runNow {
    store.transaction {
      recorder.record(
        this,
        MutationTarget.Data(SURVEY),
        Rebaser.entityKey(entityId),
        MutationPayload.Data(
          DataMutation(
            entity_mutation =
              EntityMutation(entity_id = entityId, upsert = EntityRecord(label = label))
          )
        ),
        baseRevision = baseRevision,
      )
    }
  }

  private fun addSubmission(submissionId: String) = runNow {
    store.transaction {
      recorder.record(
        this,
        MutationTarget.Data(SURVEY),
        Rebaser.submissionKey(submissionId),
        MutationPayload.Data(
          DataMutation(
            submission_mutation =
              SubmissionMutation(submission_id = submissionId, upsert = SubmissionRecord())
          )
        ),
      )
    }
  }

  private fun givenServerEntity(entityId: String, label: String, revision: Long) = runNow {
    serverLabels[entityId] = label
    store.transaction {
      Rebaser(this)
        .acceptData(
          SURVEY,
          listOf(EntityRecord(entity_id = entityId, label = label, revision = revision)),
          emptyList(),
        )
    }
  }

  private fun outbox() = runNow { store.transaction { outbox() } }

  private fun localLabel(entityId: String) = runNow {
    store.transaction { entity(SURVEY, entityId) }
  }
    ?.label

  /** Build 1 records "Plot A" for [entityId] and the service refuses it. */
  private fun givenRejectedByBuild1(entityId: String = "e1", baseRevision: Long = 0L) {
    refusedLabels += "Plot A"
    editLabel(entityId, "Plot A", baseRevision)
    assertEquals(1, runNow { launch("1").drain() }.rejected)
    assertEquals(OutboxState.REJECTED, outbox().single().state)
  }

  /** A later edit of another record is accepted, moving the watermark past the rejected one. */
  private fun givenALaterEditWasAccepted() {
    editLabel("e2", "Plot B")
    assertEquals(1, runNow { launch("1").drain() }.sent)
    assertEquals(2L, watermark)
  }

  @Test
  fun rejectedByAnEarlierBuild_isRetriedByTheNextOne_andUploadedWhenAccepted() {
    givenRejectedByBuild1()
    givenALaterEditWasAccepted()
    refusedLabels.clear()

    val result = runNow { launch("2").drain() }

    assertEquals(1, result.sent)
    assertEquals(emptyList(), outbox())
    assertEquals("Plot A", serverLabels["e1"])
    assertEquals("Plot A", localLabel("e1"))
    // Above the watermark, or the service would have skipped it as a replay.
    assertTrue(accepted.last().mutations.single().client_seq > 2L)
  }

  @Test
  fun refusedAgain_staysRejected_untilTheNextBuild() {
    givenRejectedByBuild1()
    assertEquals(1, mutateCalls)

    val retried = runNow { launch("2").drain() }

    assertEquals(1, retried.rejected)
    assertEquals(2, mutateCalls)
    val rejected = outbox().single()
    assertEquals(OutboxState.REJECTED, rejected.state)
    assertEquals(DomainError.Validation, rejected.lastError)
    assertEquals("2", rejected.rejectedByBuild)

    // The next launches of the same build leave it alone.
    runNow { launch("2").drain() }
    runNow { launch("2").drain() }
    assertEquals(2, mutateCalls)
    assertEquals(OutboxState.REJECTED, outbox().single().state)

    // The next build gets its own single try.
    runNow { launch("3").drain() }
    runNow { launch("3").drain() }
    assertEquals(3, mutateCalls)
    assertEquals("3", outbox().single().rejectedByBuild)
  }

  @Test
  fun withoutANewBuild_aRejectedMutationIsNotRetried() {
    givenRejectedByBuild1()
    refusedLabels.clear()

    val result = runNow { launch("1").drain() }

    assertEquals(0, result.sent)
    assertEquals(1, mutateCalls)
    assertEquals(OutboxState.REJECTED, outbox().single().state)
  }

  @Test
  fun manualRetry_uploadsAMutationTheWatermarkHasPassed() {
    givenRejectedByBuild1()
    givenALaterEditWasAccepted()
    refusedLabels.clear()
    // Offline, so the coordinator leaves the sending to this test's drainer.
    val coordinator =
      SyncCoordinator(
        store = store,
        syncDataSource = GrpcSyncDataSource(client),
        drainer = launch("1"),
        connectivity = ConnectivityRepository(initialIsOnline = false),
        scope = scope,
      )

    val requeued = runNow { OutboxSyncRepositoryImpl(store, coordinator).retryRejected(SURVEY) }
    assertEquals(1, requeued)
    assertEquals(OutboxState.QUEUED, outbox().single().state)

    val result = runNow { launch("1").drain() }

    assertEquals(1, result.sent)
    assertEquals(emptyList(), outbox())
    assertEquals("Plot A", serverLabels["e1"])
  }

  @Test
  fun retriedEdit_isSentBeforeALaterEditOfTheSameRecord() {
    givenServerEntity("e1", "Server", revision = 3L)
    givenRejectedByBuild1(baseRevision = 3L)
    givenALaterEditWasAccepted()
    // Made after the rejection and not sent yet.
    editLabel("e1", "Plot A, corrected", baseRevision = 3L)
    refusedLabels.clear()

    val result = runNow { launch("2").drain() }

    assertEquals(2, result.sent)
    val sent = accepted.flatMap { it.mutations }.filter { it.entity_mutation?.entity_id == "e1" }
    assertEquals(
      listOf("Plot A", "Plot A, corrected"),
      sent.map { it.entity_mutation?.upsert?.label },
    )
    assertTrue(sent[0].client_seq < sent[1].client_seq)
    assertTrue(sent[0].client_seq > 2L)
    assertEquals("Plot A, corrected", serverLabels["e1"])
    assertEquals("Plot A, corrected", localLabel("e1"))
    assertEquals(emptyList(), outbox())
  }

  @Test
  fun editOfARecordTheServerChangedSince_isNotRetriedAutomatically() {
    givenServerEntity("e1", "Server", revision = 3L)
    givenRejectedByBuild1(baseRevision = 3L)
    // A newer edit of the same record is accepted: the server copy moves on.
    editLabel("e1", "Plot A, corrected", baseRevision = 3L)
    assertEquals(1, runNow { launch("1").drain() }.sent)
    refusedLabels.clear()

    val result = runNow { launch("2").drain() }

    assertEquals(0, result.sent)
    assertEquals(2, mutateCalls)
    assertEquals("Plot A, corrected", serverLabels["e1"])
    assertEquals("Plot A, corrected", localLabel("e1"))
    val rejected = outbox().single()
    assertEquals(OutboxState.REJECTED, rejected.state)
    assertEquals("1", rejected.rejectedByBuild)
  }

  @Test
  fun rejectedFeatureAndItsSubmission_goBackTogetherAndInOrder() {
    refusedLabels += "Plot A"
    editLabel("e1", "Plot A")
    addSubmission("sub1")
    assertEquals(2, runNow { launch("1").drain() }.rejected)
    refusedLabels.clear()

    val result = runNow { launch("2").drain() }

    assertEquals(2, result.sent)
    val request = accepted.single()
    assertEquals("e1", request.mutations[0].entity_mutation?.entity_id)
    assertEquals("sub1", request.mutations[1].submission_mutation?.submission_id)
    assertEquals(setOf("sub1"), serverSubmissions)
    assertEquals(emptyList(), outbox())
  }

  @Test
  fun rejectedForMissingPermission_isNotRetriedByANewBuild() {
    refusalStatus = PERMISSION_DENIED
    givenRejectedByBuild1()
    refusedLabels.clear()

    val result = runNow { launch("2").drain() }

    assertEquals(0, result.sent)
    assertEquals(1, mutateCalls)
    val rejected = outbox().single()
    assertEquals(OutboxState.REJECTED, rejected.state)
    assertEquals(DomainError.PermissionDenied, rejected.lastError)
  }

  @Test
  fun aRetryRefusedAgain_doesNotRejectMutationsQueuedBehindIt() {
    givenRejectedByBuild1()
    editLabel("e2", "Plot B")

    val result = runNow { launch("2").drain() }

    assertEquals(1, result.rejected)
    assertEquals(1, result.sent)
    assertEquals("Plot B", serverLabels["e2"])
    val rejected = outbox().single()
    assertEquals(OutboxState.REJECTED, rejected.state)
    assertEquals(Rebaser.entityKey("e1"), rejected.recordKey)
  }

  @Test
  fun whileTheWatermarksAreUnavailable_aRequeuedMutationWaitsInTheQueue() {
    givenRejectedByBuild1()
    givenALaterEditWasAccepted()
    refusedLabels.clear()
    watermarksFail = true

    val blocked = runNow { launch("2").drain() }

    // Sent now, the service would skip it as a replay and the edit would be lost.
    assertEquals(0, blocked.sent)
    assertEquals(2, mutateCalls)
    assertEquals(OutboxState.QUEUED, outbox().single().state)

    watermarksFail = false
    assertEquals(1, runNow { launch("2").drain() }.sent)
    assertEquals("Plot A", serverLabels["e1"])
  }

  private companion object {
    const val SURVEY = "s1"
    const val DATA_SCOPE = "surveys/s1/data"
    const val INVALID_ARGUMENT = 3
    const val PERMISSION_DENIED = 7
    const val UNAVAILABLE = 14
  }
}
