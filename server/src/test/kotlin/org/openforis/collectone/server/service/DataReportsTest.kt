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

import com.squareup.wire.ofEpochSecond
import io.grpc.Status
import io.grpc.StatusException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.GetImpactAggregatesRequest
import org.openforis.collectone.proto.data.GetMediaDownloadUrlRequest
import org.openforis.collectone.proto.data.ImpactAggregate
import org.openforis.collectone.proto.data.ImpactEvent
import org.openforis.collectone.proto.data.ListEntityClustersRequest
import org.openforis.collectone.proto.data.ListImpactEventsRequest
import org.openforis.collectone.proto.data.ListMutationLogsRequest
import org.openforis.collectone.proto.data.ListPlacesRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.MutationLogRecord
import org.openforis.collectone.proto.data.PlaceRecord
import org.openforis.collectone.proto.data.PrepareMediaUploadRequest
import org.openforis.collectone.proto.data.RecordImpactEventsRequest
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.proto.userdata.SurveySeed
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.media.LocalMediaStore
import org.openforis.collectone.server.web.StatusMapper

/**
 * The reporting RPCs of `DataService` ([DataReports]) and the RPCs it doesn't implement yet (media
 * transfer and entity clusters): who sees impact events and mutation logs, how impact aggregates
 * add up, and place search. Calls without a caller run as the development caller, which has
 * administrator access.
 */
class DataReportsTest {
  private val backend = CollectOneBackend(InMemoryDataStore(seed))

  private suspend fun <T> asCaller(caller: Caller, block: suspend () -> T): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  private suspend fun assertDenied(block: suspend () -> Unit) {
    val error = assertFailsWith<StatusException> { block() }
    assertEquals(Status.Code.PERMISSION_DENIED, error.status.code)
  }

  /** Fails unless [block] ends the way the server reports `UNIMPLEMENTED`. */
  private suspend fun assertNotImplemented(block: suspend () -> Unit) {
    val error = assertFailsWith<UnsupportedOperationException> { block() }
    assertEquals(Status.Code.UNIMPLEMENTED, StatusMapper.toStatusException(error).status.code)
  }

  @Test
  fun places_matchTheirNameOrRegion_ignoringCaseAndSurroundingSpace() = runTest {
    suspend fun search(query: String) =
      backend.ListPlaces(ListPlacesRequest(query = query)).places.map { it.id }

    assertEquals(listOf("nairobi", "nyeri", "hanoi"), search(""))
    assertEquals(listOf("nairobi", "nyeri"), search("  KENYA "))
    assertEquals(listOf("hanoi"), search("han"))
    assertEquals(emptyList(), search("lima"))
  }

  @Test
  fun impactAggregates_addUpLiveFeatures_ofActiveSurveys_inTheRequestedScope() = devTest {
    suspend fun aggregate(request: GetImpactAggregatesRequest) =
      backend.GetImpactAggregates(request).aggregates.single()

    val global = aggregate(GetImpactAggregatesRequest())
    val survey = aggregate(GetImpactAggregatesRequest(survey_id = SURVEY))
    val organization = aggregate(GetImpactAggregatesRequest(organization_id = OTHER_ORGANIZATION))

    // Deleted features and the features of trashed or deleted surveys don't count.
    assertEquals(ImpactAggregate.ScopeType.SCOPE_TYPE_GLOBAL, global.scope_type)
    assertEquals(3L to 6.5, global.feature_count to global.area_ha)
    assertEquals(ImpactAggregate.ScopeType.SCOPE_TYPE_SURVEY, survey.scope_type)
    assertEquals(SURVEY, survey.scope_id)
    assertEquals(2L to 3.5, survey.feature_count to survey.area_ha)
    assertEquals(ImpactAggregate.ScopeType.SCOPE_TYPE_ORGANIZATION, organization.scope_type)
    assertEquals(OTHER_ORGANIZATION, organization.scope_id)
    assertEquals(1L to 3.0, organization.feature_count to organization.area_ha)
  }

  @Test
  fun impactAggregates_onlyCountSurveysTheCallerMayReportOn() = runTest {
    val asViewer = asCaller(VIEWER) { backend.GetImpactAggregates(GetImpactAggregatesRequest()) }
    val asOrganizer =
      asCaller(ORGANIZER) { backend.GetImpactAggregates(GetImpactAggregatesRequest()) }

    assertEquals(0L, asViewer.aggregates.single().feature_count)
    assertEquals(2L, asOrganizer.aggregates.single().feature_count)
  }

  @Test
  fun mutationLogs_listOnlyTheSurveysTheCallerCanView() = devTest {
    suspend fun logIds(request: ListMutationLogsRequest = ListMutationLogsRequest()) =
      backend.ListMutationLogs(request).mutation_logs.map { it.id }

    assertEquals(setOf("log-survey", "log-other", "log-unscoped"), logIds().toSet())
    assertEquals(listOf("log-survey"), asCaller(VIEWER) { logIds() })
    assertEquals(
      listOf("log-survey"),
      asCaller(VIEWER) { logIds(ListMutationLogsRequest(survey_id = SURVEY)) },
    )
    assertDenied { asCaller(VIEWER) { logIds(ListMutationLogsRequest(survey_id = OTHER_SURVEY)) } }
  }

