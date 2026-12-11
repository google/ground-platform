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
package org.openforis.collectone.ui.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExifOrientationTest {

  @Test
  fun jpegApp1_littleEndian_readsAllEightOrientations() {
    for (tag in 1..8) {
      val jpeg = minimalJpegWithExif(orientation = tag, littleEndian = true)
      assertEquals(ExifOrientation.fromExifTag(tag), readExifOrientation(jpeg), "tag=$tag")
    }
  }

  @Test
  fun jpegApp1_bigEndian_readsOrientation() {
    val jpeg = minimalJpegWithExif(orientation = 6, littleEndian = false)
    assertEquals(ExifOrientation.ROTATE_90, readExifOrientation(jpeg))
    assertTrue(ExifOrientation.ROTATE_90.swapsDimensions)
    assertFalse(ExifOrientation.ROTATE_180.swapsDimensions)
  }

  @Test
  fun jpegApp1_afterApp0JfifSegment_readsOrientation() {
    val app0 = byteArrayOf(0xFF.toByte(), 0xE0.toByte(), 0x00, 0x04, 0x00, 0x00)
    val exif = minimalJpegWithExif(orientation = 8, littleEndian = true)
    // Splice APP0 right after SOI (first 2 bytes).
    val combined = exif.copyOfRange(0, 2) + app0 + exif.copyOfRange(2, exif.size)
    assertEquals(ExifOrientation.ROTATE_270, readExifOrientation(combined))
  }

  @Test
  fun webPExifChunk_readsOrientation() {
    val tiff = buildTiffWithOrientation(orientation = 6, littleEndian = true)
    val chunkHeader = "EXIF".encodeToByteArray() + int32Le(tiff.size)
    val paddedTiff = if (tiff.size % 2 == 1) tiff + byteArrayOf(0) else tiff
    val riffPayload = "WEBP".encodeToByteArray() + chunkHeader + paddedTiff
    val webp = "RIFF".encodeToByteArray() + int32Le(riffPayload.size) + riffPayload
    assertEquals(ExifOrientation.ROTATE_90, readExifOrientation(webp))
  }

  @Test
  fun pngExifChunk_readsOrientation() {
    val sig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    val tiff = buildTiffWithOrientation(orientation = 3, littleEndian = false)
    val chunk = int32Be(tiff.size) + "eXIf".encodeToByteArray() + tiff + ByteArray(4)
    val iend = int32Be(0) + "IEND".encodeToByteArray() + ByteArray(4)
    assertEquals(ExifOrientation.ROTATE_180, readExifOrientation(sig + chunk + iend))
  }

  @Test
  fun truncatedOrNonImageBytes_defaultToNormal() {
    assertEquals(ExifOrientation.NORMAL, readExifOrientation(ByteArray(0)))
    assertEquals(
      ExifOrientation.NORMAL,
      readExifOrientation(byteArrayOf(0xFF.toByte(), 0xD8.toByte())),
    )
    assertEquals(ExifOrientation.NORMAL, readExifOrientation("not an image".encodeToByteArray()))
    val jpeg = minimalJpegWithExif(orientation = 6, littleEndian = true)
    assertEquals(ExifOrientation.NORMAL, readExifOrientation(jpeg.copyOf(16)))
  }

  private fun minimalJpegWithExif(orientation: Int, littleEndian: Boolean): ByteArray {
    val tiff = buildTiffWithOrientation(orientation, littleEndian)
    val payload = "Exif\u0000\u0000".encodeToByteArray() + tiff
    val segLen = payload.size + 2
    return byteArrayOf(
      0xFF.toByte(),
      0xD8.toByte(),
      0xFF.toByte(),
      0xE1.toByte(),
      ((segLen shr 8) and 0xFF).toByte(),
      (segLen and 0xFF).toByte(),
    ) + payload + byteArrayOf(0xFF.toByte(), 0xD9.toByte())
  }

  private fun buildTiffWithOrientation(orientation: Int, littleEndian: Boolean): ByteArray {
    fun u16(v: Int): ByteArray =
      if (littleEndian) byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte())
      else byteArrayOf(((v shr 8) and 0xFF).toByte(), (v and 0xFF).toByte())

    fun u32(v: Int): ByteArray = if (littleEndian) int32Le(v) else int32Be(v)

    val byteOrder = (if (littleEndian) "II" else "MM").encodeToByteArray()
    // Header: byteOrder(2) + magic 42(2) + IFD0 offset 8(4)
    // IFD0: count 1(2) + entry [tag 0x0112(2), type SHORT 3(2), count 1(4), value(2)+pad(2)]
    return byteOrder +
      u16(0x002A) +
      u32(8) +
      u16(1) +
      u16(0x0112) +
      u16(3) +
      u32(1) +
      u16(orientation) +
      u16(0)
  }

  private fun int32Le(v: Int): ByteArray =
    byteArrayOf(
      (v and 0xFF).toByte(),
      ((v shr 8) and 0xFF).toByte(),
      ((v shr 16) and 0xFF).toByte(),
      ((v shr 24) and 0xFF).toByte(),
    )

  private fun int32Be(v: Int): ByteArray =
    byteArrayOf(
      ((v shr 24) and 0xFF).toByte(),
      ((v shr 16) and 0xFF).toByte(),
      ((v shr 8) and 0xFF).toByte(),
      (v and 0xFF).toByte(),
    )
}
