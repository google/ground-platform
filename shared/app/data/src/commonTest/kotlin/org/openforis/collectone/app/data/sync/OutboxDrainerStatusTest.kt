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

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.client.grpc.GrpcWebException
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.remote.SeedUserDataService
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.DataServiceServer
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.GetAppliedMutationsRequest
import org.openforis.collectone.proto.data.GetAppliedMutationsResponse
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.MutateDataResponse

/**
 * What the first failed send does for every gRPC status code, by number: reject the mutation, ask
 * for a pull, or retry with backoff. The numbers are written out here on purpose, so that a change
 * to the status sets in [OutboxDrainer] has to change this table too.
 */
class OutboxDrainerStatusTest {
  private enum class Outcome {
    REJECT,
    PULL_AND_RETRY,
    RETRY,
  }

  private val expected =
    mapOf(
      1 to Outcome.RETRY, // CANCELLED
      2 to Outcome.RETRY, // UNKNOWN
      3 to Outcome.REJECT, // INVALID_ARGUMENT
      4 to Outcome.RETRY, // DEADLINE_EXCEEDED
      5 to Outcome.REJECT, // NOT_FOUND
      6 to Outcome.REJECT, // ALREADY_EXISTS
      7 to Outcome.REJECT, // PERMISSION_DENIED
      8 to Outcome.REJECT, // RESOURCE_EXHAUSTED
      9 to Outcome.PULL_AND_RETRY, // FAILED_PRECONDITION
      10 to Outcome.PULL_AND_RETRY, // ABORTED
      11 to Outcome.RETRY, // OUT_OF_RANGE
      12 to Outcome.REJECT, // UNIMPLEMENTED
      13 to Outcome.RETRY, // INTERNAL
      14 to Outcome.RETRY, // UNAVAILABLE
      15 to Outcome.RETRY, // DATA_LOSS
      16 to Outcome.RETRY, // UNAUTHENTICATED
    )

  private fun outcomeOfFirstFailure(status: Int): Outcome {
    val store = InMemoryLocalStore()
    val seed = SeedUserDataService()
    val dataService =
      object : DataServiceServer by seed {
        override suspend fun MutateData(request: MutateDataRequest): MutateDataResponse =
          throw GrpcWebException(status, "/MutateData", "status $status")

        override suspend fun GetAppliedMutations(
          request: GetAppliedMutationsRequest
        ): GetAppliedMutationsResponse = GetAppliedMutationsResponse()
      }
    val drainer = OutboxDrainer(store, CollectOneGrpcClient(seed, seed, seed, dataService))
    runNow {
      store.transaction {
        OutboxRecorder()
          .record(
            this,
            MutationTarget.Data("s1"),
            Rebaser.entityKey("e1"),
            MutationPayload.Data(
              DataMutation(
                entity_mutation =
                  EntityMutation(entity_id = "e1", upsert = EntityRecord(label = "A"))
              )
            ),
          )
      }
    }

    val result = runNow { drainer.drain() }

    val state = runNow { store.transaction { outbox() } }.single().state
    return when {
      state == OutboxState.REJECTED && result.rejected == 1 && !result.needsPull -> Outcome.REJECT
      state == OutboxState.RETRYING && result.needsPull -> Outcome.PULL_AND_RETRY
      state == OutboxState.RETRYING -> Outcome.RETRY
      else -> error("Unexpected outcome for status $status: $state, $result")
    }
  }

  @Test
  fun firstFailedSend_rejectsPullsOrRetries_byStatus() {
    assertEquals(expected, expected.keys.associateWith(::outcomeOfFirstFailure))
  }

  @Test
  fun statusSets_holdTheDocumentedCodes() {
    assertEquals(setOf(3, 5, 6, 7, 8, 12), OutboxDrainer.PERMANENT_STATUSES)
    assertEquals(setOf(9, 10), OutboxDrainer.STALE_BASE_STATUSES)
  }
}
