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
@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.openforis.collectone.v2.core.geo.io

/** The status symbol of a placemark and its place in the placemark's name. */
internal object KmlPlacemarkStatus {
  private val LEADING_STATUS_PREFIX_REGEX = Regex("""^[○◐✓!✕]\s+""")

  internal fun resolvePlacemarkStatusSymbol(
    status: String,
    markerSymbol: String,
  ): String {
    val cleanSymbol = markerSymbol.trim()
    if (cleanSymbol.isNotEmpty()) return cleanSymbol
    return when (status.trim().lowercase()) {
      "completed",
      "complete",
      "surveyed" -> "✓"
      "in progress",
      "in_progress" -> "◐"
      "needs review",
      "needs_review" -> "!"
      "flagged" -> "✕"
      "pending" -> "○"
      else -> ""
    }
  }

  internal fun stripLeadingStatusSymbol(title: String): String =
    title.trim().replaceFirst(LEADING_STATUS_PREFIX_REGEX, "").ifBlank { title.trim() }

  internal fun formatPlacemarkName(cleanTitle: String, statusSymbol: String): String =
    if (statusSymbol.isNotEmpty()) "$statusSymbol $cleanTitle" else cleanTitle
}
