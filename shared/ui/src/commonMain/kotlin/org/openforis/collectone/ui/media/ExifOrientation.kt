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

/**
 * EXIF orientation values (TIFF tag `0x0112`), describing how raw decoded pixels must be
 * transformed so an image appears upright.
 *
 * Both Android's `BitmapFactory` and Skia's `Image.makeFromEncoded` (used by Compose
 * Multiplatform's `decodeToImageBitmap`) decode raw stored sensor pixels without applying the EXIF
 * orientation tag. Reading the tag directly lets every target render camera photos upright while
 * keeping the original JPEG bytes and EXIF metadata intact.
 */
public enum class ExifOrientation(public val swapsDimensions: Boolean) {
  NORMAL(swapsDimensions = false),
  FLIP_HORIZONTAL(swapsDimensions = false),
  ROTATE_180(swapsDimensions = false),
  FLIP_VERTICAL(swapsDimensions = false),
  TRANSPOSE(swapsDimensions = true),
  ROTATE_90(swapsDimensions = true),
  TRANSVERSE(swapsDimensions = true),
  ROTATE_270(swapsDimensions = true);

  public companion object {
    public fun fromExifTag(value: Int): ExifOrientation =
      when (value) {
        EXIF_FLIP_HORIZONTAL -> FLIP_HORIZONTAL
        EXIF_ROTATE_180 -> ROTATE_180
        EXIF_FLIP_VERTICAL -> FLIP_VERTICAL
        EXIF_TRANSPOSE -> TRANSPOSE
        EXIF_ROTATE_90 -> ROTATE_90
        EXIF_TRANSVERSE -> TRANSVERSE
        EXIF_ROTATE_270 -> ROTATE_270
        else -> NORMAL
      }

    private const val EXIF_FLIP_HORIZONTAL = 2
    private const val EXIF_ROTATE_180 = 3
    private const val EXIF_FLIP_VERTICAL = 4
    private const val EXIF_TRANSPOSE = 5
    private const val EXIF_ROTATE_90 = 6
    private const val EXIF_TRANSVERSE = 7
    private const val EXIF_ROTATE_270 = 8
  }
}

/**
 * Reads the EXIF orientation tag from encoded JPEG, WebP, or PNG image bytes, returning
 * [ExifOrientation.NORMAL] when no orientation tag is present or the input cannot be parsed.
 */
public fun readExifOrientation(bytes: ByteArray): ExifOrientation =
  when {
    isJpeg(bytes) -> readJpegExifOrientation(bytes)
    isWebP(bytes) -> readWebPExifOrientation(bytes)
    isPng(bytes) -> readPngExifOrientation(bytes)
    else -> ExifOrientation.NORMAL
  }

private fun isJpeg(bytes: ByteArray): Boolean =
  bytes.size >= 2 && bytes.u8(0) == MARKER_PREFIX && bytes.u8(1) == JPEG_SOI

private fun isWebP(bytes: ByteArray): Boolean =
  bytes.size >= WEBP_HEADER_SIZE &&
    bytes.matchesAscii(0, "RIFF") &&
    bytes.matchesAscii(WEBP_FOURCC_OFFSET, "WEBP")

private fun isPng(bytes: ByteArray): Boolean =
  bytes.size >= PNG_SIGNATURE.size &&
    PNG_SIGNATURE.indices.all { i -> bytes.u8(i) == PNG_SIGNATURE[i] }

private class JpegStep(
  val nextOffset: Int,
  val orientation: ExifOrientation? = null,
  val stop: Boolean = false,
)

private fun readJpegExifOrientation(bytes: ByteArray): ExifOrientation {
  var offset = 2
  var result: ExifOrientation? = null
  var stop = false
  while (!stop && result == null && offset + 1 < bytes.size) {
    val step = stepJpegSegment(bytes, offset)
    offset = step.nextOffset
    result = step.orientation
    stop = step.stop
  }
  return result ?: ExifOrientation.NORMAL
}

private fun stepJpegSegment(bytes: ByteArray, offset: Int): JpegStep {
  val markerOffset = nextJpegMarkerOffset(bytes, offset)
  if (markerOffset >= bytes.size) return JpegStep(offset, stop = true)
  val marker = bytes.u8(markerOffset)
  val bodyOffset = markerOffset + 1
  return when {
    marker == JPEG_SOS || marker == JPEG_EOI -> JpegStep(offset, stop = true)
    isStandaloneJpegMarker(marker) -> JpegStep(bodyOffset)
    else -> readJpegPayloadSegment(bytes, marker, bodyOffset)
  }
}

