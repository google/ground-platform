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
import org.openforis.collectone.proto.sync.SyncChangesRequest
import org.openforis.collectone.proto.sync.SyncChangesResponse
import org.openforis.collectone.proto.sync.SyncServiceServer

/**
 * [SyncServiceServer] that calls `openforis.collectone.v1.sync.SyncService` over
 * [GrpcWebTransport].
 */
class RemoteSyncService(private val transport: GrpcWebTransport) : SyncServiceServer {
  override suspend fun SyncChanges(request: SyncChangesRequest): SyncChangesResponse =
    transport.unary(
      "/openforis.collectone.v1.sync.SyncService/SyncChanges",
      request,
      SyncChangesRequest.ADAPTER,
      SyncChangesResponse.ADAPTER,
    )
}
