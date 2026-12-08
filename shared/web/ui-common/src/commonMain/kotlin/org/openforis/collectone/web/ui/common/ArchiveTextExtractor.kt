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
 * Plain text files are decoded as UTF-8. ZIP-based archives — Collect Earth `.cep` projects,
 * `.cep.zip` bundles containing nested `.cep`/`.zip` projects, or `.kmz`/`.zip` files containing
 * XML, KML, GeoJSON, or CSV payloads — are inspected via [ZipArchiveReader] and decompressed using
 * the caller's [RawDeflateDecompressor].
 */
internal object ArchiveTextExtractor {
  private const val MAX_CSV_PREVIEW_LINES: Int = 155
  private const val PROJECT_SEPARATOR: String = "\n<!--COLLECT_EARTH_PROJECT_SEPARATOR-->\n"
  private const val MACOSX_PREFIX: String = "__MACOSX/"

  private val csvPropertyRegex = Regex("""^csv\s*=\s*(.+)$""", RegexOption.MULTILINE)
  private val projectPathPrefixRegex = Regex("""^\$\{project_path\}/?""")
  private val lineBreakRegex = Regex("""\r?\n""")
  private val fallbackTextExtensionRegex =
    Regex("""\.(xml|xhtml|kml|geojson|csv)$""", RegexOption.IGNORE_CASE)

  /**
   * Decodes [bytes] as UTF-8 text if plain text, or extracts embedded Collect Earth project XML
   * (with properties and plot CSV comments) or fallback text entries if [bytes] is a ZIP archive.
   */
  suspend fun extractText(
    fileName: String,
    bytes: ByteArray,
    inflateRaw: RawDeflateDecompressor,
  ): String {
    if (!ZipArchiveReader.isZipArchive(bytes)) return bytes.decodeToString()

    val topEntries = ZipArchiveReader.readEntries(bytes)
    return extractCepProject(topEntries, fileName, inflateRaw)
      ?: extractNestedProjects(topEntries, suffix = ".cep", inflateRaw = inflateRaw)
      ?: extractNestedProjects(topEntries, suffix = ".zip", inflateRaw = inflateRaw)
      ?: extractFallbackText(topEntries, inflateRaw)
      ?: ""
  }

  /**
   * Extracts a Collect Earth project from [entries] (IDM XML plus optional
   * `project_definition.properties` and sample plot CSV preview), or `null` when no IDM schema is
   * present.
   */
  internal suspend fun extractCepProject(
    entries: List<ZipEntry>,
    projectFileName: String,
    inflateRaw: RawDeflateDecompressor,
  ): String? {
    val valid = entries.filter { !it.name.startsWith(MACOSX_PREFIX) && !it.name.endsWith("/") }
    val idmEntry = findIdmEntry(valid) ?: return null
    val idmXml = decompressEntry(idmEntry, inflateRaw)?.decodeToString() ?: return null

    val propsEntry = valid.firstOrNull {
      it.name.lowercase().endsWith("project_definition.properties")
    }
    val propsText = propsEntry?.let { decompressEntry(it, inflateRaw)?.decodeToString() }.orEmpty()

    val csvEntry = findCsvEntry(valid, propsText)
    val csvPreview =
      csvEntry
        ?.let { decompressEntry(it, inflateRaw)?.decodeToString() }
        ?.split(lineBreakRegex)
        ?.take(MAX_CSV_PREVIEW_LINES)
        ?.joinToString("\n")
        .orEmpty()

    val baseName = projectFileName.substringAfterLast('/').ifEmpty { projectFileName }
    return buildString {
      append("<!--COLLECT_EARTH_FILE_NAME:").append(escapeXmlComment(baseName)).append("-->\n")
      append("<!--COLLECT_EARTH_PROPERTIES\n")
      append(escapeXmlComment(propsText))
      append("\n-->\n")
      append("<!--COLLECT_EARTH_PLOT_CSV\n")
      append(escapeXmlComment(csvPreview))
      append("\n-->\n")
      append(idmXml)
    }
  }

  private fun findIdmEntry(entries: List<ZipEntry>): ZipEntry? =
    entries.firstOrNull { it.name.lowercase().endsWith("placemark.idm.xml") }
      ?: entries.firstOrNull { it.name.lowercase().endsWith(".idm.xml") }
      ?: entries.firstOrNull {
        val lower = it.name.lowercase()
        lower == "idml.xml" || lower.endsWith("/idml.xml")
      }

  private fun findCsvEntry(entries: List<ZipEntry>, propsText: String): ZipEntry? {
    val csvRel =
      csvPropertyRegex
        .find(propsText)
        ?.groupValues
        ?.getOrNull(1)
        ?.trim()
        ?.replace(projectPathPrefixRegex, "")
    val fromProps = csvRel?.let { rel ->
      entries.firstOrNull { it.name == rel || it.name.endsWith("/$rel") }
    }
    return fromProps
      ?: entries.firstOrNull {
        val lower = it.name.lowercase()
        lower.startsWith("grid/") && lower.endsWith(".csv")
      }
      ?: entries.firstOrNull {
        val lower = it.name.lowercase()
        lower.endsWith(".csv") || lower.endsWith(".ced")
      }
  }

  private suspend fun extractNestedProjects(
    topEntries: List<ZipEntry>,
    suffix: String,
    inflateRaw: RawDeflateDecompressor,
  ): String? {
    val nestedEntries = topEntries.filter {
      !it.name.startsWith(MACOSX_PREFIX) && it.name.lowercase().endsWith(suffix)
    }
    val projects = mutableListOf<String>()
    for (entry in nestedEntries) {
      val nestedBytes = decompressEntry(entry, inflateRaw) ?: continue
      val innerEntries = ZipArchiveReader.readEntries(nestedBytes)
      extractCepProject(innerEntries, entry.name, inflateRaw)?.let(projects::add)
    }
    return if (projects.isNotEmpty()) projects.joinToString(PROJECT_SEPARATOR) else null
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

  private fun escapeXmlComment(text: String): String = text.replace("-->", "-- >")
}
