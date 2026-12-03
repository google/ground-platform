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
package org.openforis.collectone.app.domain.usecase

import org.openforis.collectone.app.domain.model.PlaceKind
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.parsePlaceCoordinates
import org.openforis.collectone.app.domain.model.plainCoordinatesLabel

/**
 * Domain use case combining local survey place gazetteer search, raw GPS coordinate query parsing,
 * and remote Mapbox Places API results while respecting network connectivity (`isOnline`) rules.
 */
class SearchPlacesUseCase {
  operator fun invoke(
    query: String,
    isOnline: Boolean = true,
    localPlaces: List<SurveyPlaceItem>,
    remoteApiPlaces: List<SurveyPlaceItem>,
    surveyLocationLabel: String,
    surveyBaseLng: Double,
    surveyBaseLat: Double,
  ): List<SurveyPlaceItem> {
    if (!isOnline) {
      return emptyList()
    }
    val q = query.trim()
    if (!hasMinQueryLength(q)) return emptyList()
    val tokens = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val localMatched = localPlaces.filter { place ->
      place.matches(q) || (tokens.size > 1 && tokens.all { place.matches(it) })
    }
    val combined = LinkedHashMap<String, SurveyPlaceItem>()
    for (apiItem in remoteApiPlaces) {
      combined[apiItem.id] = apiItem
    }
    for (item in localMatched) {
      if (combined.values.none { it.name.equals(item.name, ignoreCase = true) }) {
        combined[item.id] = item
      }
    }
    val matched = combined.values.toList()
    val coordPlace =
      parseCoordinateQueryToPlace(
        query = q,
        surveyLocationLabel = surveyLocationLabel,
        surveyBaseLng = surveyBaseLng,
        surveyBaseLat = surveyBaseLat,
      )
    return if (coordPlace != null && matched.none { it.hasSameDisplayedPosition(coordPlace) }) {
      listOf(coordPlace) + matched
    } else {
      matched
    }
  }

  fun parseCoordinateQueryToPlace(
    query: String,
    surveyLocationLabel: String,
    surveyBaseLng: Double,
    surveyBaseLat: Double,
  ): SurveyPlaceItem? {
    val position = parsePlaceCoordinates(query) ?: return null
    val (lat, lng) = position
    val nx = (0.50f + ((lng - surveyBaseLng) / 0.014).toFloat()).coerceIn(0.05f, 0.95f)
    val ny = (0.50f + ((surveyBaseLat - lat) / 0.018).toFloat()).coerceIn(0.05f, 0.95f)
    return SurveyPlaceItem(
      id = "place-coord-query",
      name = plainCoordinatesLabel(position),
      categoryLabel = "",
      regionSubtitle = surveyLocationLabel,
      normalizedX = nx,
      normalizedY = ny,
      zoomDelta = 1.15f,
      position = position,
      kind = PlaceKind.COORDINATES,
    )
  }

  /** Whether this place and [other] show the same coordinates once rounded for display. */
  private fun SurveyPlaceItem.hasSameDisplayedPosition(other: SurveyPlaceItem): Boolean =
    plainCoordinatesLabel(position) == plainCoordinatesLabel(other.position)

  companion object {
    /** Minimum number of non-whitespace characters required before triggering a place search. */
    const val MIN_QUERY_NON_WHITESPACE_CHARS = 3

    /** Whether [query] has enough non-whitespace characters to search places. */
    fun hasMinQueryLength(query: String): Boolean =
      query.count { !it.isWhitespace() } >= MIN_QUERY_NON_WHITESPACE_CHARS
  }
}
