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

/** Raw-DEFLATE (RFC 1951, no zlib/gzip header) decompressor provided by the host platform. */
internal typealias RawDeflateDecompressor = suspend (ByteArray) -> ByteArray?

/**
 * Extracts text from a picked file's raw bytes.
 *
 * Plain text files are decoded as UTF-8. ZIP-based archives (`.kmz`/`.zip` files containing XML,
 * KML, GeoJSON, or CSV payloads) are inspected via [ZipArchiveReader] and decompressed using the
 * caller's [RawDeflateDecompressor].
 */
internal object ArchiveTextExtractor {
  private const val MACOSX_PREFIX: String = "__MACOSX/"

  private val fallbackTextExtensionRegex =
    Regex("""\.(xml|xhtml|kml|geojson|csv)$""", RegexOption.IGNORE_CASE)

  /**
   * Decodes [bytes] as UTF-8 text if plain text, or extracts the first text entry if [bytes] is a
   * ZIP archive.
   */
  suspend fun extractText(bytes: ByteArray, inflateRaw: RawDeflateDecompressor): String {
    if (!ZipArchiveReader.isZipArchive(bytes)) return bytes.decodeToString()

    val topEntries = ZipArchiveReader.readEntries(bytes)
    return extractFallbackText(topEntries, inflateRaw) ?: ""
  }

  private suspend fun extractFallbackText(
    topEntries: List<ZipEntry>,
    inflateRaw: RawDeflateDecompressor,
  ): String? {
    val fallbackEntry =
      topEntries.firstOrNull {
        !it.name.startsWith(MACOSX_PREFIX) && fallbackTextExtensionRegex.containsMatchIn(it.name)
      } ?: return null
    return decompressEntry(fallbackEntry, inflateRaw)?.decodeToString()
  }

  private suspend fun decompressEntry(
    entry: ZipEntry,
    inflateRaw: RawDeflateDecompressor,
  ): ByteArray? =
    when (entry.compressionMethod) {
      ZipArchiveReader.COMPRESSION_STORED -> entry.compressedData
      ZipArchiveReader.COMPRESSION_DEFLATE -> inflateRaw(entry.compressedData)
      else -> null
    }
}
