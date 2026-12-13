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
@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.openforis.collectone.balloon

import org.openforis.collectone.core.sync.GrpcWebFraming
import org.openforis.collectone.proto.data.MutateDataResponse

/** Outcome of decoding a binary `application/grpc-web+proto` response payload. */
sealed interface GrpcWebCallOutcome<out T> {
  data class Success<T>(val response: T) : GrpcWebCallOutcome<T>

  data class GrpcFailure(val grpcStatus: Int, val grpcMessage: String?) :
    GrpcWebCallOutcome<Nothing>
}

/** Parses a binary `application/grpc-web+proto` response body for `MutateData`. */
fun parseMutateDataGrpcWebResponse(
  bodyBytes: ByteArray,
  headerGrpcStatus: String? = null,
  headerGrpcMessage: String? = null,
): GrpcWebCallOutcome<MutateDataResponse> {
  if (headerGrpcStatus != null) {
    val code = headerGrpcStatus.toIntOrNull() ?: 2
    if (code != 0) {
      return GrpcWebCallOutcome.GrpcFailure(
        code,
        headerGrpcMessage?.let(GrpcWebFraming::percentDecode),
      )
    }
  }

  var offset = 0
  var decodedMessage: MutateDataResponse? = null
  var trailerStatus: Int? = headerGrpcStatus?.toIntOrNull()
  var trailerMessage: String? = headerGrpcMessage?.let(GrpcWebFraming::percentDecode)

  while (offset + 5 <= bodyBytes.size) {
    val flags = bodyBytes[offset].toInt() and 0xFF
    val length =
      ((bodyBytes[offset + 1].toInt() and 0xFF) shl 24) or
        ((bodyBytes[offset + 2].toInt() and 0xFF) shl 16) or
        ((bodyBytes[offset + 3].toInt() and 0xFF) shl 8) or
        (bodyBytes[offset + 4].toInt() and 0xFF)
    offset += 5
    if (length < 0 || offset + length > bodyBytes.size) break
    val payload = bodyBytes.copyOfRange(offset, offset + length)
    offset += length
    if ((flags and 0x80) != 0) {
      val trailers =
        payload
          .decodeToString()
          .split("\r\n", "\n")
          .filter { ':' in it }
          .associate { line ->
            line.substringBefore(':').trim().lowercase() to line.substringAfter(':').trim()
          }
      trailerStatus = trailers["grpc-status"]?.toIntOrNull() ?: 2
      trailerMessage = trailers["grpc-message"]?.let(GrpcWebFraming::percentDecode)
    } else {
      decodedMessage = MutateDataResponse.ADAPTER.decode(payload)
    }
  }

  val finalStatus = trailerStatus ?: if (decodedMessage != null) 0 else 2
  return when {
    finalStatus != 0 -> GrpcWebCallOutcome.GrpcFailure(finalStatus, trailerMessage)
    decodedMessage == null ->
      GrpcWebCallOutcome.GrpcFailure(2, "Empty MutateData response from server")
    else -> GrpcWebCallOutcome.Success(decodedMessage)
  }
}
