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
package org.openforis.collectone.app.client.grpc.services

import org.openforis.collectone.app.client.grpc.GrpcWebTransport
import org.openforis.collectone.proto.data.AcquirePlotLockRequest
import org.openforis.collectone.proto.data.AcquirePlotLockResponse
import org.openforis.collectone.proto.data.DataServiceServer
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
import org.openforis.collectone.proto.data.PrepareMediaUploadRequest
import org.openforis.collectone.proto.data.PrepareMediaUploadResponse
import org.openforis.collectone.proto.data.RecordImpactEventsRequest
import org.openforis.collectone.proto.data.RecordImpactEventsResponse
import org.openforis.collectone.proto.data.ReleasePlotLockRequest
import org.openforis.collectone.proto.data.ReleasePlotLockResponse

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
