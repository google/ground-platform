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
package org.openforis.collectone.app.data.datasource.remote

import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.openforis.collectone.app.client.grpc.GrpcWebException
import org.openforis.collectone.app.client.grpc.GrpcWebTransport
import org.openforis.collectone.app.data.datasource.local.store.runDirect
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.ListImpactEventsRequest
import org.openforis.collectone.proto.data.ListMutationLogsRequest
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.library.ListLibrariesRequest
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.ListOrganizationsRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.userdata.SurveySeed
import org.openforis.collectone.proto.userdata.UserDataSeed

/**
 * Verifies that [SeedUserDataService] adheres to the `List*` RPC paging, ordering, filtering, delta
 * sync, and token-validation contract declared in `shared/protos/data/data_service.proto`.
 */
class SeedUserDataServiceContractTest {

  private fun organization(
    id: String,
    name: String,
    epochSecond: Long,
    isDeleted: Boolean = false,
  ) =
    Organization(
      organization_id = id,
      name = name,
      is_deleted = isDeleted,
      commit_timestamp = ofEpochSecond(epochSecond, 0L),
    )

  private fun entity(
    id: String,
    surveyId: String = SURVEY_A,
    datasetId: String = "ds-1",
    epochSecond: Long? = null,
    isDeleted: Boolean = false,
  ) =
    EntityRecord(
      entity_id = id,
      survey_id = surveyId,
      dataset_id = datasetId,
      is_deleted = isDeleted,
      commit_timestamp = epochSecond?.let { ofEpochSecond(it, 0L) },
    )

  private fun submission(
    id: String,
    formId: String,
    entityId: String,
    epochSecond: Long,
    isDeleted: Boolean = false,
  ) =
    SubmissionRecord(
      submission_id = id,
      survey_id = SURVEY_A,
      form_id = formId,
      entity_id = entityId,
      is_deleted = isDeleted,
      commit_timestamp = ofEpochSecond(epochSecond, 0L),
    )

  private fun contractSeed(): UserDataSeed =
    UserDataSeed(
      organizations =
        listOf(
          organization("org-b", "Org B", epochSecond = 200L),
          organization("org-a", "Org A", epochSecond = 100L),
          organization("org-deleted", "Deleted Org", epochSecond = 150L, isDeleted = true),
        ),
      libraries =
        listOf(
          OrganizationLibraryRecord(
            organization_id = "org-b",
            commit_timestamp = ofEpochSecond(200L, 0L),
          ),
          OrganizationLibraryRecord(
            organization_id = "org-a",
            commit_timestamp = ofEpochSecond(100L, 0L),
          ),
        ),
      surveys =
        listOf(
          SurveySeed(
            survey =
              SurveyDef(
                survey_id = SURVEY_A,
                organization_id = "org-a",
                title = "Survey A",
                commit_timestamp = ofEpochSecond(100L, 0L),
              ),
            entities =
              listOf(
                entity("e-3", epochSecond = 200L),
                entity("e-2b", datasetId = "ds-2", epochSecond = 150L),
                entity("e-2a", epochSecond = 150L),
                entity("e-null-ts"),
                entity("e-1", epochSecond = 100L),
                entity("e-deleted", epochSecond = 175L, isDeleted = true),
              ),
            submissions =
              listOf(
                submission("sub-2", formId = "form-a", entityId = "e-1", epochSecond = 120L),
                submission("sub-1", formId = "form-b", entityId = "e-2a", epochSecond = 110L),
                submission("sub-deleted", "form-a", "e-1", epochSecond = 130L, isDeleted = true),
              ),
          ),
          SurveySeed(
            survey =
              SurveyDef(
                survey_id = SURVEY_B,
                organization_id = "org-b",
                title = "Survey B",
                commit_timestamp = ofEpochSecond(200L, 0L),
              ),
            entities = listOf(entity("eb-1", surveyId = SURVEY_B, epochSecond = 100L)),
          ),
        ),
    )

