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
import org.openforis.collectone.proto.library.GetLibraryRequest
import org.openforis.collectone.proto.library.GetLibraryResponse
import org.openforis.collectone.proto.library.GetResolvedLibraryRequest
import org.openforis.collectone.proto.library.GetResolvedLibraryResponse
import org.openforis.collectone.proto.library.LibraryServiceServer
import org.openforis.collectone.proto.library.ListLibrariesRequest
import org.openforis.collectone.proto.library.ListLibrariesResponse
import org.openforis.collectone.proto.library.MutateLibraryRequest
import org.openforis.collectone.proto.library.MutateLibraryResponse
import org.openforis.collectone.proto.library.SearchConceptsRequest
import org.openforis.collectone.proto.library.SearchConceptsResponse

/**
 * [LibraryServiceServer] that calls `openforis.collectone.v1.library.LibraryService` over
 * [GrpcWebTransport].
 */
class RemoteLibraryService(private val transport: GrpcWebTransport) : LibraryServiceServer {
  override suspend fun GetLibrary(request: GetLibraryRequest): GetLibraryResponse =
    transport.unary(
      "/openforis.collectone.v1.library.LibraryService/GetLibrary",
      request,
      GetLibraryRequest.ADAPTER,
      GetLibraryResponse.ADAPTER,
    )

  override suspend fun GetResolvedLibrary(
    request: GetResolvedLibraryRequest
  ): GetResolvedLibraryResponse =
    transport.unary(
      "/openforis.collectone.v1.library.LibraryService/GetResolvedLibrary",
      request,
      GetResolvedLibraryRequest.ADAPTER,
      GetResolvedLibraryResponse.ADAPTER,
    )

  override suspend fun ListLibraries(request: ListLibrariesRequest): ListLibrariesResponse =
    transport.unary(
      "/openforis.collectone.v1.library.LibraryService/ListLibraries",
      request,
      ListLibrariesRequest.ADAPTER,
      ListLibrariesResponse.ADAPTER,
    )

  override suspend fun SearchConcepts(request: SearchConceptsRequest): SearchConceptsResponse =
    transport.unary(
      "/openforis.collectone.v1.library.LibraryService/SearchConcepts",
      request,
      SearchConceptsRequest.ADAPTER,
      SearchConceptsResponse.ADAPTER,
    )

  override suspend fun MutateLibrary(request: MutateLibraryRequest): MutateLibraryResponse =
    transport.unary(
      "/openforis.collectone.v1.library.LibraryService/MutateLibrary",
      request,
      MutateLibraryRequest.ADAPTER,
      MutateLibraryResponse.ADAPTER,
    )
}
