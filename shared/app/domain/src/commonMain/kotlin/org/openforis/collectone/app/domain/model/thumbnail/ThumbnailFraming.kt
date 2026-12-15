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
package org.openforis.collectone.app.domain.model.thumbnail

import kotlin.math.max
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.roundTo
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.LngLatBounds

/** Frames a survey thumbnail: the bounds it shows, around the features or the fallback anchor. */
internal object ThumbnailFraming {
  private const val BOUNDS_PADDING_FRACTION: Double = 0.14

  private const val FEATURE_BOUNDS_PADDING_FRACTION: Double = 0.18

  /** Framed thumbnail viewport: [bounds], [center], [zoom], and in-frame [features]. */
  internal data class FramedViewport(
    val bounds: LngLatBounds,
    val center: LatLng,
    val zoom: Double,
    val features: List<SurveyThumbnailFeature>,
  )

  internal fun frame(
    anchor: SurveyMapAnchor,
    features: List<SurveyThumbnailFeature>,
  ): FramedViewport {
    val featureVertices = features.flatMap { it.vertices }
    val bounds =
      if (featureVertices.isNotEmpty()) {
        rectangularBoundsOf(
          points = featureVertices,
          paddingFraction = FEATURE_BOUNDS_PADDING_FRACTION,
          minSpanDeg = SurveyThumbnailGenerator.MIN_FEATURE_FRAME_SPAN_DEG,
        )
      } else {
        rectangularBoundsOf(
          points = listOf(anchor.toLatLng(0.05, 0.14), anchor.toLatLng(0.95, 0.88)),
          paddingFraction = BOUNDS_PADDING_FRACTION,
          minSpanDeg = SurveyThumbnailGenerator.MIN_BOUNDS_SPAN_DEG,
        )
      }
    return FramedViewport(
      bounds = bounds,
      center = roundedCenterOf(bounds),
      zoom = WebMercatorThumbnailProjection.continuousZoomForBounds(bounds),
      features = if (featureVertices.isNotEmpty()) features else emptyList(),
    )
  }

  private fun rectangularBoundsOf(
    points: List<LatLng>,
    paddingFraction: Double,
    minSpanDeg: Double = SurveyThumbnailGenerator.MIN_BOUNDS_SPAN_DEG,
  ): LngLatBounds {
    val rawMinLat = points.minOf { it.latitude }
    val rawMaxLat = points.maxOf { it.latitude }
    val rawMinLng = points.minOf { it.longitude }
    val rawMaxLng = points.maxOf { it.longitude }

    val centerLat = (rawMinLat + rawMaxLat) / 2.0
    val centerLng = (rawMinLng + rawMaxLng) / 2.0
    val latSpan = max(rawMaxLat - rawMinLat, minSpanDeg)
    val lngSpan = max(rawMaxLng - rawMinLng, minSpanDeg)
    val halfLat = latSpan * (0.5 + paddingFraction)
    val halfLng = lngSpan * (0.5 + paddingFraction)

    return sanitizeThumbnailBounds(
      LngLatBounds(
        west = centerLng - halfLng,
        south = centerLat - halfLat,
        east = centerLng + halfLng,
        north = centerLat + halfLat,
      )
    )
  }

  private fun roundedCenterOf(bounds: LngLatBounds): LatLng =
    LatLng(
      latitude =
        bounds.center.latitude
          .coerceIn(
            -SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
            SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
          )
          .roundTo(6),
      longitude = bounds.center.longitude.coerceIn(-180.0, 180.0).roundTo(6),
    )
}