  @Test
  fun impactEvents_needAScopeTheCallerCanSee_unlessTheCallerIsAnAdministrator() = devTest {
    val scoped = ImpactEvent(event_id = testId("event-scoped"), survey_id = SURVEY)
    val unscoped = ImpactEvent(event_id = testId("event-unscoped"))

    assertDenied {
      asCaller(VIEWER) {
        backend.RecordImpactEvents(RecordImpactEventsRequest(events = listOf(unscoped)))
      }
    }
    assertDenied {
      asCaller(VIEWER) {
        backend.RecordImpactEvents(
          RecordImpactEventsRequest(events = listOf(scoped.copy(survey_id = OTHER_SURVEY)))
        )
      }
    }
    asCaller(VIEWER) {
      backend.RecordImpactEvents(RecordImpactEventsRequest(events = listOf(scoped)))
    }
    backend.RecordImpactEvents(RecordImpactEventsRequest(events = listOf(unscoped)))

    // Viewers record events but don't see reports; organizers see their survey's.
    suspend fun eventIds() =
      backend.ListImpactEvents(ListImpactEventsRequest()).events.map { it.event_id }
    assertEquals(emptyList(), asCaller(VIEWER) { eventIds() })
    assertEquals(listOf(scoped.event_id), asCaller(ORGANIZER) { eventIds() })
    assertEquals(listOf(scoped.event_id, unscoped.event_id), eventIds())
  }

  @Test
  fun recordingNoImpactEvents_writesNothing() = devTest {
    val response = backend.RecordImpactEvents(RecordImpactEventsRequest())

    assertEquals(emptyList(), response.events)
    assertEquals(emptyList(), backend.ListImpactEvents(ListImpactEventsRequest()).events)
  }

  @Test
  fun withMediaStorage_aCollectorUploads_andAViewerDownloadsOnceItHasArrived() = runTest {
    val directory = Files.createTempDirectory("collect-one-media-rpcs")
    try {
      val media = LocalMediaStore(directory, "http://localhost:1")
      val backend = CollectOneBackend(InMemoryDataStore(seed), mediaStore = media)
      val sha = "ab".repeat(32)
      val submission = testId("submission-with-media")
      asCaller(COLLECTOR) {
        backend.MutateData(
          MutateDataRequest(
            survey_id = SURVEY,
            mutations =
              listOf(
                DataMutation(
                  client_id = "c-media",
                  client_seq = 1L,
                  submission_mutation =
                    SubmissionMutation(
                      submission_id = submission,
                      upsert = SubmissionRecord(submission_id = submission),
                    ),
                )
              ),
          )
        )
      }
      val upload =
        PrepareMediaUploadRequest(
          survey_id = SURVEY,
          submission_id = submission,
          sha256_hash = sha,
          mime_type = "image/jpeg",
          byte_size = 4,
        )
      val download = GetMediaDownloadUrlRequest(survey_id = SURVEY, media_uri = "")
      val objectPath = "surveys/$SURVEY/submissions/$submission/$sha"

      assertDenied { asCaller(VIEWER) { backend.PrepareMediaUpload(upload) } }
      val prepared = asCaller(COLLECTOR) { backend.PrepareMediaUpload(upload) }
      assertFalse(prepared.already_exists)
      assertTrue(prepared.upload_url.startsWith("http://localhost:1/media/objects/$objectPath?"))
      // Not there yet.
      val notFound =
        assertFailsWith<StatusException> {
          asCaller(VIEWER) {
            backend.GetMediaDownloadUrl(download.copy(media_uri = prepared.media_uri))
          }
        }
      assertEquals(Status.Code.NOT_FOUND, notFound.status.code)

      // The client uploads to the URL; here the object is put in place directly.
      val file = directory.resolve(objectPath)
      Files.createDirectories(file.parent)
      Files.writeString(file, "jpeg")

      assertTrue(asCaller(COLLECTOR) { backend.PrepareMediaUpload(upload) }.already_exists)
      val url =
        asCaller(VIEWER) {
          backend.GetMediaDownloadUrl(download.copy(media_uri = prepared.media_uri))
        }
      assertTrue(url.download_url.startsWith("http://localhost:1/media/objects/$objectPath?"))
      // A role on this survey doesn't reach another survey's media.
      val ofAnotherSurvey =
        assertFailsWith<StatusException> {
          asCaller(VIEWER) {
            backend.GetMediaDownloadUrl(
              download.copy(
                media_uri = media.uriOf("surveys/$OTHER_SURVEY/submissions/$submission/$sha")
              )
            )
          }
        }
      assertEquals(Status.Code.NOT_FOUND, ofAnotherSurvey.status.code)
    } finally {
      directory.toFile().deleteRecursively()
    }
  }