  @Test
  fun listEntities_ordersDeterministicallyByCommitTimestampThenId() = runDirect {
    val service = SeedUserDataService(contractSeed())
    val first = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A))
    val second = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A))

    val expectedOrder = listOf("e-null-ts", "e-1", "e-2a", "e-2b", "e-3")
    assertEquals(expectedOrder, first.entities.map { it.entity_id })
    assertEquals(expectedOrder, second.entities.map { it.entity_id })
    assertEquals("", first.next_page_token)
    assertTrue(first.next_sync_token.isNotEmpty())
  }

  @Test
  fun listEntities_pagesToTerminationWithExclusivePageAndSyncTokens() = runDirect {
    val service = SeedUserDataService(contractSeed())
    val collected = mutableListOf<String>()
    val pageSizes = mutableListOf<Int>()
    var pageToken = ""
    var syncToken = ""
    var iterations = 0

    do {
      iterations++
      assertTrue(iterations <= 10, "Paging did not terminate within 10 requests")
      val response =
        service.ListEntities(
          ListEntitiesRequest(survey_id = SURVEY_A, page_size = 2, page_token = pageToken)
        )
      collected += response.entities.map { it.entity_id }
      pageSizes += response.entities.size
      if (response.next_page_token.isNotEmpty()) {
        assertEquals("", response.next_sync_token, "Intermediate page must not set next_sync_token")
        assertEquals(2, response.entities.size)
      } else {
        assertTrue(response.next_sync_token.isNotEmpty(), "Final page must set next_sync_token")
        syncToken = response.next_sync_token
      }
      pageToken = response.next_page_token
    } while (pageToken.isNotEmpty())

    assertEquals(listOf(2, 2, 1), pageSizes)
    assertEquals(listOf("e-null-ts", "e-1", "e-2a", "e-2b", "e-3"), collected)
    assertTrue(syncToken.isNotEmpty())
  }

  @Test
  fun listEntities_respectsMaxPageSizeAndNonPositivePageSizeDefaults() = runDirect {
    val service = SeedUserDataService(contractSeed()).apply { maxPageSize = 3 }

    val clamped = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, page_size = 10))
    assertEquals(listOf("e-null-ts", "e-1", "e-2a"), clamped.entities.map { it.entity_id })
    assertTrue(clamped.next_page_token.isNotEmpty())

    val zero = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, page_size = 0))
    assertEquals(3, zero.entities.size)

    val negative = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, page_size = -5))
    assertEquals(3, negative.entities.size)

    val smaller = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, page_size = 1))
    assertEquals(1, smaller.entities.size)
  }

  @Test
  fun deltaMode_pagesUpsertsAndTombstonesAndAllowsResumingFromNextPageToken() = runDirect {
    val service = SeedUserDataService(contractSeed())
    val initial = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A))
    val initialSyncToken = initial.next_sync_token

    // No changes yet -> empty page, no next_page_token, reusable next_sync_token.
    val idle =
      service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, sync_token = initialSyncToken))
    assertEquals(emptyList(), idle.entities)
    assertEquals("", idle.next_page_token)
    assertTrue(idle.next_sync_token.isNotEmpty())

    service.putEntity(SURVEY_A, EntityRecord(entity_id = "e-new-1", dataset_id = "ds-1"))
    service.deleteEntity(SURVEY_A, "e-1")
    service.putEntity(SURVEY_A, EntityRecord(entity_id = "e-new-2", dataset_id = "ds-2"))

    val page1 =
      service.ListEntities(
        ListEntitiesRequest(survey_id = SURVEY_A, page_size = 1, sync_token = idle.next_sync_token)
      )
    assertEquals(listOf("e-new-1"), page1.entities.map { it.entity_id })
    assertTrue(page1.next_page_token.isNotEmpty())
    assertEquals("", page1.next_sync_token)

    // Contract: in delta mode, next_page_token is itself a valid sync_token to resume from.
    val resumed =
      service.ListEntities(
        ListEntitiesRequest(
          survey_id = SURVEY_A,
          page_size = 1,
          sync_token = page1.next_page_token,
        )
      )
    assertEquals(listOf("e-1"), resumed.entities.map { it.entity_id })
    assertTrue(resumed.entities.single().is_deleted, "Delta mode must return tombstones")
    assertTrue(resumed.next_page_token.isNotEmpty())

    val finalPage =
      service.ListEntities(
        ListEntitiesRequest(
          survey_id = SURVEY_A,
          page_size = 1,
          sync_token = idle.next_sync_token,
          page_token = resumed.next_page_token,
        )
      )
    assertEquals(listOf("e-new-2"), finalPage.entities.map { it.entity_id })
    assertEquals("", finalPage.next_page_token)
    assertTrue(finalPage.next_sync_token.isNotEmpty())

    val caughtUp =
      service.ListEntities(
        ListEntitiesRequest(survey_id = SURVEY_A, sync_token = finalPage.next_sync_token)
      )
    assertEquals(emptyList(), caughtUp.entities)
  }

  @Test
  fun filters_handleBlankMatchingUnknownAndIncludeDeleted() = runDirect {
    val service = SeedUserDataService(contractSeed())

    val ds2 = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, dataset_id = "ds-2"))
    assertEquals(listOf("e-2b"), ds2.entities.map { it.entity_id })

    val unknownDataset =
      service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, dataset_id = "missing"))
    assertEquals(emptyList(), unknownDataset.entities)
    assertEquals("", unknownDataset.next_page_token)
    assertTrue(unknownDataset.next_sync_token.isNotEmpty())

    val unknownSurvey = service.ListEntities(ListEntitiesRequest(survey_id = "no-such-survey"))
    assertEquals(emptyList(), unknownSurvey.entities)
    assertEquals("", unknownSurvey.next_page_token)
    assertTrue(unknownSurvey.next_sync_token.isNotEmpty())

    val withDeleted =
      service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, include_deleted = true))
    assertTrue("e-deleted" in withDeleted.entities.map { it.entity_id })

    val subByForm =
      service.ListSubmissions(ListSubmissionsRequest(survey_id = SURVEY_A, form_id = "form-a"))
    assertEquals(listOf("sub-2"), subByForm.submissions.map { it.submission_id })

    val subWithDeleted =
      service.ListSubmissions(
        ListSubmissionsRequest(
          survey_id = SURVEY_A,
          form_id = "form-a",
          entity_id = "e-1",
          include_deleted = true,
        )
      )
    assertEquals(
      listOf("sub-2", "sub-deleted"),
      subWithDeleted.submissions.map { it.submission_id },
    )

    val subUnknown =
      service.ListSubmissions(ListSubmissionsRequest(survey_id = SURVEY_A, form_id = "missing"))
    assertEquals(emptyList(), subUnknown.submissions)
    assertTrue(subUnknown.next_sync_token.isNotEmpty())
  }

  @Test
  fun otherListRpcs_filterOrderAndTerminateCleanly() = runDirect {
    val service = SeedUserDataService(contractSeed())

    val orgs = service.ListOrganizations(ListOrganizationsRequest())
    assertEquals(listOf("org-a", "org-b"), orgs.organizations.map { it.organization_id })
    assertTrue(orgs.next_sync_token.isNotEmpty())

    val allSurveys = service.ListSurveyOverviews(ListSurveyOverviewsRequest())
    assertEquals(listOf(SURVEY_A, SURVEY_B), allSurveys.overviews.map { it.survey_id })

    val orgASurveys =
      service.ListSurveyOverviews(ListSurveyOverviewsRequest(organization_id = "org-a"))
    assertEquals(listOf(SURVEY_A), orgASurveys.overviews.map { it.survey_id })

    val emptySurveys =
      service.ListSurveyOverviews(ListSurveyOverviewsRequest(organization_id = "unknown-org"))
    assertEquals(emptyList(), emptySurveys.overviews)
    assertEquals("", emptySurveys.next_page_token)
    assertTrue(emptySurveys.next_sync_token.isNotEmpty())

    val orgBLibs = service.ListLibraries(ListLibrariesRequest(organization_id = "org-b"))
    assertEquals(listOf("org-b"), orgBLibs.libraries.map { it.organization_id })

    val impact = service.ListImpactEvents(ListImpactEventsRequest(survey_id = SURVEY_A))
    assertEquals(emptyList(), impact.events)
    assertEquals("", impact.next_page_token)
    assertTrue(impact.next_sync_token.isNotEmpty())

    val logs = service.ListMutationLogs(ListMutationLogsRequest(survey_id = "unknown"))
    assertEquals(emptyList(), logs.mutation_logs)
    assertEquals("", logs.next_page_token)
    assertTrue(logs.next_sync_token.isNotEmpty())
  }

  @Test
  fun tokens_rejectMalformedWrongKindWrongScopeAndExpired() = runDirect {
    val service = SeedUserDataService(contractSeed())
    val page1 = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, page_size = 1))
    val full = service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A))
    val queryPageToken = page1.next_page_token
    val deltaSyncToken = full.next_sync_token

    val malformedPage =
      assertFailsWith<GrpcWebException> {
        service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, page_token = "not-a-token"))
      }
    assertEquals(GrpcWebTransport.INVALID_ARGUMENT, malformedPage.status)

    val malformedSync =
      assertFailsWith<GrpcWebException> {
        service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, sync_token = "not-a-token"))
      }
    assertEquals(GrpcWebTransport.INVALID_ARGUMENT, malformedSync.status)

    val wrongKind =
      assertFailsWith<GrpcWebException> {
        service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, sync_token = queryPageToken))
      }
    assertEquals(GrpcWebTransport.INVALID_ARGUMENT, wrongKind.status)

    val wrongScopeSurvey =
      assertFailsWith<GrpcWebException> {
        service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_B, sync_token = deltaSyncToken))
      }
    assertEquals(GrpcWebTransport.INVALID_ARGUMENT, wrongScopeSurvey.status)

    val wrongScopeRpc =
      assertFailsWith<GrpcWebException> {
        service.ListOrganizations(ListOrganizationsRequest(sync_token = deltaSyncToken))
      }
    assertEquals(GrpcWebTransport.INVALID_ARGUMENT, wrongScopeRpc.status)

    service.invalidateSyncTokens()
    val expiredPage =
      assertFailsWith<GrpcWebException> {
        service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, page_token = queryPageToken))
      }
    assertEquals(GrpcWebTransport.FAILED_PRECONDITION, expiredPage.status)

    val expiredSync =
      assertFailsWith<GrpcWebException> {
        service.ListEntities(ListEntitiesRequest(survey_id = SURVEY_A, sync_token = deltaSyncToken))
      }
    assertEquals(GrpcWebTransport.FAILED_PRECONDITION, expiredSync.status)
  }

  private companion object {
    const val SURVEY_A = "survey-a"
    const val SURVEY_B = "survey-b"
  }
}
