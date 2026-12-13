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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Tag
import org.openforis.collectone.proto.data.GetAppliedMutationsRequest
import org.openforis.collectone.proto.data.ListPlacesRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.library.LibraryMutation
import org.openforis.collectone.proto.library.MutateLibraryRequest
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.library.OrganizationLibrarySettings
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.sync.ScopeCursor
import org.openforis.collectone.proto.sync.SyncChangesRequest
import org.openforis.collectone.proto.sync.SyncScope
import org.openforis.collectone.server.app.loadSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.data.SpannerTestDatabase
import org.openforis.collectone.server.service.AuthorizationTest.Companion.ADMIN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.COLLECTOR
import org.openforis.collectone.server.service.AuthorizationTest.Companion.FIELD_LEAD
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA_FOREST_SERVICE
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.caller
import org.openforis.collectone.server.service.AuthorizationTest.Companion.entityCreationMutation

/**
 * Access to the `DataService` RPCs that aren't scoped to one survey by their request
 * (`GetAppliedMutations`, `ListPlaces`), and `SyncChanges` applying its `List*` RPCs' checks.
 */
open class AppliedMutationAccessTest {
  /** A backend loaded with the bundled sample seed; overridden to test other stores. */
  protected open fun newBackend(): CollectOneBackend = sampleBackend()

  private val backend by lazy { newBackend() }

  private suspend fun <T> asCaller(caller: Caller, block: suspend () -> T): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  private suspend fun appliedScopes(caller: Caller, scopes: List<String> = emptyList()) =
    asCaller(caller) {
        backend.GetAppliedMutations(GetAppliedMutationsRequest(client_id = CLIENT, scopes = scopes))
      }
      .watermarks
      .associate { it.scope to it.client_seq }

  /** Applies one mutation of [CLIENT] in each of the four mutation scopes. */
  private suspend fun mutateEveryScope() {
    asCaller(ADMIN) {
      backend.MutateData(
        MutateDataRequest(
          KENYA,
          listOf(entityCreationMutation("e-1").copy(client_id = CLIENT, client_seq = 1L)),
        )
      )
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = KENYA,
          working_copy = true,
          mutations =
            listOf(
              SurveyMutation(
                mutation_id = "s-2",
                client_id = CLIENT,
                client_seq = 2L,
                upsert = SurveyDef(title = "Draft"),
              )
            ),
        )
      )
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = KENYA_FOREST_SERVICE,
          mutations =
            listOf(
              OrganizationMutation(
                mutation_id = "o-3",
                client_id = CLIENT,
                client_seq = 3L,
                upsert = Organization(description = "D"),
              )
            ),
        )
      )
      backend.MutateLibrary(
        MutateLibraryRequest(
          organization_id = KENYA_FOREST_SERVICE,
          mutations =
            listOf(
              LibraryMutation(
                mutation_id = "l-4",
                client_id = CLIENT,
                client_seq = 4L,
                upsert =
                  OrganizationLibraryRecord(
                    settings = OrganizationLibrarySettings(organization_id = KENYA_FOREST_SERVICE)
                  ),
              )
            ),
        )
      )
    }
  }

  @Test
  fun appliedMutations_areReportedOnlyInScopesTheCallerMayMutate() = runTest {
    mutateEveryScope()
    val data = "surveys/$KENYA/data"
    val survey = "surveys/$KENYA"
    val organization = "organizations/$KENYA_FOREST_SERVICE"
    val library = "libraries/$KENYA_FOREST_SERVICE"
    val all = mapOf(data to 1L, survey to 2L, organization to 3L, library to 4L)

    assertEquals(all, appliedScopes(ADMIN))
    assertEquals(all, appliedScopes(ORGANIZATION_MANAGER))
    assertEquals(mapOf(data to 1L, survey to 2L), appliedScopes(FIELD_LEAD))
    assertEquals(mapOf(data to 1L), appliedScopes(COLLECTOR))
    assertEquals(emptyMap(), appliedScopes(OUTSIDER))
  }

  @Test
  fun appliedMutations_inARequestedScopeTheCallerCannotMutate_areLeftOut() = runTest {
    mutateEveryScope()

    assertEquals(
      emptyMap(),
      appliedScopes(OUTSIDER, listOf("surveys/$KENYA/data", "surveys/$KENYA")),
    )
    assertEquals(
      emptyMap(),
      appliedScopes(COLLECTOR, listOf("surveys/$KENYA", "libraries/$KENYA_FOREST_SERVICE")),
    )
  }

  @Test
  fun unrecognizedScopes_areOpenOnlyToAdministrators() = runTest {
    val store = InMemoryDataStore(loadSeed(null))
    val scopes = listOf("", "surveys", "surveys/", "surveys/$KENYA/other", "plots/$KENYA")

    store.read { r ->
      for (scope in scopes) {
        assertFalse(Access(r, FIELD_LEAD).sendsMutationsIn(r, scope), scope)
        assertTrue(Access(r, ADMIN).sendsMutationsIn(r, scope), scope)
      }
    }
  }

  @Test
  fun places_areTheSameForEveryCaller() = runTest {
    val forAdmin = asCaller(ADMIN) { backend.ListPlaces(ListPlacesRequest()) }.places
    val forOutsider = asCaller(OUTSIDER) { backend.ListPlaces(ListPlacesRequest()) }.places

    assertTrue(forAdmin.isNotEmpty())
    assertEquals(forAdmin, forOutsider)
  }

  @Test
  fun syncChanges_appliesTheListRpcsAccessChecks() = runTest {
    val cursors =
      listOf(
        ScopeCursor(scope = SyncScope(survey_entities = KENYA)),
        ScopeCursor(scope = SyncScope(survey_submissions = KENYA)),
      )

    val forOutsider =
      asCaller(OUTSIDER) { backend.SyncChanges(SyncChangesRequest(cursors = cursors)) }
    val forCollector =
      asCaller(COLLECTOR) { backend.SyncChanges(SyncChangesRequest(cursors = cursors)) }

    for (scope in forOutsider.scopes) {
      assertEquals(Status.Code.PERMISSION_DENIED.value(), scope.error_code)
      assertEquals(null, scope.records)
    }
    assertTrue(forCollector.scopes.all { it.error_code == 0 })
    assertTrue(forCollector.scopes[0].records?.entities.orEmpty().isNotEmpty())
    assertTrue(forCollector.scopes[1].records?.submissions.orEmpty().isNotEmpty())
  }

  private companion object {
    const val CLIENT = "client-under-test"

    /** A manager of [KENYA_FOREST_SERVICE] and the owner of [KENYA]. */
    val ORGANIZATION_MANAGER = caller("uid-organizer", "organizer@example.org")
  }
}

@Tag(SPANNER_TAG)
class SpannerAppliedMutationAccessTest : AppliedMutationAccessTest() {
  override fun newBackend() = SpannerTestDatabase.sampleBackend()
}
