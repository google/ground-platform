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

import com.squareup.wire.Instant
import io.grpc.Status
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.openforis.collectone.proto.data.GetEntityRequest
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.server.app.loadSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.auth.currentCaller
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.service.AuthorizationTest.Companion.ADMIN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.PUBLIC
import org.openforis.collectone.server.service.AuthorizationTest.Companion.entityCreationMutation

/**
 * Without a caller there is no access: [Access] grants a null caller nothing, and every RPC handler
 * refuses to run without one. The server's own work (the Trash purge, the seed backfill, and caller
 * registration) reads and writes the store directly and needs no caller. Links that can't carry
 * credentials (the KML export and balloon status) are the one read a request without a caller gets,
 * and only for surveys readable without signing in.
 */
class NoCallerAccessTest {
  private val backend = sampleBackend()

  private suspend fun assertUnauthenticated(block: suspend () -> Unit) {
    val error = assertFailsWith<StatusException> { block() }
    assertEquals(Status.Code.UNAUTHENTICATED, error.status.code)
  }

  /** Runs [block] both outside an RPC and in an RPC whose binding authenticated nobody. */
  private suspend fun assertRefusedWithoutACaller(block: suspend () -> Unit) {
    assertUnauthenticated(block)
    assertUnauthenticated { withContext(CallerElement(null)) { block() } }
  }

  @Test
  fun aNullCaller_isNotAnAdministrator_andHasNoSurveyRole() = runTest {
    InMemoryDataStore(loadSeed(null)).read { r ->
      val access = Access(r, null)

      assertFalse(access.isAdmin)
      assertFalse(access.accessCaller.isAdmin)
      assertFalse(access.accessCaller.emailVerified)
      assertEquals("", access.userId)
      // Public sharing grants every caller a role; it does not apply without a caller.
      assertEquals(SurveyRole.NONE, access.surveyRole(PUBLIC))
      assertEquals(SurveyRole.NONE, access.surveyRole(KENYA))
      assertFalse(access.isCaller("", ""))
      assertEquals(emptyList(), r.listCandidates(access, null))
      assertFailsWith<StatusException> { access.requireSurvey(PUBLIC, SurveyRole.VIEWER) }
    }
  }

  @Test
  fun theSameChecks_grantAnAdministratorEverything() = runTest {
    InMemoryDataStore(loadSeed(null)).read { r ->
      val access = Access(r, ADMIN)

      assertTrue(access.isAdmin)
      assertEquals(SurveyRole.OWNER, access.surveyRole(KENYA))
    }
  }

  @Test
  fun currentCaller_withoutACaller_failsWithUnauthenticated() = runTest {
    assertRefusedWithoutACaller { currentCaller() }

    assertEquals(ADMIN, withContext(CallerElement(ADMIN)) { currentCaller() })
  }

  @Test
  fun surveyRpcs_refuseACallWithoutACaller() = runTest {
    assertRefusedWithoutACaller { backend.ListSurveyOverviews(ListSurveyOverviewsRequest()) }
    assertRefusedWithoutACaller { backend.GetSurvey(GetSurveyRequest(survey_id = PUBLIC)) }
    assertRefusedWithoutACaller { backend.GetSurvey(GetSurveyRequest(survey_id = KENYA)) }
    assertRefusedWithoutACaller { backend.MutateSurvey(MutateSurveyRequest(survey_id = KENYA)) }
  }

  @Test
  fun dataRpcs_refuseACallWithoutACaller() = runTest {
    assertRefusedWithoutACaller { backend.ListEntities(ListEntitiesRequest(survey_id = PUBLIC)) }
    assertRefusedWithoutACaller {
      backend.ListSubmissions(ListSubmissionsRequest(survey_id = PUBLIC))
    }
    assertRefusedWithoutACaller {
      backend.GetEntity(GetEntityRequest(survey_id = KENYA, entity_id = testId("none")))
    }
    assertRefusedWithoutACaller {
      backend.MutateData(MutateDataRequest(KENYA, listOf(entityCreationMutation("no-caller"))))
    }
  }

  @Test
  fun theServersOwnWork_needsNoCaller() = runTest {
    val seed = loadSeed(null)

    // None of these reads the caller: they aren't RPCs, and nothing can reach them through one.
    assertEquals(emptyList(), backend.purgeTrashedSurveys(Instant.ofEpochSecond(0, 0)))
    backend.backfillSeedSurveyAreas(seed)
    backend.registerCaller(
      Caller(userId = "uid-new", email = "new@example.org", emailVerified = true)
    )
    assertFalse(backend.isStoredAdministrator(Caller("uid-new", "new@example.org", true)))
    assertFalse(backend.isStoredAdministrator(ADMIN))
    backend.reset()
  }
}
