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

import openforis.collectone.v1.survey.GetOrganizationRequest
import openforis.collectone.v1.survey.GetOrganizationResponse
import openforis.collectone.v1.survey.JoinOrganizationRequest
import openforis.collectone.v1.survey.JoinOrganizationResponse
import openforis.collectone.v1.survey.ListOrganizationsRequest
import openforis.collectone.v1.survey.ListOrganizationsResponse
import openforis.collectone.v1.survey.MutateOrganizationRequest
import openforis.collectone.v1.survey.MutateOrganizationResponse
import openforis.collectone.v1.survey.OrganizationServiceServer
import openforis.collectone.v1.survey.SearchOrganizationsRequest
import openforis.collectone.v1.survey.SearchOrganizationsResponse
import org.openforis.collectone.v2.app.client.grpc.GrpcWebTransport

/**
 * [OrganizationServiceServer] that calls `openforis.collectone.v1.survey.OrganizationService` over
 * [GrpcWebTransport].
 */
class RemoteOrganizationService(private val transport: GrpcWebTransport) :
  OrganizationServiceServer {
  override suspend fun GetOrganization(request: GetOrganizationRequest): GetOrganizationResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.OrganizationService/GetOrganization",
      request,
      GetOrganizationRequest.ADAPTER,
      GetOrganizationResponse.ADAPTER,
    )

  override suspend fun SearchOrganizations(
    request: SearchOrganizationsRequest
  ): SearchOrganizationsResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.OrganizationService/SearchOrganizations",
      request,
      SearchOrganizationsRequest.ADAPTER,
      SearchOrganizationsResponse.ADAPTER,
    )

  override suspend fun ListOrganizations(
    request: ListOrganizationsRequest
  ): ListOrganizationsResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.OrganizationService/ListOrganizations",
      request,
      ListOrganizationsRequest.ADAPTER,
      ListOrganizationsResponse.ADAPTER,
    )

  override suspend fun MutateOrganization(
    request: MutateOrganizationRequest
  ): MutateOrganizationResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.OrganizationService/MutateOrganization",
      request,
      MutateOrganizationRequest.ADAPTER,
      MutateOrganizationResponse.ADAPTER,
    )

  override suspend fun JoinOrganization(
    request: JoinOrganizationRequest
  ): JoinOrganizationResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.OrganizationService/JoinOrganization",
      request,
      JoinOrganizationRequest.ADAPTER,
      JoinOrganizationResponse.ADAPTER,
    )
}
