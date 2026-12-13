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
package org.openforis.collectone.app.client.grpc

import org.openforis.collectone.core.sync.ListBackedSyncService
import org.openforis.collectone.proto.data.DataServiceServer
import org.openforis.collectone.proto.data.GetAppliedMutationsRequest
import org.openforis.collectone.proto.data.GetAppliedMutationsResponse
import org.openforis.collectone.proto.data.GetEntityRequest
import org.openforis.collectone.proto.data.GetEntityResponse
import org.openforis.collectone.proto.data.GetMediaDownloadUrlRequest
import org.openforis.collectone.proto.data.GetMediaDownloadUrlResponse
import org.openforis.collectone.proto.data.GetSubmissionRequest
import org.openforis.collectone.proto.data.GetSubmissionResponse
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.ListEntitiesResponse
import org.openforis.collectone.proto.data.ListMutationLogsRequest
import org.openforis.collectone.proto.data.ListMutationLogsResponse
import org.openforis.collectone.proto.data.ListPlacesRequest
import org.openforis.collectone.proto.data.ListPlacesResponse
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.data.ListSubmissionsResponse
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.MutateDataResponse
import org.openforis.collectone.proto.data.PrepareMediaUploadRequest
import org.openforis.collectone.proto.data.PrepareMediaUploadResponse
import org.openforis.collectone.proto.data.RecordImpactEventsRequest
import org.openforis.collectone.proto.data.RecordImpactEventsResponse
import org.openforis.collectone.proto.feedback.FeedbackServiceServer
import org.openforis.collectone.proto.feedback.ListFeedbackRequest
import org.openforis.collectone.proto.feedback.ListFeedbackResponse
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadRequest
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadResponse
import org.openforis.collectone.proto.feedback.SubmitFeedbackRequest
import org.openforis.collectone.proto.feedback.SubmitFeedbackResponse
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewRequest
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewResponse
import org.openforis.collectone.proto.library.LibraryServiceServer
import org.openforis.collectone.proto.library.ListLibrariesRequest
import org.openforis.collectone.proto.library.ListLibrariesResponse
import org.openforis.collectone.proto.library.MutateLibraryRequest
import org.openforis.collectone.proto.library.MutateLibraryResponse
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
import org.openforis.collectone.proto.survey.SearchPublicSurveysRequest
import org.openforis.collectone.proto.survey.SearchPublicSurveysResponse
import org.openforis.collectone.proto.survey.SurveyServiceServer
import org.openforis.collectone.proto.sync.SyncChangesRequest
import org.openforis.collectone.proto.sync.SyncChangesResponse
import org.openforis.collectone.proto.sync.SyncServiceServer
import org.openforis.collectone.proto.userdata.ClientVersionPolicy
import org.openforis.collectone.proto.userdata.ClientVersionServiceServer
import org.openforis.collectone.proto.userdata.GetClientVersionPolicyRequest
import org.openforis.collectone.proto.userdata.GetClientVersionPolicyResponse
import org.openforis.collectone.proto.userdata.UpdateClientVersionPolicyRequest
import org.openforis.collectone.proto.userdata.UpdateClientVersionPolicyResponse

/**
 * System & Framework gRPC client (`client/grpc/ *Client`) bridging the Wire-generated Kotlin gRPC
 * services ([SurveyServiceServer], [OrganizationServiceServer], [LibraryServiceServer], and
 * [DataServiceServer]) into suspending unary RPCs.
 *
 * Synced resources use the `List*` RPCs in query mode (full syncs) and delta mode (`sync_token`),
 * as described in `docs/technical/sync-engine.md`. Catch-ups batch them with [syncChanges]: through
 * [syncService] when the service implements `SyncChanges`, and otherwise one `List*` call per scope
 * ([ListBackedSyncService]). Foreground freshness comes from polling.
 */
