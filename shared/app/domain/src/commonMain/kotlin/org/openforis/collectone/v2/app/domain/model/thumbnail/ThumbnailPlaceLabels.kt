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
package org.openforis.collectone.v2.app.domain.model.thumbnail

import org.openforis.collectone.v2.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.v2.app.domain.model.editor.SurveyArea
import org.openforis.collectone.v2.app.domain.model.position
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.map.LngLatBounds

/** Chooses the place names a survey thumbnail labels. */
internal object ThumbnailPlaceLabels {
  /**
   * Seeded gazetteer coordinates used for client-side thumbnail place labeling when rendering the
   * offline Canvas fallback without a live Mapbox token.
   */
  private val MAPBOX_GAZETTEER_PLACES: List<SurveyThumbnailPlaceLabel> =
    listOf(
      SurveyThumbnailPlaceLabel("Othaya", LatLng(-0.4192, 36.9498)),
      SurveyThumbnailPlaceLabel("Karima Forest", LatLng(-0.4160, 36.9465)),
      SurveyThumbnailPlaceLabel("Iriaini", LatLng(-0.4238, 36.9478)),
      SurveyThumbnailPlaceLabel("Gura River", LatLng(-0.4215, 36.9535)),
      SurveyThumbnailPlaceLabel("Chinga Dam", LatLng(-0.4258, 36.9574)),
      SurveyThumbnailPlaceLabel("Nyeri", LatLng(-0.4148, 36.9510)),
      SurveyThumbnailPlaceLabel("Arusha", LatLng(-3.3869, 36.6830)),
      SurveyThumbnailPlaceLabel("Kumasi", LatLng(6.6885, -1.6244)),
      SurveyThumbnailPlaceLabel("Kakamega", LatLng(0.2827, 34.7519)),
      SurveyThumbnailPlaceLabel("Serengeti", LatLng(-2.3333, 34.8328)),
      SurveyThumbnailPlaceLabel("Pará", LatLng(-3.4653, -62.2159)),
      SurveyThumbnailPlaceLabel("Cần Thơ", LatLng(9.8249, 106.3422)),
      SurveyThumbnailPlaceLabel("Palangka Raya", LatLng(-2.2136, 113.9213)),
      SurveyThumbnailPlaceLabel("Sebangau", LatLng(-2.2185, 113.9160)),
    )

  /**
   * Resolves 1–2 concise place labels (`mapbox.places` gazetteer + survey area name) inside
   * [bounds] for rendering on the offline Canvas fallback.
   */
  internal fun resolvePlaceLabels(
    anchor: SurveyMapAnchor,
    surveyArea: SurveyArea?,
    bounds: LngLatBounds,
    center: LatLng,
  ): List<SurveyThumbnailPlaceLabel> {
    val inBounds = MAPBOX_GAZETTEER_PLACES.filter { place -> place.position in bounds }
    val chosen = mutableListOf<SurveyThumbnailPlaceLabel>()
    val areaShortName = surveyArea?.name?.substringBefore(',')?.trim()?.takeIf { it.isNotBlank() }
    if (areaShortName != null) {
      val matchingGazetteer = inBounds.firstOrNull {
        areaShortName.contains(it.name, ignoreCase = true) ||
          it.name.contains(areaShortName, ignoreCase = true)
      }
      if (matchingGazetteer != null) {
        chosen.add(matchingGazetteer)
      } else {
        val labelPos = if (surveyArea.center in bounds) surveyArea.center else center
        chosen.add(SurveyThumbnailPlaceLabel(name = areaShortName, position = labelPos))
      }
    }

    for (candidate in inBounds) {
      if (chosen.size >= SurveyThumbnailGenerator.MAX_PLACE_LABELS) break
      if (chosen.none { it.name.equals(candidate.name, ignoreCase = true) }) {
        chosen.add(candidate)
      }
    }

    if (chosen.isEmpty()) {
      val anchorName =
        anchor.label
          .substringBefore(" 0.")
          .substringBefore(" 1")
          .substringBefore(" 2")
          .substringBefore(" 3")
          .substringBefore(" 9")
          .trim()
          .ifBlank { "Survey Area" }
      chosen.add(SurveyThumbnailPlaceLabel(name = anchorName, position = center))
    }
    return chosen.take(SurveyThumbnailGenerator.MAX_PLACE_LABELS)
  }
}
