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

import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.client.grpc.GrpcWebTransport

// Remote implementations of the Wire-generated user data service interfaces. Each method forwards
// to the method with the same name on the Collect One server (`server/`).
// `RemoteUserDataServicesTest` checks every path against the `@WireRpc` annotations.

/** Clients for every user data service, sharing one [GrpcWebTransport]. */
fun remoteUserDataGrpcClient(transport: GrpcWebTransport): CollectOneGrpcClient =
  CollectOneGrpcClient(
    surveyService = RemoteSurveyService(transport),
    organizationService = RemoteOrganizationService(transport),
    libraryService = RemoteLibraryService(transport),
    dataService = RemoteDataService(transport),
    geoDataService = RemoteGeoDataService(transport),
    syncService = RemoteSyncService(transport),
    clientVersionService = RemoteClientVersionService(transport),
    feedbackService = RemoteFeedbackService(transport),
  )