class CollectOneGrpcClient(
  val surveyService: SurveyServiceServer,
  val organizationService: OrganizationServiceServer,
  val libraryService: LibraryServiceServer,
  val dataService: DataServiceServer,
  val geoDataService: GeoDataServiceServer? = null,
  /** `SyncService`, or null to answer [syncChanges] with the `List*` RPCs. */
  val syncService: SyncServiceServer? = null,
  /** `ClientVersionService`, or null when the service doesn't expose version policies. */
  val clientVersionService: ClientVersionServiceServer? = null,
  /** `FeedbackService`, or null when the service doesn't accept in-app feedback. */
  val feedbackService: FeedbackServiceServer? = null,
) {
  // ---------------------------------------------------------------------------
  // SyncService RPCs
  // ---------------------------------------------------------------------------

  /** Answers `SyncChanges` with one `List*` call per scope, for services without `SyncService`. */
  private val listBackedSyncService =
    ListBackedSyncService(
      surveyService = surveyService,
      organizationService = organizationService,
      libraryService = libraryService,
      dataService = dataService,
      scopeErrorCode = { (it as? GrpcWebException)?.status },
    )

  /** False once the service answered `SyncChanges` with `UNIMPLEMENTED` (an older deployment). */
  private var isSyncChangesSupported = syncService != null

  /**
   * Catches up several sync scopes in one `SyncChanges` call, or, when the service doesn't
   * implement it, with one `List*` call per scope (same tokens, same results).
   */
  suspend fun syncChanges(request: SyncChangesRequest): SyncChangesResponse {
    val service = syncService
    if (service != null && isSyncChangesSupported) {
      try {
        return service.SyncChanges(request)
      } catch (e: GrpcWebException) {
        if (e.status != GrpcWebTransport.UNIMPLEMENTED) throw e
        isSyncChangesSupported = false
      }
    }
    return listBackedSyncService.SyncChanges(request)
  }

  // ---------------------------------------------------------------------------
  // OrganizationService RPCs
  // ---------------------------------------------------------------------------

  suspend fun getOrganization(request: GetOrganizationRequest): GetOrganizationResponse =
    organizationService.GetOrganization(request)

  suspend fun listOrganizations(request: ListOrganizationsRequest): ListOrganizationsResponse =
    organizationService.ListOrganizations(request)

  suspend fun mutateOrganization(request: MutateOrganizationRequest): MutateOrganizationResponse =
    organizationService.MutateOrganization(request)

  suspend fun joinOrganization(request: JoinOrganizationRequest): JoinOrganizationResponse =
    organizationService.JoinOrganization(request)

  // ---------------------------------------------------------------------------
  // LibraryService RPCs
  // ---------------------------------------------------------------------------

  suspend fun listLibraries(request: ListLibrariesRequest): ListLibrariesResponse =
    libraryService.ListLibraries(request)

  suspend fun mutateLibrary(request: MutateLibraryRequest): MutateLibraryResponse =
    libraryService.MutateLibrary(request)

  // ---------------------------------------------------------------------------
  // SurveyService RPCs
  // ---------------------------------------------------------------------------

  suspend fun listSurveyOverviews(
    request: ListSurveyOverviewsRequest
  ): ListSurveyOverviewsResponse = surveyService.ListSurveyOverviews(request)

  suspend fun batchGetSurveyOverviews(
    request: BatchGetSurveyOverviewsRequest
  ): BatchGetSurveyOverviewsResponse = surveyService.BatchGetSurveyOverviews(request)

  suspend fun searchPublicSurveys(
    request: SearchPublicSurveysRequest
  ): SearchPublicSurveysResponse = surveyService.SearchPublicSurveys(request)

  suspend fun getSurvey(request: GetSurveyRequest): GetSurveyResponse =
    surveyService.GetSurvey(request)

  suspend fun mutateSurvey(request: MutateSurveyRequest): MutateSurveyResponse =
    surveyService.MutateSurvey(request)

  suspend fun acceptSurveyInvite(request: AcceptSurveyInviteRequest): AcceptSurveyInviteResponse =
    surveyService.AcceptSurveyInvite(request)

  // ---------------------------------------------------------------------------
  // DataService RPCs
  // ---------------------------------------------------------------------------

  suspend fun getEntity(request: GetEntityRequest): GetEntityResponse =
    dataService.GetEntity(request)

  suspend fun listEntities(request: ListEntitiesRequest): ListEntitiesResponse =
    dataService.ListEntities(request)

  suspend fun getSubmission(request: GetSubmissionRequest): GetSubmissionResponse =
    dataService.GetSubmission(request)

  suspend fun listSubmissions(request: ListSubmissionsRequest): ListSubmissionsResponse =
    dataService.ListSubmissions(request)

  suspend fun mutateData(request: MutateDataRequest): MutateDataResponse =
    dataService.MutateData(request)

  suspend fun prepareMediaUpload(request: PrepareMediaUploadRequest): PrepareMediaUploadResponse =
    dataService.PrepareMediaUpload(request)

  suspend fun getMediaDownloadUrl(
    request: GetMediaDownloadUrlRequest
  ): GetMediaDownloadUrlResponse = dataService.GetMediaDownloadUrl(request)

  suspend fun recordImpactEvents(request: RecordImpactEventsRequest): RecordImpactEventsResponse =
    dataService.RecordImpactEvents(request)

  suspend fun listPlaces(request: ListPlacesRequest): ListPlacesResponse =
    dataService.ListPlaces(request)

  suspend fun listMutationLogs(request: ListMutationLogsRequest): ListMutationLogsResponse =
    dataService.ListMutationLogs(request)

  suspend fun getAppliedMutations(
    request: GetAppliedMutationsRequest
  ): GetAppliedMutationsResponse = dataService.GetAppliedMutations(request)

  // ---------------------------------------------------------------------------
  // GeoDataService RPCs
  // ---------------------------------------------------------------------------

  suspend fun getOverlayTileUrl(request: GetOverlayTileUrlRequest): GetOverlayTileUrlResponse =
    checkNotNull(geoDataService) { "GeoDataService not configured" }.GetOverlayTileUrl(request)

  suspend fun getPlotStatistics(request: GetPlotStatisticsRequest): GetPlotStatisticsResponse =
    checkNotNull(geoDataService) { "GeoDataService not configured" }.GetPlotStatistics(request)

  suspend fun getPlotTimeSeries(request: GetPlotTimeSeriesRequest): GetPlotTimeSeriesResponse =
    checkNotNull(geoDataService) { "GeoDataService not configured" }.GetPlotTimeSeries(request)

  suspend fun getSceneTileUrl(request: GetSceneTileUrlRequest): GetSceneTileUrlResponse =
    checkNotNull(geoDataService) { "GeoDataService not configured" }.GetSceneTileUrl(request)

  // ---------------------------------------------------------------------------
  // ClientVersionService RPCs
  // ---------------------------------------------------------------------------

  suspend fun getClientVersionPolicy(
    request: GetClientVersionPolicyRequest
  ): GetClientVersionPolicyResponse =
    clientVersionService?.GetClientVersionPolicy(request)
      ?: GetClientVersionPolicyResponse(policy = ClientVersionPolicy())

  suspend fun updateClientVersionPolicy(
    request: UpdateClientVersionPolicyRequest
  ): UpdateClientVersionPolicyResponse =
    checkNotNull(clientVersionService) { "ClientVersionService not configured" }
      .UpdateClientVersionPolicy(request)

  // ---------------------------------------------------------------------------
  // FeedbackService RPCs
  // ---------------------------------------------------------------------------

  suspend fun submitFeedback(request: SubmitFeedbackRequest): SubmitFeedbackResponse =
    checkNotNull(feedbackService) { "FeedbackService not configured" }.SubmitFeedback(request)

  suspend fun prepareFeedbackMediaUpload(
    request: PrepareFeedbackMediaUploadRequest
  ): PrepareFeedbackMediaUploadResponse =
    checkNotNull(feedbackService) { "FeedbackService not configured" }
      .PrepareFeedbackMediaUpload(request)

  suspend fun listFeedback(request: ListFeedbackRequest): ListFeedbackResponse =
    checkNotNull(feedbackService) { "FeedbackService not configured" }.ListFeedback(request)

  suspend fun updateFeedbackReview(
    request: UpdateFeedbackReviewRequest
  ): UpdateFeedbackReviewResponse =
    checkNotNull(feedbackService) { "FeedbackService not configured" }.UpdateFeedbackReview(request)
}
