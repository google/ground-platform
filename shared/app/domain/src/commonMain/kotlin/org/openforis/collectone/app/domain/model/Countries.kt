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
package org.openforis.collectone.app.domain.model

import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.map.LatLng

/** A country or territory with an ISO 3166-1 alpha-2 [code] (e.g., `KE`) and English [name]. */
data class Country(val code: String, val name: String) {
  /** Default single-part [SurveyArea] covering this country's bounding box. */
  val surveyArea: SurveyArea
    get() = Countries.surveyAreaFor(this)
}

/**
 * The 249 officially assigned ISO 3166-1 alpha-2 codes with short English names, sorted by name.
 *
 * Data is generated at build time from `src/commonMain/data/countries.tsv`. Names follow common
 * English usage (as in the Unicode CLDR) rather than the formal ISO names, so they read naturally
 * in a picker; search also matches the code.
 */
object Countries {
  val all: List<Country> = COUNTRY_ENTRIES

  private val countriesByCode: Map<String, Country> = all.associateBy { it.code }

  /**
   * Trims and upper-cases [code], returning `null` when it's blank. Doesn't check that the code
   * exists; see [isValidCode].
   */
  fun normalizeCode(code: String?): String? = code?.trim()?.uppercase()?.ifEmpty { null }

  /** The country with [code] (case-insensitive, surrounding spaces ignored), or `null`. */
  fun byCode(code: String?): Country? = normalizeCode(code)?.let { countriesByCode[it] }

  /** Default [SurveyArea] for the country with [code], or `null` if [code] is blank or unknown. */
  fun surveyArea(code: String?): SurveyArea? = byCode(code)?.surveyArea

  /** Whether [code] is an assigned ISO 3166-1 alpha-2 code. */
  fun isValidCode(code: String?): Boolean = byCode(code) != null

  internal fun surveyAreaFor(country: Country): SurveyArea {
    val b = COUNTRY_BOUNDS_BY_CODE[country.code] ?: DEFAULT_BOUNDS
    val ring =
      listOf(
        LatLng(b.maxLat, b.minLng),
        LatLng(b.maxLat, b.maxLng),
        LatLng(b.minLat, b.maxLng),
        LatLng(b.minLat, b.minLng),
      )
    return SurveyArea(
      name = country.name,
      parts = listOf(ring),
    )
  }

  /**
   * Countries matching [query], for the searchable country picker. Matching ignores case and
   * accents (`cote` finds Côte d'Ivoire) and checks the code and the name, so `ke`, `Ken`, and
   * `Kenya (KE)` all find Kenya. Results are ranked: exact code, then name prefix, then word
   * prefix, then anywhere in `Name (CODE)`; ties keep alphabetical order. A blank [query] returns
   * [all].
   */
  fun search(query: String): List<Country> {
    val q = fold(query.trim())
    if (q.isEmpty()) return all
    return all
      .mapNotNull { country ->
        val name = fold(country.name)
        val rank =
          when {
            country.code.equals(q, ignoreCase = true) -> 0
            name.startsWith(q) -> 1
            name.split(' ', '-').any { it.startsWith(q) } -> 2
            fold("${country.name} (${country.code})").contains(q) -> 3
            else -> null
          }
        rank?.let { it to country }
      }
      .sortedBy { it.first }
      .map { it.second }
  }

  /** Lower-cases [text] and strips the accents that appear in [all]'s names. */
  private fun fold(text: String): String =
    text.lowercase().map { ACCENT_FOLDS[it] ?: it }.joinToString("")

  private val ACCENT_FOLDS =
    mapOf('å' to 'a', 'ã' to 'a', 'ç' to 'c', 'é' to 'e', 'í' to 'i', 'ô' to 'o', 'ü' to 'u')

  private val DEFAULT_BOUNDS = CountryBounds(-5.0, -5.0, 5.0, 5.0)
}
