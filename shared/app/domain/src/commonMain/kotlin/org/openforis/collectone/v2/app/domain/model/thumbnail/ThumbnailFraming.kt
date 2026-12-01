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

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import org.openforis.collectone.v2.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.v2.app.domain.model.editor.SurveyArea
import org.openforis.collectone.v2.app.domain.model.roundTo
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.map.LngLatBounds

/** Frames a survey thumbnail: the bounds it shows, around the survey area or the features. */
internal object ThumbnailFraming {
  private const val BOUNDS_PADDING_FRACTION: Double = 0.14

  private const val FEATURE_BOUNDS_PADDING_FRACTION: Double = 0.18

  private const val DEFAULT_SURVEY_AREA_ZOOM: Double = 12.5

  private const val HERO_ASPECT_HEIGHT_OVER_WIDTH: Double = 280.0 / 640.0

  /**
   * Frames the thumbnail around in-area map [features] (with [FEATURE_BOUNDS_PADDING_FRACTION] and
   * [SurveyThumbnailGenerator.MIN_FEATURE_FRAME_SPAN_DEG]) when present so plots, lines, and points
   * render at a legible neighborhood zoom. Filters [features] against [surveyArea] bounds first so
   * cross-region placeholder entities never distort another survey's viewport, and falls back to
   * [surveyArea] bounds or [anchor] when no in-area features exist.
   */
  internal data class FramedViewport(
    val areaParts: List<List<LatLng>>,
    val bounds: LngLatBounds,
    val center: LatLng,
    val zoom: Double,
    val features: List<SurveyThumbnailFeature>,
  )

  internal fun frameWithSurveyArea(
    surveyArea: SurveyArea,
    explicitParts: List<List<LatLng>>,
    features: List<SurveyThumbnailFeature>,
  ): FramedViewport {
    val effectiveZoom =
      (if (surveyArea.zoom.isFinite() && surveyArea.zoom > 0.0) surveyArea.zoom
        else DEFAULT_SURVEY_AREA_ZOOM)
        .coerceIn(2.0, 18.0)
    val areaBounds =
      if (explicitParts.isNotEmpty()) {
        rectangularBoundsOf(
          points = explicitParts.flatten(),
          paddingFraction = BOUNDS_PADDING_FRACTION,
          minSpanDeg = SurveyThumbnailGenerator.MIN_BOUNDS_SPAN_DEG,
        )
      } else {
        boundsAroundCenterAndZoom(surveyArea.center, effectiveZoom)
      }
    val inAreaFeatures = filterFeaturesInBounds(features, areaBounds)
    if (inAreaFeatures.isNotEmpty()) {
      val bounds =
        rectangularBoundsOf(
          points = inAreaFeatures.flatMap { it.vertices },
          paddingFraction = FEATURE_BOUNDS_PADDING_FRACTION,
          minSpanDeg = SurveyThumbnailGenerator.MIN_FEATURE_FRAME_SPAN_DEG,
        )
      return FramedViewport(
        areaParts = explicitParts,
        bounds = bounds,
        center = roundedCenterOf(bounds),
        zoom = WebMercatorThumbnailProjection.continuousZoomForBounds(bounds),
        features = inAreaFeatures,
      )
    }
    val center =
      if (explicitParts.isNotEmpty()) {
        roundedCenterOf(areaBounds)
      } else {
        LatLng(
          latitude =
            surveyArea.center.latitude
              .coerceIn(
                -SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
                SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
              )
              .roundTo(6),
          longitude = surveyArea.center.longitude.coerceIn(-180.0, 180.0).roundTo(6),
        )
      }
    val zoom =
      if (explicitParts.isNotEmpty()) {
        WebMercatorThumbnailProjection.continuousZoomForBounds(areaBounds)
      } else {
        (effectiveZoom * 100.0).roundToInt() / 100.0
      }
    return FramedViewport(
      areaParts = explicitParts,
      bounds = areaBounds,
      center = center,
      zoom = zoom,
      features = emptyList(),
    )
  }

  internal fun frameWithoutSurveyArea(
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
      areaParts = emptyList(),
      bounds = bounds,
      center = roundedCenterOf(bounds),
      zoom = WebMercatorThumbnailProjection.continuousZoomForBounds(bounds),
      features = if (featureVertices.isNotEmpty()) features else emptyList(),
    )
  }

  private fun filterFeaturesInBounds(
    features: List<SurveyThumbnailFeature>,
    bounds: LngLatBounds,
  ): List<SurveyThumbnailFeature> = features.filter { feature ->
    feature.vertices.any { vertex -> vertex in bounds }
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

  private fun boundsAroundCenterAndZoom(center: LatLng, zoom: Double): LngLatBounds {
    val clampedLat =
      center.latitude.coerceIn(
        -SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
        SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
      )
    val clampedLng = center.longitude.coerceIn(-180.0, 180.0)
    val lngSpan = max(450.0 / 2.0.pow(zoom), SurveyThumbnailGenerator.MIN_BOUNDS_SPAN_DEG)
    val cosLat = cos(clampedLat * PI / 180.0).coerceAtLeast(0.2)
    val latSpan =
      max(
        lngSpan * HERO_ASPECT_HEIGHT_OVER_WIDTH * cosLat,
        SurveyThumbnailGenerator.MIN_BOUNDS_SPAN_DEG,
      )
    return sanitizeThumbnailBounds(
      LngLatBounds(
        west = clampedLng - lngSpan / 2.0,
        south = clampedLat - latSpan / 2.0,
        east = clampedLng + lngSpan / 2.0,
        north = clampedLat + latSpan / 2.0,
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
