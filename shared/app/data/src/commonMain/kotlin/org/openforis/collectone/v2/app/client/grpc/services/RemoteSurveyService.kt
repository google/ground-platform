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

import openforis.collectone.v1.survey.AcceptSurveyInviteRequest
import openforis.collectone.v1.survey.AcceptSurveyInviteResponse
import openforis.collectone.v1.survey.BatchGetSurveyOverviewsRequest
import openforis.collectone.v1.survey.BatchGetSurveyOverviewsResponse
import openforis.collectone.v1.survey.GetSurveyAclRequest
import openforis.collectone.v1.survey.GetSurveyAclResponse
import openforis.collectone.v1.survey.GetSurveyRequest
import openforis.collectone.v1.survey.GetSurveyResponse
import openforis.collectone.v1.survey.ListSurveyOverviewsRequest
import openforis.collectone.v1.survey.ListSurveyOverviewsResponse
import openforis.collectone.v1.survey.MutateSurveyRequest
import openforis.collectone.v1.survey.MutateSurveyResponse
import openforis.collectone.v1.survey.SearchPublicSurveysRequest
import openforis.collectone.v1.survey.SearchPublicSurveysResponse
import openforis.collectone.v1.survey.SurveyServiceServer
import org.openforis.collectone.v2.app.client.grpc.GrpcWebTransport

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
