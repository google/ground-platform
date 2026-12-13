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
import org.openforis.collectone.proto.survey.AcceptSurveyInviteRequest
import org.openforis.collectone.proto.survey.AcceptSurveyInviteResponse
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsResponse
import org.openforis.collectone.proto.survey.GetSurveyAclRequest
import org.openforis.collectone.proto.survey.GetSurveyAclResponse
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.GetSurveyResponse
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsResponse
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.MutateSurveyResponse
import org.openforis.collectone.proto.survey.SearchPublicSurveysRequest
import org.openforis.collectone.proto.survey.SearchPublicSurveysResponse
import org.openforis.collectone.proto.survey.SurveyServiceServer

/**
 * [SurveyServiceServer] that calls `openforis.collectone.v1.survey.SurveyService` over
 * [GrpcWebTransport].
 */
class RemoteSurveyService(private val transport: GrpcWebTransport) : SurveyServiceServer {
  override suspend fun ListSurveyOverviews(
    request: ListSurveyOverviewsRequest
  ): ListSurveyOverviewsResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.SurveyService/ListSurveyOverviews",
      request,
      ListSurveyOverviewsRequest.ADAPTER,
      ListSurveyOverviewsResponse.ADAPTER,
    )

  override suspend fun GetSurvey(request: GetSurveyRequest): GetSurveyResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.SurveyService/GetSurvey",
      request,
      GetSurveyRequest.ADAPTER,
      GetSurveyResponse.ADAPTER,
    )

  override suspend fun GetSurveyAcl(request: GetSurveyAclRequest): GetSurveyAclResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.SurveyService/GetSurveyAcl",
      request,
      GetSurveyAclRequest.ADAPTER,
      GetSurveyAclResponse.ADAPTER,
    )

  override suspend fun MutateSurvey(request: MutateSurveyRequest): MutateSurveyResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.SurveyService/MutateSurvey",
      request,
      MutateSurveyRequest.ADAPTER,
      MutateSurveyResponse.ADAPTER,
    )

  override suspend fun AcceptSurveyInvite(
    request: AcceptSurveyInviteRequest
  ): AcceptSurveyInviteResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.SurveyService/AcceptSurveyInvite",
      request,
      AcceptSurveyInviteRequest.ADAPTER,
      AcceptSurveyInviteResponse.ADAPTER,
    )

  override suspend fun BatchGetSurveyOverviews(
    request: BatchGetSurveyOverviewsRequest
  ): BatchGetSurveyOverviewsResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.SurveyService/BatchGetSurveyOverviews",
      request,
      BatchGetSurveyOverviewsRequest.ADAPTER,
      BatchGetSurveyOverviewsResponse.ADAPTER,
    )

  override suspend fun SearchPublicSurveys(
    request: SearchPublicSurveysRequest
  ): SearchPublicSurveysResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.SurveyService/SearchPublicSurveys",
      request,
      SearchPublicSurveysRequest.ADAPTER,
      SearchPublicSurveysResponse.ADAPTER,
    )
}
