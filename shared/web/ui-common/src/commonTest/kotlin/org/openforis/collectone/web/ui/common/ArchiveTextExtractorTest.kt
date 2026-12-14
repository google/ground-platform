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
package org.openforis.collectone.web.ui.common

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArchiveTextExtractorTest {

  private val unsupportedDeflate: RawDeflateDecompressor = { null }

  @Test
  fun plainTextFile_isDecodedDirectlyAsUtf8() {
    val content = "id,name\n1,Baobab — café\n"
    val extracted = runSuspend {
      ArchiveTextExtractor.extractText(
        bytes = content.encodeToByteArray(),
        inflateRaw = unsupportedDeflate,
      )
    }

    assertFalse(ZipArchiveReader.isZipArchive(content.encodeToByteArray()))
    assertEquals(content, extracted)
  }

  @Test
  fun kmzFallback_extractsKmlEntryText() {
    val kml = "<kml><Document><name>Boundary</name></Document></kml>"
    val kmz =
      buildStoredZip(
        "__MACOSX/doc.kml" to "<ignored/>".encodeToByteArray(),
        "files/icon.png" to byteArrayOf(1, 2, 3),
        "doc.kml" to kml.encodeToByteArray(),
      )

    val extracted = runSuspend {
      ArchiveTextExtractor.extractText(
        bytes = kmz,
        inflateRaw = unsupportedDeflate,
      )
    }

    assertEquals(kml, extracted)
  }

  @Test
  fun deflatedEntry_delegatesToInjectedDecompressor() {
    val rawPayload = byteArrayOf(0x01, 0x02, 0x03)
    val zipBytes =
      buildZipWithMethod(
        entries = listOf(Triple("doc.geojson", ZipArchiveReader.COMPRESSION_DEFLATE, rawPayload))
      )

    var receivedPayload: ByteArray? = null
    val extracted = runSuspend {
      ArchiveTextExtractor.extractText(
        bytes = zipBytes,
        inflateRaw = { bytes ->
          receivedPayload = bytes
          """{"type":"FeatureCollection"}""".encodeToByteArray()
        },
      )
    }

    assertTrue(rawPayload.contentEquals(receivedPayload))
    assertEquals("""{"type":"FeatureCollection"}""", extracted)
  }

  @Test
  fun corruptZipHeaderWithoutEocd_returnsEmptyString() {
    val truncated = byteArrayOf(0x50, 0x4b, 0x03, 0x04, 0x00, 0x00)
    val extracted = runSuspend {
      ArchiveTextExtractor.extractText(
        bytes = truncated,
        inflateRaw = unsupportedDeflate,
      )
    }

    assertEquals("", extracted)
  }

  private fun buildStoredZip(vararg entries: Pair<String, ByteArray>): ByteArray =
    buildZipWithMethod(
      entries.map { (name, data) -> Triple(name, ZipArchiveReader.COMPRESSION_STORED, data) }
    )

  private fun buildZipWithMethod(entries: List<Triple<String, Int, ByteArray>>): ByteArray {
    val out = ArrayList<Byte>()
    val centralDir = ArrayList<Byte>()
    for ((name, method, data) in entries) {
      val nameBytes = name.encodeToByteArray()
      val localOffset = out.size

      // Local file header (30 bytes + name + data)
      out.writeInt32Le(0x04034b50)
      out.writeInt16Le(20) // version needed
      out.writeInt16Le(0) // flags
      out.writeInt16Le(method)
      out.writeInt16Le(0) // mod time
      out.writeInt16Le(0) // mod date
      out.writeInt32Le(0) // crc32
      out.writeInt32Le(data.size) // compressed size
      out.writeInt32Le(data.size) // uncompressed size
      out.writeInt16Le(nameBytes.size)
      out.writeInt16Le(0) // extra length
      out.addAll(nameBytes.toList())
      out.addAll(data.toList())

      // Central directory header (46 bytes + name)
      centralDir.writeInt32Le(0x02014b50)
      centralDir.writeInt16Le(20) // version made by
      centralDir.writeInt16Le(20) // version needed
      centralDir.writeInt16Le(0) // flags
      centralDir.writeInt16Le(method)
      centralDir.writeInt16Le(0) // mod time
      centralDir.writeInt16Le(0) // mod date
      centralDir.writeInt32Le(0) // crc32
      centralDir.writeInt32Le(data.size)
      centralDir.writeInt32Le(data.size)
      centralDir.writeInt16Le(nameBytes.size)
      centralDir.writeInt16Le(0) // extra len
      centralDir.writeInt16Le(0) // comment len
      centralDir.writeInt16Le(0) // disk number
      centralDir.writeInt16Le(0) // internal attrs
      centralDir.writeInt32Le(0) // external attrs
      centralDir.writeInt32Le(localOffset)
      centralDir.addAll(nameBytes.toList())
    }

    val cdOffset = out.size
    out.addAll(centralDir)

    // End of central directory (22 bytes)
    out.writeInt32Le(0x06054b50)
    out.writeInt16Le(0) // disk number
    out.writeInt16Le(0) // cd start disk
    out.writeInt16Le(entries.size)
    out.writeInt16Le(entries.size)
    out.writeInt32Le(centralDir.size)
    out.writeInt32Le(cdOffset)
    out.writeInt16Le(0) // comment len

    return out.toByteArray()
  }

  private fun MutableList<Byte>.writeInt16Le(value: Int) {
    add((value and 0xFF).toByte())
    add(((value ushr 8) and 0xFF).toByte())
  }

  private fun MutableList<Byte>.writeInt32Le(value: Int) {
    add((value and 0xFF).toByte())
    add(((value ushr 8) and 0xFF).toByte())
    add(((value ushr 16) and 0xFF).toByte())
    add(((value ushr 24) and 0xFF).toByte())
  }

  private fun <T> runSuspend(block: suspend () -> T): T {
    var outcome: Result<T>? = null
    block.startCoroutine(
      object : Continuation<T> {
        override val context = EmptyCoroutineContext

        override fun resumeWith(result: Result<T>) {
          outcome = result
        }
      }
    )
    return checkNotNull(outcome) { "Suspend block did not complete synchronously" }.getOrThrow()
  }
}
