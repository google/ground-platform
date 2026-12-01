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
package org.openforis.collectone.v2.app.client.grpc.services

import openforis.collectone.v1.data.AcquirePlotLockRequest
import openforis.collectone.v1.data.AcquirePlotLockResponse
import openforis.collectone.v1.data.DataServiceServer
import openforis.collectone.v1.data.GetAppliedMutationsRequest
import openforis.collectone.v1.data.GetAppliedMutationsResponse
import openforis.collectone.v1.data.GetEntityRequest
import openforis.collectone.v1.data.GetEntityResponse
import openforis.collectone.v1.data.GetImpactAggregatesRequest
import openforis.collectone.v1.data.GetImpactAggregatesResponse
import openforis.collectone.v1.data.GetMediaDownloadUrlRequest
import openforis.collectone.v1.data.GetMediaDownloadUrlResponse
import openforis.collectone.v1.data.GetSubmissionRequest
import openforis.collectone.v1.data.GetSubmissionResponse
import openforis.collectone.v1.data.ListAuditRecordsRequest
import openforis.collectone.v1.data.ListAuditRecordsResponse
import openforis.collectone.v1.data.ListEntitiesRequest
import openforis.collectone.v1.data.ListEntitiesResponse
import openforis.collectone.v1.data.ListEntityClustersRequest
import openforis.collectone.v1.data.ListEntityClustersResponse
import openforis.collectone.v1.data.ListImpactEventsRequest
import openforis.collectone.v1.data.ListImpactEventsResponse
import openforis.collectone.v1.data.ListMutationLogsRequest
import openforis.collectone.v1.data.ListMutationLogsResponse
import openforis.collectone.v1.data.ListPlacesRequest
import openforis.collectone.v1.data.ListPlacesResponse
import openforis.collectone.v1.data.ListSubmissionsRequest
import openforis.collectone.v1.data.ListSubmissionsResponse
import openforis.collectone.v1.data.MutateDataRequest
import openforis.collectone.v1.data.MutateDataResponse
import openforis.collectone.v1.data.PrepareMediaUploadRequest
import openforis.collectone.v1.data.PrepareMediaUploadResponse
import openforis.collectone.v1.data.RecordImpactEventsRequest
import openforis.collectone.v1.data.RecordImpactEventsResponse
import openforis.collectone.v1.data.ReleasePlotLockRequest
import openforis.collectone.v1.data.ReleasePlotLockResponse
import org.openforis.collectone.v2.app.client.grpc.GrpcWebTransport

/**
 * [DataServiceServer] that calls `openforis.collectone.v1.data.DataService` over
 * [GrpcWebTransport].
 */
class RemoteDataService(private val transport: GrpcWebTransport) : DataServiceServer {
  override suspend fun GetEntity(request: GetEntityRequest): GetEntityResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/GetEntity",
      request,
      GetEntityRequest.ADAPTER,
      GetEntityResponse.ADAPTER,
    )

  override suspend fun ListEntities(request: ListEntitiesRequest): ListEntitiesResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/ListEntities",
      request,
      ListEntitiesRequest.ADAPTER,
      ListEntitiesResponse.ADAPTER,
    )

  override suspend fun ListEntityClusters(
    request: ListEntityClustersRequest
  ): ListEntityClustersResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/ListEntityClusters",
      request,
      ListEntityClustersRequest.ADAPTER,
      ListEntityClustersResponse.ADAPTER,
    )

  override suspend fun GetSubmission(request: GetSubmissionRequest): GetSubmissionResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/GetSubmission",
      request,
      GetSubmissionRequest.ADAPTER,
      GetSubmissionResponse.ADAPTER,
    )

  override suspend fun ListSubmissions(request: ListSubmissionsRequest): ListSubmissionsResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/ListSubmissions",
      request,
      ListSubmissionsRequest.ADAPTER,
      ListSubmissionsResponse.ADAPTER,
    )

  override suspend fun MutateData(request: MutateDataRequest): MutateDataResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/MutateData",
      request,
      MutateDataRequest.ADAPTER,
      MutateDataResponse.ADAPTER,
    )

  override suspend fun AcquirePlotLock(request: AcquirePlotLockRequest): AcquirePlotLockResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/AcquirePlotLock",
      request,
      AcquirePlotLockRequest.ADAPTER,
      AcquirePlotLockResponse.ADAPTER,
    )

  override suspend fun ReleasePlotLock(request: ReleasePlotLockRequest): ReleasePlotLockResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/ReleasePlotLock",
      request,
      ReleasePlotLockRequest.ADAPTER,
      ReleasePlotLockResponse.ADAPTER,
    )

  override suspend fun PrepareMediaUpload(
    request: PrepareMediaUploadRequest
  ): PrepareMediaUploadResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/PrepareMediaUpload",
      request,
      PrepareMediaUploadRequest.ADAPTER,
      PrepareMediaUploadResponse.ADAPTER,
    )

  override suspend fun GetMediaDownloadUrl(
    request: GetMediaDownloadUrlRequest
  ): GetMediaDownloadUrlResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/GetMediaDownloadUrl",
      request,
      GetMediaDownloadUrlRequest.ADAPTER,
      GetMediaDownloadUrlResponse.ADAPTER,
    )

  override suspend fun RecordImpactEvents(
    request: RecordImpactEventsRequest
  ): RecordImpactEventsResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/RecordImpactEvents",
      request,
      RecordImpactEventsRequest.ADAPTER,
      RecordImpactEventsResponse.ADAPTER,
    )

  override suspend fun ListImpactEvents(
    request: ListImpactEventsRequest
  ): ListImpactEventsResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/ListImpactEvents",
      request,
      ListImpactEventsRequest.ADAPTER,
      ListImpactEventsResponse.ADAPTER,
    )

  override suspend fun GetImpactAggregates(
    request: GetImpactAggregatesRequest
  ): GetImpactAggregatesResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/GetImpactAggregates",
      request,
      GetImpactAggregatesRequest.ADAPTER,
      GetImpactAggregatesResponse.ADAPTER,
    )

  override suspend fun ListAuditRecords(
    request: ListAuditRecordsRequest
  ): ListAuditRecordsResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/ListAuditRecords",
      request,
      ListAuditRecordsRequest.ADAPTER,
      ListAuditRecordsResponse.ADAPTER,
    )

  override suspend fun ListPlaces(request: ListPlacesRequest): ListPlacesResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/ListPlaces",
      request,
      ListPlacesRequest.ADAPTER,
      ListPlacesResponse.ADAPTER,
    )

  override suspend fun ListMutationLogs(
    request: ListMutationLogsRequest
  ): ListMutationLogsResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/ListMutationLogs",
      request,
      ListMutationLogsRequest.ADAPTER,
      ListMutationLogsResponse.ADAPTER,
    )

  override suspend fun GetAppliedMutations(
    request: GetAppliedMutationsRequest
  ): GetAppliedMutationsResponse =
    transport.unary(
      "/openforis.collectone.v1.data.DataService/GetAppliedMutations",
      request,
      GetAppliedMutationsRequest.ADAPTER,
      GetAppliedMutationsResponse.ADAPTER,
    )
}
