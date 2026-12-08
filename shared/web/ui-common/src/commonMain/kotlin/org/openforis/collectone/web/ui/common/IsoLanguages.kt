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

/**
 * An ISO 639-3 language descriptor.
 *
 * [id] is the 3-letter ISO 639-3 code (e.g. "eng", "swa", "fra"). [part1] is the 2-letter ISO 639-1
 * code if one exists (e.g. "en", "sw", "fr"), otherwise empty. [name] is the reference language
 * name (e.g. "English", "Swahili (macrolanguage)").
 */
data class IsoLanguage(
  val id: String,
  val part1: String,
  val name: String,
) {
  val code: String
    get() = part1.ifEmpty { id }

  val label: String
    get() = if (part1.isNotEmpty()) "$name ($part1 / $id)" else "$name ($id)"
}

/**
 * Complete catalog of ISO 639-3 languages with fast index lookups and search.
 *
 * Data is generated at build time from `src/commonMain/data/iso_languages.tsv`.
 *
 * Attribution: Derived from the official ISO 639-3 Code Set table published by SIL International
 * (the ISO 639-3 Registration Authority), available at
 * https://iso639-3.sil.org/code_tables/download_tables under the SIL ISO 639-3 code table terms of
 * use (see the download page for full terms).
 */
object IsoLanguages {
  val all: List<IsoLanguage> by lazy {
    ISO_LANGUAGE_CHUNKS.flatMap { chunk -> chunk.split('\n') }
      .mapNotNull { line ->
        if (line.isEmpty()) return@mapNotNull null
        val parts = line.split('\t')
        if (parts.size == 3) {
          IsoLanguage(id = parts[0], part1 = parts[1], name = parts[2])
        } else {
          null
        }
      }
      .sortedBy { it.name.lowercase() }
  }

  private val byCodeMap: Map<String, IsoLanguage> by lazy {
    val map = HashMap<String, IsoLanguage>(all.size * 2)
    for (lang in all) {
      map[lang.id.lowercase()] = lang
      if (lang.part1.isNotEmpty()) {
        map[lang.part1.lowercase()] = lang
      }
    }
    map
  }

  /**
   * Finds a language by its ISO 639-1 (2-letter) or ISO 639-3 (3-letter) code, case-insensitive.
   */
  fun findByCode(code: String): IsoLanguage? = byCodeMap[code.trim().lowercase()]

  /**
   * Filters languages matching [query] by name, 2-letter code, or 3-letter code. If [query] is
   * blank, returns the first [limit] languages (or common ones first).
   */
  fun search(query: String, limit: Int = 50): List<IsoLanguage> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return all.take(limit)
    val matches = ArrayList<IsoLanguage>()
    // Exact code match first
    findByCode(q)?.let { matches.add(it) }
    for (lang in all) {
      if (matches.size >= limit) break
      if (lang !in matches && lang.matchesQuery(q)) {
        matches.add(lang)
      }
    }
    return matches
  }

  private fun IsoLanguage.matchesQuery(q: String): Boolean =
    id.lowercase().startsWith(q) || part1.lowercase().startsWith(q) || name.lowercase().contains(q)
}
