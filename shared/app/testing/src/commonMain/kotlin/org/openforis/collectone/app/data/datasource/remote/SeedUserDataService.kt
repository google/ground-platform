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

import com.squareup.wire.Instant
import com.squareup.wire.ofEpochSecond
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.client.grpc.GrpcWebException
import org.openforis.collectone.app.data.mapper.ProtoRecordMapper
import org.openforis.collectone.app.data.mapper.survey.ProtoSurveyMapper
import org.openforis.collectone.app.data.mapper.survey.SurveyOverviewMapper
import org.openforis.collectone.app.data.seed.UserDataSeedGenerator
import org.openforis.collectone.core.sync.ListBackedSyncService
import org.openforis.collectone.proto.data.AcquirePlotLockRequest
import org.openforis.collectone.proto.data.AcquirePlotLockResponse
import org.openforis.collectone.proto.data.DataServiceServer
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.GetAppliedMutationsRequest
import org.openforis.collectone.proto.data.GetAppliedMutationsResponse
import org.openforis.collectone.proto.data.GetEntityRequest
import org.openforis.collectone.proto.data.GetEntityResponse
import org.openforis.collectone.proto.data.GetImpactAggregatesRequest
import org.openforis.collectone.proto.data.GetImpactAggregatesResponse
import org.openforis.collectone.proto.data.GetMediaDownloadUrlRequest
import org.openforis.collectone.proto.data.GetMediaDownloadUrlResponse
import org.openforis.collectone.proto.data.GetSubmissionRequest
import org.openforis.collectone.proto.data.GetSubmissionResponse
import org.openforis.collectone.proto.data.ListAuditRecordsRequest
import org.openforis.collectone.proto.data.ListAuditRecordsResponse
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.ListEntitiesResponse
import org.openforis.collectone.proto.data.ListEntityClustersRequest
import org.openforis.collectone.proto.data.ListEntityClustersResponse
import org.openforis.collectone.proto.data.ListImpactEventsRequest
import org.openforis.collectone.proto.data.ListImpactEventsResponse
import org.openforis.collectone.proto.data.ListMutationLogsRequest
import org.openforis.collectone.proto.data.ListMutationLogsResponse
import org.openforis.collectone.proto.data.ListPlacesRequest
import org.openforis.collectone.proto.data.ListPlacesResponse
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.data.ListSubmissionsResponse
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.MutateDataResponse
import org.openforis.collectone.proto.data.MutationLogRecord
import org.openforis.collectone.proto.data.PrepareMediaUploadRequest
import org.openforis.collectone.proto.data.PrepareMediaUploadResponse
import org.openforis.collectone.proto.data.RecordImpactEventsRequest
import org.openforis.collectone.proto.data.RecordImpactEventsResponse
import org.openforis.collectone.proto.data.ReleasePlotLockRequest
import org.openforis.collectone.proto.data.ReleasePlotLockResponse
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.library.GetLibraryRequest
import org.openforis.collectone.proto.library.GetLibraryResponse
import org.openforis.collectone.proto.library.GetResolvedLibraryRequest
import org.openforis.collectone.proto.library.GetResolvedLibraryResponse
import org.openforis.collectone.proto.library.LibraryServiceServer
import org.openforis.collectone.proto.library.ListLibrariesRequest
import org.openforis.collectone.proto.library.ListLibrariesResponse
import org.openforis.collectone.proto.library.MutateLibraryRequest
import org.openforis.collectone.proto.library.MutateLibraryResponse
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.library.SearchConceptsRequest
import org.openforis.collectone.proto.library.SearchConceptsResponse
import org.openforis.collectone.proto.survey.AcceptSurveyInviteRequest
import org.openforis.collectone.proto.survey.AcceptSurveyInviteResponse
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsResponse
import org.openforis.collectone.proto.survey.GeoDataServiceServer
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.GetOrganizationResponse
import org.openforis.collectone.proto.survey.GetOverlayTileUrlRequest
import org.openforis.collectone.proto.survey.GetOverlayTileUrlResponse
import org.openforis.collectone.proto.survey.GetPlotStatisticsRequest
import org.openforis.collectone.proto.survey.GetPlotStatisticsResponse
import org.openforis.collectone.proto.survey.GetPlotTimeSeriesRequest
import org.openforis.collectone.proto.survey.GetPlotTimeSeriesResponse
import org.openforis.collectone.proto.survey.GetSceneTileUrlRequest
import org.openforis.collectone.proto.survey.GetSceneTileUrlResponse
import org.openforis.collectone.proto.survey.GetSurveyAclRequest
import org.openforis.collectone.proto.survey.GetSurveyAclResponse
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.GetSurveyResponse
import org.openforis.collectone.proto.survey.JoinOrganizationRequest
import org.openforis.collectone.proto.survey.JoinOrganizationResponse
import org.openforis.collectone.proto.survey.ListOrganizationsRequest
import org.openforis.collectone.proto.survey.ListOrganizationsResponse
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsResponse
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateOrganizationResponse
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.MutateSurveyResponse
import org.openforis.collectone.proto.survey.OrganizationServiceServer
import org.openforis.collectone.proto.survey.SearchOrganizationsRequest
import org.openforis.collectone.proto.survey.SearchOrganizationsResponse
import org.openforis.collectone.proto.survey.SearchPublicSurveysRequest
import org.openforis.collectone.proto.survey.SearchPublicSurveysResponse
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyOverview
import org.openforis.collectone.proto.survey.SurveyOverviewResult
import org.openforis.collectone.proto.survey.SurveyServiceServer
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.proto.sync.SyncChangesRequest
import org.openforis.collectone.proto.sync.SyncChangesResponse
import org.openforis.collectone.proto.sync.SyncServiceServer
import org.openforis.collectone.proto.userdata.SurveySeed
import org.openforis.collectone.proto.userdata.UserDataSeed