private fun readJpegPayloadSegment(bytes: ByteArray, marker: Int, bodyOffset: Int): JpegStep {
  val segmentEnd = jpegSegmentEnd(bytes, bodyOffset) ?: return JpegStep(bodyOffset, stop = true)
  val payloadStart = bodyOffset + 2
  val orientation =
    if (marker == JPEG_APP1 && hasExifHeader(bytes, payloadStart, segmentEnd)) {
      readTiffOrientation(bytes, payloadStart + EXIF_HEADER_LENGTH, segmentEnd)
    } else {
      null
    }
  return JpegStep(nextOffset = segmentEnd, orientation = orientation)
}

private fun nextJpegMarkerOffset(bytes: ByteArray, start: Int): Int {
  var pos = start
  while (pos < bytes.size && bytes.u8(pos) != MARKER_PREFIX) pos++
  while (pos < bytes.size && bytes.u8(pos) == MARKER_PREFIX) pos++
  return pos
}

private fun jpegSegmentEnd(bytes: ByteArray, lengthOffset: Int): Int? {
  if (lengthOffset + 2 > bytes.size) return null
  val segmentLength = bytes.u16Be(lengthOffset)
  if (segmentLength < 2) return null
  return minOf(lengthOffset + segmentLength, bytes.size)
}

private fun isStandaloneJpegMarker(marker: Int): Boolean =
  marker == 0x00 || marker == 0x01 || marker in JPEG_RST0..JPEG_RST7

private fun readWebPExifOrientation(bytes: ByteArray): ExifOrientation {
  var offset = WEBP_HEADER_SIZE
  while (offset + RIFF_CHUNK_HEADER_SIZE <= bytes.size) {
    val chunkSize = bytes.u32Le(offset + FOURCC_LENGTH)
    val payloadStart = offset + RIFF_CHUNK_HEADER_SIZE
    val payloadEnd = minOf(payloadStart.toLong() + chunkSize, bytes.size.toLong()).toInt()
    if (bytes.matchesAscii(offset, "EXIF") && payloadEnd > payloadStart) {
      val tiffStart =
        if (hasExifHeader(bytes, payloadStart, payloadEnd)) {
          payloadStart + EXIF_HEADER_LENGTH
        } else {
          payloadStart
        }
      return readTiffOrientation(bytes, tiffStart, payloadEnd)
    }
    // RIFF chunks are padded to an even byte boundary.
    val paddedSize = chunkSize + (chunkSize and 1)
    val next = payloadStart.toLong() + paddedSize
    if (next <= offset || next > bytes.size) return ExifOrientation.NORMAL
    offset = next.toInt()
  }
  return ExifOrientation.NORMAL
}

private fun readPngExifOrientation(bytes: ByteArray): ExifOrientation {
  var offset = PNG_SIGNATURE.size
  var result: ExifOrientation? = null
  var done = false
  while (!done && result == null && offset + PNG_CHUNK_HEADER_SIZE <= bytes.size) {
    val length = bytes.u32Be(offset)
    val typeOffset = offset + FOURCC_LENGTH
    val payloadStart = offset + PNG_CHUNK_HEADER_SIZE
    val payloadEnd = minOf(payloadStart.toLong() + length, bytes.size.toLong()).toInt()
    val next = payloadStart.toLong() + length + PNG_CRC_SIZE
    when {
      bytes.matchesAscii(typeOffset, "eXIf") ->
        result = readTiffOrientation(bytes, payloadStart, payloadEnd)
      bytes.matchesAscii(typeOffset, "IEND") || next <= offset || next > bytes.size -> done = true
      else -> offset = next.toInt()
    }
  }
  return result ?: ExifOrientation.NORMAL
}

private fun hasExifHeader(bytes: ByteArray, start: Int, limit: Int): Boolean =
  start + EXIF_HEADER_LENGTH <= limit &&
    bytes.matchesAscii(start, "Exif") &&
    bytes.u8(start + FOURCC_LENGTH) == 0 &&
    bytes.u8(start + FOURCC_LENGTH + 1) == 0

