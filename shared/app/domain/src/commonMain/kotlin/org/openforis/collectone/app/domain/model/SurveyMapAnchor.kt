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

import kotlin.math.round
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.map.LatLng

/**
 * Where a survey sits on the real map: the frame of the map session's normalized survey coordinates
 * (`nx`, `ny` in `[0, 1]`, `y` down), in which the camera, the simulated GPS position, clustering,
 * and wayfinding work. Map features are stored in WGS 84 and projected into it.
 *
 * Derived at runtime from the survey's [SurveyArea] or its feature geometries, falling back to
 * [DEFAULT] when neither is available.
 */
data class SurveyMapAnchor(val center: LatLng, val zoom: Double, val label: String) {
  /** Geographic position of normalized survey coordinates. */
  fun toLatLng(nx: Double, ny: Double): LatLng =
    LatLng(
      latitude = center.latitude - (ny - 0.5) * SPAN_LATITUDE,
      longitude = center.longitude + (nx - 0.5) * SPAN_LONGITUDE,
    )

  /**
   * Normalized survey coordinates `(nx, ny)` of a geographic position; may fall outside `[0, 1]`.
   */
  fun toNormalized(point: LatLng): Pair<Double, Double> =
    (0.5 + (point.longitude - center.longitude) / SPAN_LONGITUDE) to
      (0.5 + (center.latitude - point.latitude) / SPAN_LATITUDE)

  /** [toNormalized] as floats, the precision of the map session's positions. */
  fun positionOf(point: LatLng): Pair<Float, Float> =
    toNormalized(point).let { (x, y) -> x.toFloat() to y.toFloat() }

  companion object {
    /** Degrees of longitude covered by the normalized `[0, 1]` survey width. */
    const val SPAN_LONGITUDE = 0.014

    /** Degrees of latitude covered by the normalized `[0, 1]` survey height. */
    const val SPAN_LATITUDE = 0.018

    /** Default zoom level matching the [SPAN_LONGITUDE] × [SPAN_LATITUDE] normalized map frame. */
    const val DEFAULT_ZOOM = 15.3

    /** Neutral fallback anchor when a survey has neither a [SurveyArea] nor feature geometry. */
    val DEFAULT: SurveyMapAnchor =
      SurveyMapAnchor(center = LatLng(0.0, 0.0), zoom = DEFAULT_ZOOM, label = "")

    /** Derives an anchor from [surveyArea], falling back to [DEFAULT] when absent. */
    fun fromSurveyArea(surveyArea: SurveyArea?, label: String = ""): SurveyMapAnchor =
      if (surveyArea != null) {
        SurveyMapAnchor(
          center = surveyArea.center,
          zoom = DEFAULT_ZOOM,
          label = label.ifBlank { surveyArea.name },
        )
      } else {
        if (label.isNotBlank()) DEFAULT.copy(label = label) else DEFAULT
      }

    /**
     * Derives an anchor from [survey]'s [SurveyArea], else the centroid of [entities]' WGS 84
     * geometries, else [DEFAULT].
     */
    fun fromSurvey(
      survey: SurveyPreviewItem?,
      entities: List<GeospatialEntityItem> = emptyList(),
    ): SurveyMapAnchor {
      survey?.surveyArea?.let {
        return fromSurveyArea(it, label = survey.location)
      }
      val points = entities.mapNotNull { it.position }
      if (points.isNotEmpty()) {
        return SurveyMapAnchor(
          center =
            LatLng(points.map { it.latitude }.average(), points.map { it.longitude }.average()),
          zoom = DEFAULT_ZOOM,
          label = survey?.location.orEmpty(),
        )
      }
      return fromSurveyArea(surveyArea = null, label = survey?.location.orEmpty())
    }
  }
}

/** Rounds to [decimals] places, e.g. for stable normalized coordinates. */
fun Double.roundTo(decimals: Int): Double {
  var factor = 1.0
  repeat(decimals) { factor *= 10 }
  return round(this * factor) / factor
}
