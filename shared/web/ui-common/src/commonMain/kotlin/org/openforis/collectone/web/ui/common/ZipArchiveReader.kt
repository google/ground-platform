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

/** One entry parsed from a ZIP archive's central directory and local file header. */
internal class ZipEntry(
  val name: String,
  val compressionMethod: Int,
  val compressedData: ByteArray,
)

/**
 * Pure-Kotlin reader for ZIP archive headers and entry payloads.
 *
 * Parses the End of Central Directory (EOCD), Central Directory records, and Local File Headers so
 * callers can inspect archive contents and feed compressed entry payloads to a platform raw-DEFLATE
 * decompressor.
 */
internal object ZipArchiveReader {
  const val COMPRESSION_STORED: Int = 0
  const val COMPRESSION_DEFLATE: Int = 8

  private const val LOCAL_FILE_HEADER_SIG: Int = 0x04034b50
  private const val CENTRAL_DIR_HEADER_SIG: Int = 0x02014b50
  private const val EOCD_SIG: Int = 0x06054b50
  private const val EOCD_MIN_SIZE: Int = 22
  private const val EOCD_MAX_SEARCH_WINDOW: Int = 65_558
  private const val CENTRAL_DIR_FIXED_SIZE: Int = 46
  private const val LOCAL_HEADER_FIXED_SIZE: Int = 30

  /** Returns true when [bytes] starts with a ZIP local file header signature (`PK\x03\x04`). */
  fun isZipArchive(bytes: ByteArray): Boolean =
    bytes.size >= 4 && readInt32Le(bytes, 0) == LOCAL_FILE_HEADER_SIG

  /** Parses all well-formed entries from [bytes], or returns an empty list if not a valid ZIP. */
  fun readEntries(bytes: ByteArray): List<ZipEntry> {
    val eocdOffset = findEocdOffset(bytes)
    if (eocdOffset < 0) return emptyList()

    val entryCount = readUInt16Le(bytes, eocdOffset + 10)
    var pos = readUInt32LeAsLong(bytes, eocdOffset + 16)
    if (pos < 0L || pos > bytes.size.toLong()) return emptyList()

    val entries = ArrayList<ZipEntry>(entryCount)
    var parsedCount = 0
    while (parsedCount < entryCount) {
      val record = readCentralDirRecord(bytes, pos) ?: break
      pos = record.nextOffset
      parsedCount++
      record.entry?.let(entries::add)
    }
    return entries
  }

  private class CentralDirStep(val entry: ZipEntry?, val nextOffset: Long)

  private fun readCentralDirRecord(bytes: ByteArray, offset: Long): CentralDirStep? {
    val intPos = offset.toInt()
    if (
      intPos + CENTRAL_DIR_FIXED_SIZE > bytes.size ||
        readInt32Le(bytes, intPos) != CENTRAL_DIR_HEADER_SIG
    ) {
      return null
    }

    val method = readUInt16Le(bytes, intPos + 10)
    val compressedSize = readUInt32LeAsLong(bytes, intPos + 20)
    val nameLen = readUInt16Le(bytes, intPos + 28)
    val extraLen = readUInt16Le(bytes, intPos + 30)
    val commentLen = readUInt16Le(bytes, intPos + 32)
    val localOffset = readUInt32LeAsLong(bytes, intPos + 42)

    val nameStart = intPos + CENTRAL_DIR_FIXED_SIZE
    if (nameStart + nameLen > bytes.size) return null
    val name = bytes.copyOfRange(nameStart, nameStart + nameLen).decodeToString()
    val nextOffset = offset + CENTRAL_DIR_FIXED_SIZE + nameLen + extraLen + commentLen
    val entry = extractLocalEntry(bytes, name, method, compressedSize, localOffset)
    return CentralDirStep(entry, nextOffset)
  }

  private fun findEocdOffset(bytes: ByteArray): Int {
    if (bytes.size < EOCD_MIN_SIZE) return -1
    val minOffset = maxOf(0, bytes.size - EOCD_MAX_SEARCH_WINDOW)
    for (offset in bytes.size - EOCD_MIN_SIZE downTo minOffset) {
      if (readInt32Le(bytes, offset) == EOCD_SIG) return offset
    }
    return -1
  }

  private fun extractLocalEntry(
    bytes: ByteArray,
    name: String,
    method: Int,
    compressedSize: Long,
    localOffset: Long,
  ): ZipEntry? {
    if (localOffset < 0L || localOffset + LOCAL_HEADER_FIXED_SIZE > bytes.size.toLong()) {
      return null
    }
    val offset = localOffset.toInt()
    if (readInt32Le(bytes, offset) != LOCAL_FILE_HEADER_SIG) return null

    val localNameLen = readUInt16Le(bytes, offset + 26)
    val localExtraLen = readUInt16Le(bytes, offset + 28)
    val dataStart = offset.toLong() + LOCAL_HEADER_FIXED_SIZE + localNameLen + localExtraLen
    val dataEnd = dataStart + compressedSize
    if (compressedSize < 0L || dataStart < 0L || dataEnd > bytes.size.toLong()) return null

    return ZipEntry(
      name = name,
      compressionMethod = method,
      compressedData = bytes.copyOfRange(dataStart.toInt(), dataEnd.toInt()),
    )
  }

  private fun readUInt16Le(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

  private fun readInt32Le(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xFF) or
      ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
      ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
      ((bytes[offset + 3].toInt() and 0xFF) shl 24)

  private fun readUInt32LeAsLong(bytes: ByteArray, offset: Int): Long =
    readInt32Le(bytes, offset).toLong() and 0xFFFF_FFFFL
}
