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

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class GrpcWebFramingTest {
  @Test
  fun frame_prefixesFlagsAndBigEndianLength() {
    val message = ByteArray(0x0102) { it.toByte() }

    val framed = GrpcWebFraming.frame(message)

    assertEquals(GrpcWebFraming.FRAME_HEADER_SIZE + message.size, framed.size)
    assertContentEquals(byteArrayOf(0, 0, 0, 1, 2), framed.copyOfRange(0, 5))
    assertContentEquals(message, framed.copyOfRange(5, framed.size))
  }

  @Test
  fun frame_emptyMessage_isHeaderOnly() {
    assertContentEquals(byteArrayOf(0, 0, 0, 0, 0), GrpcWebFraming.frame(ByteArray(0)))
  }

  @Test
  fun frame_trailerFlag_setsHighBitOfFirstByte() {
    val framed = GrpcWebFraming.frame("grpc-status:0\r\n".encodeToByteArray(), flags = 0x80)

    assertEquals(GrpcWebFraming.TRAILER_FLAG, framed[0].toInt() and 0xFF)
    assertEquals(15, framed[4].toInt())
  }

  @Test
  fun percentDecode_decodesEscapesAsUtf8() {
    assertEquals("can't find it", GrpcWebFraming.percentDecode("can%27t%20find%20it"))
    assertEquals("café ✓", GrpcWebFraming.percentDecode("caf%C3%A9%20%E2%9C%93"))
  }

  @Test
  fun percentDecode_keepsPlusSignsAndUnescapedText() {
    assertEquals("a+b = c", GrpcWebFraming.percentDecode("a+b%20=%20c"))
    assertEquals("a+b", GrpcWebFraming.percentDecode("a+b"))
    assertEquals("", GrpcWebFraming.percentDecode(""))
  }

  @Test
  fun percentDecode_keepsMalformedEscapesAsWritten() {
    assertEquals("100%", GrpcWebFraming.percentDecode("100%"))
    assertEquals("%zz %4", GrpcWebFraming.percentDecode("%zz%20%4"))
  }

  @Test
  fun percentDecode_keepsUnescapedNonAsciiText() {
    assertEquals("é x", GrpcWebFraming.percentDecode("é%20x"))
  }
}
