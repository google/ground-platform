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

import openforis.collectone.v1.survey.GeoDataServiceServer
import openforis.collectone.v1.survey.GetOverlayTileUrlRequest
import openforis.collectone.v1.survey.GetOverlayTileUrlResponse
import openforis.collectone.v1.survey.GetPlotStatisticsRequest
import openforis.collectone.v1.survey.GetPlotStatisticsResponse
import openforis.collectone.v1.survey.GetPlotTimeSeriesRequest
import openforis.collectone.v1.survey.GetPlotTimeSeriesResponse
import openforis.collectone.v1.survey.GetSceneTileUrlRequest
import openforis.collectone.v1.survey.GetSceneTileUrlResponse
import org.openforis.collectone.v2.app.client.grpc.GrpcWebTransport

/**
 * [GeoDataServiceServer] that calls `openforis.collectone.v1.survey.GeoDataService` over
 * [GrpcWebTransport].
 */
class RemoteGeoDataService(private val transport: GrpcWebTransport) : GeoDataServiceServer {
  override suspend fun GetOverlayTileUrl(
    request: GetOverlayTileUrlRequest
  ): GetOverlayTileUrlResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.GeoDataService/GetOverlayTileUrl",
      request,
      GetOverlayTileUrlRequest.ADAPTER,
      GetOverlayTileUrlResponse.ADAPTER,
    )

  override suspend fun GetPlotStatistics(
    request: GetPlotStatisticsRequest
  ): GetPlotStatisticsResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.GeoDataService/GetPlotStatistics",
      request,
      GetPlotStatisticsRequest.ADAPTER,
      GetPlotStatisticsResponse.ADAPTER,
    )

  override suspend fun GetPlotTimeSeries(
    request: GetPlotTimeSeriesRequest
  ): GetPlotTimeSeriesResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.GeoDataService/GetPlotTimeSeries",
      request,
      GetPlotTimeSeriesRequest.ADAPTER,
      GetPlotTimeSeriesResponse.ADAPTER,
    )

  override suspend fun GetSceneTileUrl(request: GetSceneTileUrlRequest): GetSceneTileUrlResponse =
    transport.unary(
      "/openforis.collectone.v1.survey.GeoDataService/GetSceneTileUrl",
      request,
      GetSceneTileUrlRequest.ADAPTER,
      GetSceneTileUrlResponse.ADAPTER,
    )
}
