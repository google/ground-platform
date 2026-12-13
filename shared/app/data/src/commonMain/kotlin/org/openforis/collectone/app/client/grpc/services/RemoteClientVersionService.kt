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
import org.openforis.collectone.proto.userdata.ClientVersionServiceServer
import org.openforis.collectone.proto.userdata.GetClientVersionPolicyRequest
import org.openforis.collectone.proto.userdata.GetClientVersionPolicyResponse
import org.openforis.collectone.proto.userdata.UpdateClientVersionPolicyRequest
import org.openforis.collectone.proto.userdata.UpdateClientVersionPolicyResponse

/**
 * [ClientVersionServiceServer] that calls `openforis.collectone.v1.userdata.ClientVersionService`
 * over [GrpcWebTransport].
 */
class RemoteClientVersionService(private val transport: GrpcWebTransport) :
  ClientVersionServiceServer {
  override suspend fun GetClientVersionPolicy(
    request: GetClientVersionPolicyRequest
  ): GetClientVersionPolicyResponse =
    transport.unary(
      "/openforis.collectone.v1.userdata.ClientVersionService/GetClientVersionPolicy",
      request,
      GetClientVersionPolicyRequest.ADAPTER,
      GetClientVersionPolicyResponse.ADAPTER,
    )

  override suspend fun UpdateClientVersionPolicy(
    request: UpdateClientVersionPolicyRequest
  ): UpdateClientVersionPolicyResponse =
    transport.unary(
      "/openforis.collectone.v1.userdata.ClientVersionService/UpdateClientVersionPolicy",
      request,
      UpdateClientVersionPolicyRequest.ADAPTER,
      UpdateClientVersionPolicyResponse.ADAPTER,
    )
}