private fun readTiffOrientation(bytes: ByteArray, tiffStart: Int, limit: Int): ExifOrientation {
  val littleEndian = readTiffByteOrder(bytes, tiffStart, limit) ?: return ExifOrientation.NORMAL
  val ifdOffset =
    readIfd0Offset(bytes, tiffStart, limit, littleEndian) ?: return ExifOrientation.NORMAL
  val entryCount = bytes.u16(ifdOffset, littleEndian)
  var entryPos = ifdOffset + 2
  var index = 0
  var result: ExifOrientation? = null
  while (result == null && index < entryCount && entryPos + TIFF_ENTRY_SIZE <= limit) {
    if (bytes.u16(entryPos, littleEndian) == TAG_ORIENTATION) {
      result =
        ExifOrientation.fromExifTag(bytes.u16(entryPos + TIFF_ENTRY_VALUE_OFFSET, littleEndian))
    }
    entryPos += TIFF_ENTRY_SIZE
    index++
  }
  return result ?: ExifOrientation.NORMAL
}

private fun readTiffByteOrder(bytes: ByteArray, tiffStart: Int, limit: Int): Boolean? =
  when {
    limit - tiffStart < TIFF_HEADER_SIZE -> null
    bytes.matchesAscii(tiffStart, "II") -> true
    bytes.matchesAscii(tiffStart, "MM") -> false
    else -> null
  }

private fun readIfd0Offset(
  bytes: ByteArray,
  tiffStart: Int,
  limit: Int,
  littleEndian: Boolean,
): Int? {
  if (bytes.u16(tiffStart + 2, littleEndian) != TIFF_MAGIC) return null
  val ifdOffsetLong = tiffStart.toLong() + bytes.u32(tiffStart + TIFF_IFD_OFFSET_POS, littleEndian)
  if (ifdOffsetLong < tiffStart || ifdOffsetLong + 2 > limit) return null
  return ifdOffsetLong.toInt()
}

private fun ByteArray.u8(offset: Int): Int = this[offset].toInt() and BYTE_MASK

private fun ByteArray.u16Be(offset: Int): Int = (u8(offset) shl BITS_PER_BYTE) or u8(offset + 1)

private fun ByteArray.u16Le(offset: Int): Int = u8(offset) or (u8(offset + 1) shl BITS_PER_BYTE)

private fun ByteArray.u16(offset: Int, littleEndian: Boolean): Int =
  if (littleEndian) u16Le(offset) else u16Be(offset)

private fun ByteArray.u32Be(offset: Int): Long =
  (u8(offset).toLong() shl SHIFT_24) or
    (u8(offset + 1).toLong() shl SHIFT_16) or
    (u8(offset + 2).toLong() shl BITS_PER_BYTE) or
    u8(offset + 3).toLong()

private fun ByteArray.u32Le(offset: Int): Long =
  u8(offset).toLong() or
    (u8(offset + 1).toLong() shl BITS_PER_BYTE) or
    (u8(offset + 2).toLong() shl SHIFT_16) or
    (u8(offset + 3).toLong() shl SHIFT_24)

private fun ByteArray.u32(offset: Int, littleEndian: Boolean): Long =
  if (littleEndian) u32Le(offset) else u32Be(offset)

private fun ByteArray.matchesAscii(offset: Int, ascii: String): Boolean {
  if (offset < 0 || offset + ascii.length > size) return false
  for (i in ascii.indices) {
    if (u8(offset + i) != ascii[i].code) return false
  }
  return true
}

private const val BYTE_MASK = 0xFF
private const val BITS_PER_BYTE = 8
private const val SHIFT_16 = 16
private const val SHIFT_24 = 24
private const val FOURCC_LENGTH = 4

private const val MARKER_PREFIX = 0xFF
private const val JPEG_SOI = 0xD8
private const val JPEG_EOI = 0xD9
private const val JPEG_SOS = 0xDA
private const val JPEG_APP1 = 0xE1
private const val JPEG_RST0 = 0xD0
private const val JPEG_RST7 = 0xD7

private const val WEBP_FOURCC_OFFSET = 8
private const val WEBP_HEADER_SIZE = 12
private const val RIFF_CHUNK_HEADER_SIZE = 8

private val PNG_SIGNATURE = intArrayOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
private const val PNG_CHUNK_HEADER_SIZE = 8
private const val PNG_CRC_SIZE = 4L

private const val EXIF_HEADER_LENGTH = 6
private const val TIFF_HEADER_SIZE = 8
private const val TIFF_MAGIC = 0x002A
private const val TIFF_IFD_OFFSET_POS = 4
private const val TIFF_ENTRY_SIZE = 12
private const val TIFF_ENTRY_VALUE_OFFSET = 8
private const val TAG_ORIENTATION = 0x0112