/**
 * Read-only, in-memory stand-in for the user data service, serving a [UserDataSeed] through the
 * sync RPCs the client uses (`List*` in query and delta modes, `SyncChanges` over them like the
 * real service, `GetSurvey`, `GetSurveyAcl`, `ListPlaces`). Other RPCs throw; their behavior is
 * tested in `server/`.
 *
 * Calls never suspend, so tests can run sync code inside `runDirect`. Tests simulate changes made
 * by other clients with [putEntity], [deleteEntity], [removeEntity], [deleteLibrary], and
 * [removeLibrary], limit page sizes with [maxPageSize], expire every sync token with
 * [invalidateSyncTokens], and inspect the `List*` requests the client sent in [listRequests].
 *
 * Its sync tokens use a format of its own: like the real service's, they are opaque to clients.
 */
class SeedUserDataService(seed: UserDataSeed = UserDataSeedGenerator.generate()) :
  SurveyServiceServer,
  OrganizationServiceServer,
  LibraryServiceServer,
  DataServiceServer,
  GeoDataServiceServer,
  SyncServiceServer {

  private val syncService =
    ListBackedSyncService(
      surveyService = this,
      organizationService = this,
      libraryService = this,
      dataService = this,
      scopeErrorCode = { (it as? GrpcWebException)?.status },
    )

  /** Every `SyncChanges` request received, oldest first. */
  val syncChangesRequests: MutableList<SyncChangesRequest> = mutableListOf()

  override suspend fun SyncChanges(request: SyncChangesRequest): SyncChangesResponse {
    syncChangesRequests += request
    return syncService.SyncChanges(request)
  }

  private val organizations = seed.organizations.toMutableList()
  private val libraries = seed.libraries.toMutableList()
  private val surveys = seed.surveys.associateByTo(LinkedHashMap()) { it.requireSurvey().survey_id }
  private val places = seed.places
  private val mutationLogs = seed.mutation_logs
  internal var latestEpochSecond =
    (seed.organizations.map { it.commit_timestamp } +
        seed.libraries.map { it.commit_timestamp } +
        seed.surveys.flatMap { s ->
          listOf(s.survey?.commit_timestamp, s.acl?.commit_timestamp) +
            s.entities.map { it.commit_timestamp } +
            s.submissions.map { it.commit_timestamp }
        } +
        seed.mutation_logs.map { it.commit_timestamp })
      .maxOfOrNull { it?.getEpochSecond() ?: 0L } ?: 0L

  /** Largest page any `List*` call returns, so tests can exercise paging. */
  var maxPageSize: Int = Int.MAX_VALUE

  /** Every `List*` request received, oldest first. */
  val listRequests: MutableList<Any> = mutableListOf()

  /** Data epoch embedded in sync tokens; bumping it makes the service reject older tokens. */
  internal var epoch = 1

  /** Makes every sync token issued so far fail with `FAILED_PRECONDITION`. */
  fun invalidateSyncTokens() {
    epoch++
  }

  /**
   * A client of this service. With [withSyncService] false, the client answers `SyncChanges` with
   * the `List*` RPCs itself, as it does against a service that doesn't implement it.
   */
  fun client(withSyncService: Boolean = true): CollectOneGrpcClient =
    CollectOneGrpcClient(
      surveyService = this,
      organizationService = this,
      libraryService = this,
      dataService = this,
      geoDataService = this,
      syncService = if (withSyncService) this else null,
    )

  /**
   * Adds or replaces an entity as if committed by another client, and returns its timestamp. Like
   * the real service, the write bumps the entity's `revision` past the stored one.
   */
  fun putEntity(surveyId: String, entity: EntityRecord): Instant {
    val ts = nextTimestamp()
    updateSurvey(surveyId) { s ->
      val previous = s.entities.firstOrNull { it.entity_id == entity.entity_id }
      s.copy(
        entities =
          s.entities.filterNot { it.entity_id == entity.entity_id } +
            entity.copy(
              survey_id = surveyId,
              revision = (previous?.revision ?: 0L) + 1L,
              commit_timestamp = ts,
            )
      )
    }
    return ts
  }

  /** Soft-deletes an entity as if deleted by another client, and returns its timestamp. */
  fun deleteEntity(surveyId: String, entityId: String): Instant {
    val ts = nextTimestamp()
    updateSurvey(surveyId) { s ->
      s.copy(
        entities =
          s.entities.map {
            if (it.entity_id == entityId) {
              it.copy(is_deleted = true, revision = it.revision + 1L, commit_timestamp = ts)
            } else {
              it
            }
          }
      )
    }
    return ts
  }

  /**
   * Removes an entity without leaving a tombstone, as a server data reset would. Clients only
   * notice through a full sync, so call [invalidateSyncTokens] too.
   */
  fun removeEntity(surveyId: String, entityId: String) {
    updateSurvey(surveyId) { s ->
      s.copy(entities = s.entities.filterNot { it.entity_id == entityId })
    }
  }

  /** Soft-deletes an organization's library as if deleted by another client. */
  fun deleteLibrary(organizationId: String): Instant {
    val ts = nextTimestamp()
    val index = libraries.indexOfFirst { it.organization_id == organizationId }
    check(index >= 0) { "Unknown library $organizationId" }
    libraries[index] =
      libraries[index].let {
        it.copy(is_deleted = true, version = it.version + 1L, commit_timestamp = ts)
      }
    return ts
  }

  /**
   * Removes an organization's library without leaving a tombstone, as a server data reset would.
   * Clients only notice through a full sync, so call [invalidateSyncTokens] too.
   */
  fun removeLibrary(organizationId: String) {
    libraries.removeAll { it.organization_id == organizationId }
  }

  /** Saves a new title for a survey as if saved by its organizer, and returns its timestamp. */
  fun retitleSurvey(surveyId: String, title: String): Instant =
    reviseSurvey(surveyId) { s, _ ->
      s.copy(title = title)
    }

  /** Moves a survey to Trash as if trashed by its organizer, and returns its timestamp. */
  fun trashSurvey(surveyId: String): Instant =
    reviseSurvey(surveyId) { s, ts ->
      s.copy(trash_time = ts)
    }

  /** Removes a survey without a tombstone, as purging it from Trash would. */
  fun purgeSurvey(surveyId: String) {
    checkNotNull(surveys.remove(surveyId)) { "Unknown survey $surveyId" }
  }

  /** Revises a survey's saved revision, bumping its `record_version` like the real service. */
  private fun reviseSurvey(surveyId: String, revise: (SurveyDef, Instant) -> SurveyDef): Instant {
    val ts = nextTimestamp()
    updateSurvey(surveyId) { s ->
      val survey = s.requireSurvey()
      s.copy(
        survey =
          revise(survey, ts)
            .copy(
              commit_timestamp = ts,
              record_version = maxOf(survey.record_version, s.acl?.record_version ?: 0L) + 1L,
            )
      )
    }
    return ts
  }

  private fun nextTimestamp(): Instant = ofEpochSecond(++latestEpochSecond, 0L)

  private fun updateSurvey(surveyId: String, update: (SurveySeed) -> SurveySeed) {
    surveys[surveyId] = update(checkNotNull(surveys[surveyId]) { "Unknown survey $surveyId" })
  }

  /** One page of a `List*` response. */
  internal class Page<T>(val records: List<T>, val nextPageToken: String, val nextSyncToken: String)

  // SurveyService

  override suspend fun ListSurveyOverviews(
    request: ListSurveyOverviewsRequest
  ): ListSurveyOverviewsResponse {
    listRequests += request
    val page =
      list(
        scope = "surveys/${request.organization_id}",
        records =
          surveys.values
            .filter {
              request.organization_id.isBlank() ||
                it.requireSurvey().organization_id == request.organization_id
            }
            .map(::overviewOf),
        timestamp = SurveyOverview::commit_timestamp,
        id = SurveyOverview::survey_id,
        pageSize = request.page_size,
        pageToken = request.page_token,
        syncToken = request.sync_token,
        inQuery = { it.state != SurveyState.SURVEY_STATE_DELETED },
      )
    return ListSurveyOverviewsResponse(page.records, page.nextPageToken, page.nextSyncToken)
  }

  override suspend fun GetSurvey(request: GetSurveyRequest): GetSurveyResponse {
    val seed = surveys[request.survey_id] ?: return GetSurveyResponse()
    val survey = if (request.working_copy != null) seed.working_copy else seed.survey
    return GetSurveyResponse(survey = survey, acl = seed.acl)
  }

  override suspend fun GetSurveyAcl(request: GetSurveyAclRequest) =
    GetSurveyAclResponse(acl = surveys[request.survey_id]?.acl)

  override suspend fun MutateSurvey(request: MutateSurveyRequest): MutateSurveyResponse =
    unsupported()

  override suspend fun AcceptSurveyInvite(
    request: AcceptSurveyInviteRequest
  ): AcceptSurveyInviteResponse = unsupported()

  override suspend fun BatchGetSurveyOverviews(
    request: BatchGetSurveyOverviewsRequest
  ): BatchGetSurveyOverviewsResponse =
    BatchGetSurveyOverviewsResponse(
      results =
        request.survey_ids.map { id ->
          val seed = surveys[id]
          if (seed?.survey == null) {
            SurveyOverviewResult(survey_id = id, error_code = NOT_FOUND_CODE)
          } else {
            SurveyOverviewResult(survey_id = id, overview = overviewOf(seed))
          }
        }
    )

  override suspend fun SearchPublicSurveys(
    request: SearchPublicSurveysRequest
  ): SearchPublicSurveysResponse {
    val q = request.query.trim().lowercase()
    return SearchPublicSurveysResponse(
      overviews =
        surveys.values
          .filter {
            it.survey != null && it.acl?.sharing_policy == SharingPolicy.SHARING_POLICY_PUBLIC
          }
          .map(::overviewOf)
          .filter {
            it.state != SurveyState.SURVEY_STATE_DELETED &&
              (q.isEmpty() ||
                it.title.lowercase().contains(q) ||
                it.description.lowercase().contains(q))
          }
    )
  }

  // OrganizationService

  override suspend fun GetOrganization(request: GetOrganizationRequest) =
    GetOrganizationResponse(
      organization = organizations.firstOrNull { it.organization_id == request.organization_id }
    )

  override suspend fun SearchOrganizations(
    request: SearchOrganizationsRequest
  ): SearchOrganizationsResponse = unsupported()

  override suspend fun ListOrganizations(
    request: ListOrganizationsRequest
  ): ListOrganizationsResponse {
    listRequests += request
    val page =
      list(
        scope = "organizations",
        records = organizations,
        timestamp = { it.commit_timestamp },
        id = { it.organization_id },
        pageSize = request.page_size,
        pageToken = request.page_token,
        syncToken = request.sync_token,
        inQuery = { !it.is_deleted },
      )
    return ListOrganizationsResponse(
      organizations = page.records,
      next_page_token = page.nextPageToken,
      next_sync_token = page.nextSyncToken,
    )
  }

  override suspend fun MutateOrganization(
    request: MutateOrganizationRequest
  ): MutateOrganizationResponse = unsupported()

  override suspend fun JoinOrganization(
    request: JoinOrganizationRequest
  ): JoinOrganizationResponse = unsupported()

  // LibraryService

  override suspend fun GetLibrary(request: GetLibraryRequest) =
    GetLibraryResponse(
      library = libraries.firstOrNull { it.organization_id == request.organization_id }
    )

  override suspend fun GetResolvedLibrary(
    request: GetResolvedLibraryRequest
  ): GetResolvedLibraryResponse = unsupported()

  override suspend fun ListLibraries(request: ListLibrariesRequest): ListLibrariesResponse {
    listRequests += request
    val page =
      list(
        scope = "libraries/${request.organization_id}",
        records =
          libraries.filter {
            request.organization_id.isBlank() || it.organization_id == request.organization_id
          },
        timestamp = OrganizationLibraryRecord::commit_timestamp,
        id = OrganizationLibraryRecord::organization_id,
        pageSize = request.page_size,
        pageToken = request.page_token,
        syncToken = request.sync_token,
        inQuery = { !it.is_deleted },
      )
    return ListLibrariesResponse(page.records, page.nextPageToken, page.nextSyncToken)
  }

  override suspend fun SearchConcepts(request: SearchConceptsRequest): SearchConceptsResponse =
    unsupported()

  override suspend fun MutateLibrary(request: MutateLibraryRequest): MutateLibraryResponse =
    unsupported()

  // DataService

  override suspend fun GetEntity(request: GetEntityRequest) =
    GetEntityResponse(
      entity =
        surveys[request.survey_id]?.entities?.firstOrNull { it.entity_id == request.entity_id }
    )

  override suspend fun ListEntities(request: ListEntitiesRequest): ListEntitiesResponse {
    listRequests += request
    val page =
      list(
        scope = "entities/${request.survey_id}",
        records = surveys[request.survey_id]?.entities.orEmpty(),
        timestamp = EntityRecord::commit_timestamp,
        id = EntityRecord::entity_id,
        pageSize = request.page_size,
        pageToken = request.page_token,
        syncToken = request.sync_token,
        inQuery = {
          (request.dataset_id.isBlank() || it.dataset_id == request.dataset_id) &&
            (request.include_deleted || !it.is_deleted)
        },
      )
    return ListEntitiesResponse(
      entities = page.records,
      next_page_token = page.nextPageToken,
      next_sync_token = page.nextSyncToken,
    )
  }

  override suspend fun ListEntityClusters(
    request: ListEntityClustersRequest
  ): ListEntityClustersResponse = unsupported()

  override suspend fun GetSubmission(request: GetSubmissionRequest) =
    GetSubmissionResponse(
      submission =
        surveys[request.survey_id]?.submissions?.firstOrNull {
          it.submission_id == request.submission_id
        }
    )

  override suspend fun ListSubmissions(request: ListSubmissionsRequest): ListSubmissionsResponse {
    listRequests += request
    val page =
      list(
        scope = "submissions/${request.survey_id}",
        records = surveys[request.survey_id]?.submissions.orEmpty(),
        timestamp = SubmissionRecord::commit_timestamp,
        id = SubmissionRecord::submission_id,
        pageSize = request.page_size,
        pageToken = request.page_token,
        syncToken = request.sync_token,
        inQuery = {
          (request.form_id.isBlank() || it.form_id == request.form_id) &&
            (request.entity_id.isBlank() || it.entity_id == request.entity_id) &&
            (request.include_deleted || !it.is_deleted)
        },
      )
    return ListSubmissionsResponse(
      submissions = page.records,
      next_page_token = page.nextPageToken,
      next_sync_token = page.nextSyncToken,
    )
  }

  override suspend fun MutateData(request: MutateDataRequest): MutateDataResponse = unsupported()

  override suspend fun AcquirePlotLock(request: AcquirePlotLockRequest): AcquirePlotLockResponse =
    unsupported()

  override suspend fun ReleasePlotLock(request: ReleasePlotLockRequest): ReleasePlotLockResponse =
    unsupported()

  override suspend fun PrepareMediaUpload(
    request: PrepareMediaUploadRequest
  ): PrepareMediaUploadResponse = unsupported()

  override suspend fun GetMediaDownloadUrl(
    request: GetMediaDownloadUrlRequest
  ): GetMediaDownloadUrlResponse = unsupported()

  override suspend fun RecordImpactEvents(
    request: RecordImpactEventsRequest
  ): RecordImpactEventsResponse = unsupported()

  override suspend fun ListImpactEvents(
    request: ListImpactEventsRequest
  ): ListImpactEventsResponse {
    listRequests += request
    val page =
      list(
        scope = "impact_events/${request.survey_id}/${request.organization_id}",
        records = emptyList<org.openforis.collectone.proto.data.ImpactEvent>(),
        timestamp = { it.commit_timestamp },
        id = { it.event_id },
        pageSize = request.page_size,
        pageToken = request.page_token,
        syncToken = request.sync_token,
      )
    return ListImpactEventsResponse(page.records, page.nextPageToken, page.nextSyncToken)
  }

  override suspend fun GetImpactAggregates(
    request: GetImpactAggregatesRequest
  ): GetImpactAggregatesResponse = unsupported()

  override suspend fun ListAuditRecords(
    request: ListAuditRecordsRequest
  ): ListAuditRecordsResponse = unsupported()

  override suspend fun ListPlaces(request: ListPlacesRequest) = ListPlacesResponse(places = places)

  override suspend fun ListMutationLogs(
    request: ListMutationLogsRequest
  ): ListMutationLogsResponse {
    listRequests += request
    val page =
      list(
        scope = "mutation_logs/${request.survey_id}",
        records =
          mutationLogs.filter { request.survey_id.isBlank() || it.survey_id == request.survey_id },
        timestamp = MutationLogRecord::commit_timestamp,
        id = MutationLogRecord::id,
        pageSize = request.page_size,
        pageToken = request.page_token,
        syncToken = request.sync_token,
      )
    return ListMutationLogsResponse(
      mutation_logs = page.records,
      next_page_token = page.nextPageToken,
      next_sync_token = page.nextSyncToken,
    )
  }

  override suspend fun GetAppliedMutations(
    request: GetAppliedMutationsRequest
  ): GetAppliedMutationsResponse = GetAppliedMutationsResponse()

  override suspend fun GetOverlayTileUrl(
    request: GetOverlayTileUrlRequest
  ): GetOverlayTileUrlResponse =
    GetOverlayTileUrlResponse(
      url_template =
        "https://mock.earthengine.googleapis.com/v1/projects/mock/maps/${request.imagery_source_id}/tiles/{z}/{x}/{y}",
      ttl = com.squareup.wire.durationOfSeconds(7200L, 0L),
    )

  override suspend fun GetPlotStatistics(
    request: GetPlotStatisticsRequest
  ): GetPlotStatisticsResponse = SeedImageryAnalytics.statistics(request)

  override suspend fun GetPlotTimeSeries(
    request: GetPlotTimeSeriesRequest
  ): GetPlotTimeSeriesResponse = SeedImageryAnalytics.timeSeries(request)

  override suspend fun GetSceneTileUrl(request: GetSceneTileUrlRequest): GetSceneTileUrlResponse =
    SeedImageryAnalytics.sceneTileUrl(request)

  private fun unsupported(): Nothing =
    throw UnsupportedOperationException("Not served by SeedUserDataService; test it in server/")

  private fun SurveySeed.requireSurvey(): SurveyDef =
    checkNotNull(survey) { "SurveySeed is missing survey definition" }

  private fun overviewOf(seed: SurveySeed): SurveyOverview {
    val surveyDef = seed.requireSurvey()
    val mapLayers = ProtoSurveyMapper.mapLayersFromProto(surveyDef)
    val entities =
      seed.entities
        .filter { !it.is_deleted }
        .map { ProtoRecordMapper.entityFromProto(it, emptyList(), isGenerated = false) }
    return SurveyOverviewMapper.surveyOverviewFromDef(
      surveyDef = surveyDef,
      acl = seed.acl,
      hasWorkingCopy = seed.working_copy != null,
      mapLayers = mapLayers,
      entities = entities,
    )
  }

  internal companion object {
    const val DELTA = "D"
    const val QUERY = "Q"
    const val ALL = "*"

    /** `google.rpc.Code.NOT_FOUND`. */
    const val NOT_FOUND_CODE = 5
  }
}