  @Test
  fun mediaUploads_needADataCollector_andAreNotImplementedYet() = runTest {
    val request = PrepareMediaUploadRequest(survey_id = SURVEY, sha256_hash = "ab")

    assertDenied { asCaller(VIEWER) { backend.PrepareMediaUpload(request) } }
    assertNotImplemented { asCaller(COLLECTOR) { backend.PrepareMediaUpload(request) } }
  }

  @Test
  fun mediaDownloads_needAViewer_andAreNotImplementedYet() = runTest {
    assertDenied {
      asCaller(VIEWER) {
        backend.GetMediaDownloadUrl(GetMediaDownloadUrlRequest(survey_id = OTHER_SURVEY))
      }
    }
    assertNotImplemented {
      asCaller(VIEWER) {
        backend.GetMediaDownloadUrl(GetMediaDownloadUrlRequest(survey_id = SURVEY))
      }
    }
  }

  @Test
  fun entityClusters_needAViewer_andAreNotImplementedYet() = runTest {
    assertDenied {
      asCaller(VIEWER) {
        backend.ListEntityClusters(ListEntityClustersRequest(survey_id = OTHER_SURVEY))
      }
    }
    assertNotImplemented {
      asCaller(VIEWER) { backend.ListEntityClusters(ListEntityClustersRequest(survey_id = SURVEY)) }
    }
  }

  private companion object {
    val ORGANIZATION = testId("org-reports")
    val OTHER_ORGANIZATION = testId("org-reports-other")
    val SURVEY = testId("survey-reports")
    val OTHER_SURVEY = testId("survey-reports-other")
    val TRASHED_SURVEY = testId("survey-reports-trashed")
    val DELETED_SURVEY = testId("survey-reports-deleted")

    private fun caller(name: String) =
      Caller(userId = "uid-$name", email = "$name@example.org", emailVerified = true)

    val VIEWER = caller("viewer")
    val COLLECTOR = caller("collector")
    val ORGANIZER = caller("organizer")

    private fun entry(caller: Caller, role: Role) =
      AclEntry(
        email = caller.email,
        role = role,
        invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED,
      )

    private fun entity(surveyId: String, name: String, areaHa: Double, deleted: Boolean = false) =
      EntityRecord(
        survey_id = surveyId,
        entity_id = testId("entity-$name"),
        area_hectares = areaHa,
        is_deleted = deleted,
      )

    private fun surveySeed(
      surveyId: String,
      organizationId: String,
      entities: List<EntityRecord>,
      acl: List<AclEntry> = emptyList(),
      state: SurveyState = SurveyState.SURVEY_STATE_PUBLISHED,
      trashed: Boolean = false,
    ) =
      SurveySeed(
        survey =
          SurveyDef(
            survey_id = surveyId,
            organization_id = organizationId,
            state = state,
            trash_time = if (trashed) ofEpochSecond(1_767_225_600L, 0L) else null,
          ),
        acl = SurveyAcl(survey_id = surveyId, entries = acl),
        entities = entities,
      )

    val seed =
      UserDataSeed(
        surveys =
          listOf(
            surveySeed(
              SURVEY,
              ORGANIZATION,
              listOf(
                entity(SURVEY, "a", 1.5),
                entity(SURVEY, "b", 2.0),
                entity(SURVEY, "gone", 10.0, deleted = true),
              ),
              acl =
                listOf(
                  entry(VIEWER, Role.ROLE_VIEWER),
                  entry(COLLECTOR, Role.ROLE_DATA_COLLECTOR),
                  entry(ORGANIZER, Role.ROLE_SURVEY_ORGANIZER),
                ),
            ),
            surveySeed(OTHER_SURVEY, OTHER_ORGANIZATION, listOf(entity(OTHER_SURVEY, "c", 3.0))),
            surveySeed(
              TRASHED_SURVEY,
              ORGANIZATION,
              listOf(entity(TRASHED_SURVEY, "d", 100.0)),
              trashed = true,
            ),
            surveySeed(
              DELETED_SURVEY,
              ORGANIZATION,
              listOf(entity(DELETED_SURVEY, "e", 100.0)),
              state = SurveyState.SURVEY_STATE_DELETED,
            ),
          ),
        places =
          listOf(
            PlaceRecord(id = "nairobi", name = "Nairobi", region_subtitle = "Kenya"),
            PlaceRecord(id = "nyeri", name = "Nyeri", region_subtitle = "Central, Kenya"),
            PlaceRecord(id = "hanoi", name = "Hà Nội", region_subtitle = "Viet Nam (Hanoi)"),
          ),
        mutation_logs =
          listOf(
            MutationLogRecord(id = "log-survey", survey_id = SURVEY),
            MutationLogRecord(id = "log-other", survey_id = OTHER_SURVEY),
            MutationLogRecord(id = "log-unscoped"),
          ),
      )
  }
}
