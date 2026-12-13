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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.openforis.collectone.core.impact.ALL_USERS_ORGANIZATION_ID
import org.openforis.collectone.proto.data.AcquirePlotLockRequest
import org.openforis.collectone.proto.data.GetEntityRequest
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.library.GetLibraryRequest
import org.openforis.collectone.proto.library.ListLibrariesRequest
import org.openforis.collectone.proto.library.MutateLibraryRequest
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.JoinOrganizationRequest
import org.openforis.collectone.proto.survey.ListOrganizationsRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.SearchOrganizationsRequest
import org.openforis.collectone.server.app.loadSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.auth.currentCaller
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.service.AuthorizationTest.Companion.ADMIN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA_FOREST_SERVICE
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
  fun aNullCaller_isNotAnAdministrator_andHasNoRoleMembershipOrLibrary() = runTest {
    InMemoryDataStore(loadSeed(null)).read { r ->
      val access = Access(r, null)

      assertFalse(access.isAdmin)
      assertFalse(access.accessCaller.isAdmin)
      assertFalse(access.accessCaller.emailVerified)
      assertEquals("", access.userId)
      // Public sharing grants every caller a role, and the shared library is open to every caller:
      // neither applies without a caller.
      assertEquals(SurveyRole.NONE, access.surveyRole(PUBLIC))
      assertEquals(SurveyRole.NONE, access.surveyRole(KENYA))
      assertFalse(access.readsLibrary(ALL_USERS_ORGANIZATION_ID))
      assertFalse(access.readsLibrary(""))
      assertFalse(access.readsLibrary(KENYA_FOREST_SERVICE))
      val organization = assertNotNull(r.organization(KENYA_FOREST_SERVICE))
      assertFalse(access.belongsTo(organization))
      assertFalse(access.manages(organization))
      assertFalse(access.isActiveMember(KENYA_FOREST_SERVICE))
      assertNull(access.membership(organization))
      assertEquals(emptyList(), access.viewOf(organization).members)
      assertFalse(access.isCaller("", ""))
      assertEquals(emptyList(), r.listCandidates(access, null))
      assertEquals(emptyList(), r.organizationCandidates(access, null))
      assertFailsWith<StatusException> { access.requireSurvey(PUBLIC, SurveyRole.VIEWER) }
    }
  }

  @Test
  fun theSameChecks_grantAnAdministratorEverything() = runTest {
    InMemoryDataStore(loadSeed(null)).read { r ->
      val access = Access(r, ADMIN)

      assertTrue(access.isAdmin)
      assertEquals(SurveyRole.OWNER, access.surveyRole(KENYA))
      assertTrue(access.readsLibrary(KENYA_FOREST_SERVICE))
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
  fun organizationRpcs_refuseACallWithoutACaller() = runTest {
    assertRefusedWithoutACaller {
      backend.GetOrganization(GetOrganizationRequest(organization_id = KENYA_FOREST_SERVICE))
    }
    assertRefusedWithoutACaller { backend.ListOrganizations(ListOrganizationsRequest()) }
    assertRefusedWithoutACaller { backend.SearchOrganizations(SearchOrganizationsRequest()) }
    assertRefusedWithoutACaller {
      backend.MutateOrganization(MutateOrganizationRequest(organization_id = KENYA_FOREST_SERVICE))
    }
    // The request's user and email name the joiner only for the development fallback caller.
    assertRefusedWithoutACaller {
      backend.JoinOrganization(
        JoinOrganizationRequest(
          organization_id = KENYA_FOREST_SERVICE,
          user_id = "uid-nobody",
          email = "nobody@example.org",
        )
      )
    }
  }

  @Test
  fun libraryRpcs_refuseACallWithoutACaller() = runTest {
    assertRefusedWithoutACaller {
      backend.GetLibrary(GetLibraryRequest(organization_id = ALL_USERS_ORGANIZATION_ID))
    }
    assertRefusedWithoutACaller { backend.ListLibraries(ListLibrariesRequest()) }
    assertRefusedWithoutACaller {
      backend.MutateLibrary(MutateLibraryRequest(organization_id = KENYA_FOREST_SERVICE))
    }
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
    assertRefusedWithoutACaller {
      backend.AcquirePlotLock(
        AcquirePlotLockRequest(
          survey_id = KENYA,
          entity_id = testId("none"),
          user_id = "uid-maya-lin",
        )
      )
    }
  }

  @Test
  fun linksThatCannotCarryCredentials_serveOnlySurveysReadableWithoutSignIn() = runTest {
    InMemoryDataStore(loadSeed(null)).read { r ->
      val access = Access(r, null)
      assertEquals(SurveyRole.VIEWER, access.linkReadRole(r.survey(PUBLIC), r.acl(PUBLIC)))
      assertEquals(SurveyRole.NONE, access.linkReadRole(r.survey(KENYA), r.acl(KENYA)))
      assertEquals(SurveyRole.NONE, access.linkReadRole(null, null))
    }

    assertTrue(backend.exportSurveyKml(PUBLIC, caller = null).content.isNotEmpty())
    assertNull(backend.readEntityForBalloon(PUBLIC, testId("none"), caller = null))
    for (refused in
      listOf<suspend () -> Unit>(
        { backend.exportSurveyKml(KENYA, caller = null) },
        { backend.exportSurveyNetworkLinkKml(KENYA, caller = null, targetKmlUrl = "") },
        { backend.readEntityForBalloon(KENYA, testId("none"), caller = null) },
      )) {
      val error = assertFailsWith<StatusException> { refused() }
      assertEquals(Status.Code.NOT_FOUND, error.status.code)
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
    assertTrue(backend.isStoredAdministrator(ADMIN))
    backend.reset()
  }
}
