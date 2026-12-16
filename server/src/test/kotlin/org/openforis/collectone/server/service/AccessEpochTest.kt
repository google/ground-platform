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

import io.grpc.Status
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.GetSurveyAclRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement

/**
 * Caller registration, invite binding, and access epochs
 * (`docs/technical/backend/spanner-schema.md`, "Authentication" and "Access Changes"), on the
 * bundled sample seed.
 */
open class AccessEpochTest {
  /** A backend loaded with the bundled sample seed; overridden to test other stores. */
  protected open fun newBackend(): CollectOneBackend = sampleBackend()

  private val backend by lazy { newBackend() }

  /** Runs [block] as [caller], registering it first as the server does before each RPC. */
  private suspend fun <T> asCaller(caller: Caller, block: suspend () -> T): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  private suspend fun aclEntry(email: String): AclEntry? =
    backend.GetSurveyAcl(GetSurveyAclRequest(survey_id = KENYA)).acl?.entries?.firstOrNull {
      it.email == email
    }

  @Test
  fun verifiedSignIn_bindsPendingSurveyInvites() = devTest {
    asCaller(caller("uid-collector-two", COLLECTOR_TWO)) {}

    assertEquals("uid-collector-two", aclEntry(COLLECTOR_TWO)?.user_id)
  }

  @Test
  fun unverifiedSignIn_doesNotBindInvites() = devTest {
    asCaller(caller("uid-collector-two", COLLECTOR_TWO, verified = false)) {}

    assertEquals("", aclEntry(COLLECTOR_TWO)?.user_id)
  }

  @Test
  fun aclChanges_invalidateOnlyTheAffectedUsersOverviewTokens() = runTest {
    val collector = caller("uid-collector-one", COLLECTOR_ONE)
    val fieldLead = caller("uid-field-lead", FIELD_LEAD)
    val collectorToken =
      asCaller(collector) { backend.ListSurveyOverviews(ListSurveyOverviewsRequest()) }
        .next_sync_token
    val fieldLeadToken =
      asCaller(fieldLead) { backend.ListSurveyOverviews(ListSurveyOverviewsRequest()) }
        .next_sync_token

    asCaller(Authenticator.DEFAULT_DEV_CALLER) {
      val acl = backend.GetSurveyAcl(GetSurveyAclRequest(survey_id = KENYA)).acl!!
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              SurveyMutation(
                acl_upsert = acl.copy(entries = acl.entries.filterNot { it.email == COLLECTOR_ONE })
              )
            ),
        )
      )
    }

    val error =
      assertFailsWith<StatusException> {
        asCaller(collector) {
          backend.ListSurveyOverviews(ListSurveyOverviewsRequest(sync_token = collectorToken))
        }
      }
    assertEquals(Status.Code.FAILED_PRECONDITION, error.status.code)
    asCaller(fieldLead) {
      backend.ListSurveyOverviews(ListSurveyOverviewsRequest(sync_token = fieldLeadToken))
    }
  }

  @Test
  fun addingAnEntryForAKnownUser_bindsIt_andInvalidatesTheirTokens() = devTest {
    val ana = caller("uid-ana", "ana@example.org")
    val token =
      asCaller(ana) { backend.ListSurveyOverviews(ListSurveyOverviewsRequest()) }.next_sync_token

    asCaller(Authenticator.DEFAULT_DEV_CALLER) {
      val acl = backend.GetSurveyAcl(GetSurveyAclRequest(survey_id = KENYA)).acl!!
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              SurveyMutation(
                acl_upsert =
                  acl.copy(
                    entries =
                      acl.entries +
                        AclEntry(email = "Ana@Example.org", role = Role.ROLE_DATA_COLLECTOR)
                  )
              )
            ),
        )
      )
    }

    assertEquals("uid-ana", aclEntry("Ana@Example.org")?.user_id)
    val error =
      assertFailsWith<StatusException> {
        asCaller(ana) {
          backend.ListSurveyOverviews(ListSurveyOverviewsRequest(sync_token = token))
        }
      }
    assertEquals(Status.Code.FAILED_PRECONDITION, error.status.code)
  }

  @Test
  fun switchingCallers_invalidatesPreviousCallersSyncTokens() = runTest {
    val defaultToken =
      asCaller(Authenticator.DEFAULT_DEV_CALLER) {
          backend.ListSurveyOverviews(ListSurveyOverviewsRequest())
        }
        .next_sync_token
    val collector = caller("uid-ima-user", "ima.user@example.org")

    val error =
      assertFailsWith<StatusException> {
        asCaller(collector) {
          backend.ListSurveyOverviews(ListSurveyOverviewsRequest(sync_token = defaultToken))
        }
      }
    assertEquals(Status.Code.FAILED_PRECONDITION, error.status.code)
  }

  private fun caller(userId: String, email: String, verified: Boolean = true) =
    Caller(userId = userId, email = email, emailVerified = verified)

  companion object {
    const val KENYA = "00000033-6b50-51cd-ac94-baea2ea06d65"
    const val COLLECTOR_ONE = "collector.one@example.org"
    const val COLLECTOR_TWO = "collector.two@example.org"
    const val FIELD_LEAD = "field.lead@example.org"
  }
}
