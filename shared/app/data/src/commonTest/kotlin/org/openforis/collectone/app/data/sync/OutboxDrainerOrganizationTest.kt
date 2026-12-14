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
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.remote.SeedUserDataService
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateOrganizationResponse
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationServiceServer

/**
 * Organization edits drain through `MutateOrganization` with the client's identity, and the record
 * the server returns becomes the new base.
 */
class OutboxDrainerOrganizationTest {
  private val store = InMemoryLocalStore()
  private val seed = SeedUserDataService()
  private val organizationRequests = mutableListOf<MutateOrganizationRequest>()

  private val organizationService =
    object : OrganizationServiceServer by seed {
      override suspend fun MutateOrganization(request: MutateOrganizationRequest) =
        MutateOrganizationResponse(
            organization =
              Organization(organization_id = request.organization_id, name = "Server", version = 7L)
          )
          .also { organizationRequests += request }
    }

  private val drainer = OutboxDrainer(store, CollectOneGrpcClient(seed, organizationService, seed))

  private fun record(target: MutationTarget, key: String, payload: MutationPayload) = runNow {
    store.transaction {
      updateSyncState { it.copy(clientId = "client-1") }
      OutboxRecorder().record(this, target, key, payload)
    }
  }

  @Test
  fun organizationEdit_isSentWithItsIdentityAndTheResponseBecomesTheBase() {
    record(
      MutationTarget.Organization("org"),
      Rebaser.organizationKey("org"),
      MutationPayload.Organization(OrganizationMutation(upsert = Organization(name = "Local"))),
    )

    val result = runNow { drainer.drain() }

    assertEquals(1, result.sent)
    val sent = organizationRequests.single().mutations.single()
    assertEquals("client-1", sent.client_id)
    assertEquals(Organization(name = "Local"), sent.upsert)
    runNow {
      store.transaction {
        assertEquals(emptyList(), outbox())
        assertEquals(7L, organizationBase("org")?.version)
      }
    }
  }
}
