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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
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

/** A drain cancelled while a send is waiting for the server (for example, the engine stopping). */
class OutboxDrainerCancellationTest {
  private val store = InMemoryLocalStore()
  private val seed = SeedUserDataService()
  private val sendStarted = CompletableDeferred<Unit>()

  /** A service whose `MutateData` suspends until the caller is cancelled, like a slow network. */
  private val dataService =
    object : DataServiceServer by seed {
      override suspend fun MutateData(request: MutateDataRequest): MutateDataResponse {
        sendStarted.complete(Unit)
        return CompletableDeferred<MutateDataResponse>().await()
      }

      override suspend fun GetAppliedMutations(
        request: GetAppliedMutationsRequest
      ): GetAppliedMutationsResponse = GetAppliedMutationsResponse()
    }

  private val drainer = OutboxDrainer(store, CollectOneGrpcClient(seed, seed, seed, dataService))

  private fun outbox() = runNow { store.transaction { outbox() } }

  @Test
  fun drainCancelledMidSend_returnsTheBatchToQueued() {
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
    val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
    val drain = scope.launch { drainer.drain() }
    assertTrue(sendStarted.isCompleted)
    assertEquals(OutboxState.IN_FLIGHT, outbox().single().state)

    scope.cancel()

    assertTrue(drain.isCancelled)
    assertTrue(drain.isCompleted)
    val pending = outbox().single()
    assertEquals(OutboxState.QUEUED, pending.state)
    assertNull(pending.lastError)
    assertNull(pending.notBefore)
  }
}
