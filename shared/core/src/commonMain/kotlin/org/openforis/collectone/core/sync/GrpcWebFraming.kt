/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.sync

/**
 * Wire-format helpers of the gRPC-Web protocol (binary `application/grpc-web+proto`) that every
 * client calls the user data service over.
 */
public object GrpcWebFraming {
  /** Size of the header before each message: 1 flags byte and a 4-byte big-endian length. */
  public const val FRAME_HEADER_SIZE: Int = 5

  /** Flag bit of a frame that carries the trailers instead of a message. */
  public const val TRAILER_FLAG: Int = 0x80

  private const val HEX_RADIX = 16
  private const val PERCENT_ESCAPE_LENGTH = 3

  /** Prefixes [message] with the 5-byte gRPC frame header (uncompressed, big-endian length). */
  public fun frame(message: ByteArray, flags: Int = 0): ByteArray {
    val framed = ByteArray(FRAME_HEADER_SIZE + message.size)
    framed[0] = flags.toByte()
    framed[1] = (message.size ushr 24).toByte()
    framed[2] = (message.size ushr 16).toByte()
    framed[3] = (message.size ushr 8).toByte()
    framed[4] = message.size.toByte()
    message.copyInto(framed, destinationOffset = FRAME_HEADER_SIZE)
    return framed
  }

  /**
   * Decodes a percent-encoded value (UTF-8), such as a `grpc-message`, as the gRPC protocol
   * specifies. Only `%XX` escapes are decoded: a `+` stays a `+` (it means a space only in
   * `application/x-www-form-urlencoded` text), and a malformed escape is kept as written.
   */
  public fun percentDecode(value: String): String {
    if ('%' !in value) return value
    val bytes = ArrayList<Byte>(value.length)
    var i = 0
    while (i < value.length) {
      val hex =
        if (value[i] == '%' && i + 2 < value.length) {
          value.substring(i + 1, i + PERCENT_ESCAPE_LENGTH).toIntOrNull(HEX_RADIX)
        } else {
          null
        }
      if (hex != null) {
        bytes += hex.toByte()
        i += PERCENT_ESCAPE_LENGTH
      } else {
        bytes += value[i].toString().encodeToByteArray().toList()
        i++
      }
    }
    return bytes.toByteArray().decodeToString()
  }
}
