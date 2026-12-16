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
package org.openforis.collectone.app.client.places.staticimages

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round
import org.openforis.collectone.app.domain.model.editor.toLatLng
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailFeature
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailGenerator
import org.openforis.collectone.core.geo.GeoCoord
import org.openforis.collectone.core.geo.io.GeoSimplifier
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.LngLatBounds

/**
 * Compact RFC 7946 GeoJSON features for the overlay of a Mapbox static image: simplified geometries
 * with rounded coordinates.
 */
internal object MapboxStaticGeoJson {
  private const val MIN_FEATURE_VIEWPORT_FRACTION = 0.022

  private const val MAX_VIEWPORT_SPAN_FOR_MIN_EXPANSION_DEG = 60.0

  internal fun buildCompactFeatureJsonList(
    features: List<SurveyThumbnailFeature>,
    bounds: LngLatBounds?,
  ): List<String> {
    val result = mutableListOf<String>()
    val smallPolygonsByColor = LinkedHashMap<String, MutableList<List<Pair<String, String>>>>()

    for (feature in features) {
      val colorCss = formatColorCss(feature.colorArgb)
      val isSmallPolygon =
        feature.type == GeometryType.POLYGON &&
          stripClosingVertex(feature.vertices).size in
            3..MapboxStaticUrlEncoder.MAX_COMPACT_PLOT_VERTICES
      if (isSmallPolygon) {
        val scaledVertices = ensureMinGeographicSpan(feature.vertices, bounds)
        val openRing = simplifiedOpenPolygonRingOrNull(scaledVertices)
        if (openRing != null) {
          val closedRing = openRing + openRing.first()
          smallPolygonsByColor.getOrPut(colorCss) { mutableListOf() }.add(closedRing)
        }
      } else {
        buildFeatureGeoJsonOrNull(feature, bounds)?.let(result::add)
      }
    }

    for ((colorCss, closedRings) in smallPolygonsByColor) {
      if (closedRings.size == 1) {
        result.add(buildClosedRingPolygonFeature(closedRings.single(), colorCss))
      } else if (closedRings.size > 1) {
        result.add(buildMultiPolygonFeature(closedRings, colorCss))
      }
    }
    return result
  }

  internal fun buildFeatureGeoJsonOrNull(
    feature: SurveyThumbnailFeature,
    bounds: LngLatBounds? = null,
  ): String? {
    val colorCss = formatColorCss(feature.colorArgb)
    return when (feature.type) {
      GeometryType.POLYGON ->
        buildPolygonFeatureOrNull(ensureMinGeographicSpan(feature.vertices, bounds), colorCss)
      GeometryType.LINE_STRING ->
        buildLineFeatureOrNull(ensureMinGeographicSpan(feature.vertices, bounds), colorCss)
      GeometryType.POINT -> buildPointFeatureOrNull(feature.vertices, colorCss)
    }
  }

  private fun ensureMinGeographicSpan(
    vertices: List<LatLng>,
    bounds: LngLatBounds?,
  ): List<LatLng> {
    if (bounds == null || vertices.size < 2) return vertices
    val viewportSpan = max(bounds.east - bounds.west, bounds.north - bounds.south)
    if (
      !viewportSpan.isFinite() || viewportSpan !in 1e-4..MAX_VIEWPORT_SPAN_FOR_MIN_EXPANSION_DEG
    ) {
      return vertices
    }
    val minLat = vertices.minOf { it.latitude }
    val maxLat = vertices.maxOf { it.latitude }
    val minLng = vertices.minOf { it.longitude }
    val maxLng = vertices.maxOf { it.longitude }
    val featureSpan = max(maxLat - minLat, maxLng - minLng)
    val targetMinSpan = viewportSpan * MIN_FEATURE_VIEWPORT_FRACTION
    if (featureSpan <= 1e-7 || featureSpan >= targetMinSpan) return vertices

    val centerLat = (minLat + maxLat) / 2.0
    val centerLng = (minLng + maxLng) / 2.0
    val scale = targetMinSpan / featureSpan
    return vertices.map { v ->
      LatLng(
        latitude =
          (centerLat + (v.latitude - centerLat) * scale).coerceIn(
            -SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
            SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
          ),
        longitude = (centerLng + (v.longitude - centerLng) * scale).coerceIn(-180.0, 180.0),
      )
    }
  }

  private fun buildPolygonFeatureOrNull(vertices: List<LatLng>, colorCss: String): String? {
    val openRing = simplifiedOpenPolygonRingOrNull(vertices) ?: return null
    val closedRing = openRing + openRing.first()
    return buildClosedRingPolygonFeature(closedRing, colorCss)
  }

  private fun buildClosedRingPolygonFeature(
    closedRing: List<Pair<String, String>>,
    colorCss: String,
  ): String = buildString {
    append("""{"type":"Feature","properties":{"stroke":"""")
    append(colorCss)
    append("""","stroke-width":2,"stroke-opacity":0.95,"fill":"""")
    append(colorCss)
    append("""","fill-opacity":0.32},"geometry":{"type":"Polygon","coordinates":[""")
    appendCoordList(closedRing)
    append("""]}}""")
  }

  private fun buildMultiPolygonFeature(
    closedRings: List<List<Pair<String, String>>>,
    colorCss: String,
  ): String = buildString {
    append("""{"type":"Feature","properties":{"stroke":"""")
    append(colorCss)
    append("""","stroke-width":2,"stroke-opacity":0.95,"fill":"""")
    append(colorCss)
    append("""","fill-opacity":0.32},"geometry":{"type":"MultiPolygon","coordinates":[""")
    closedRings.forEachIndexed { index, ring ->
      if (index > 0) append(',')
      append('[')
      appendCoordList(ring)
      append(']')
    }
    append("""]}}""")
  }

  private fun simplifiedOpenPolygonRingOrNull(vertices: List<LatLng>): List<Pair<String, String>>? {
    val openVertices = stripClosingVertex(vertices)
    val simplified =
      if (openVertices.size >= 3) {
        val simplifiedRing =
          if (openVertices.size <= MapboxStaticImages.MAX_FEATURE_VERTICES) openVertices
          else
            GeoSimplifier.simplifyRingToMaxVertices(
                openVertices.map { GeoCoord(it.latitude, it.longitude) },
                MapboxStaticImages.MAX_FEATURE_VERTICES,
              )
              .map { it.toLatLng() }
        limitVertices(simplifiedRing, MapboxStaticImages.MAX_FEATURE_VERTICES)
      } else {
        null
      } ?: return null
    val distinctRounded = distinctRoundedCoords(simplified)
    if (distinctRounded.size >= 2 && distinctRounded.first() == distinctRounded.last()) {
      distinctRounded.removeAt(distinctRounded.lastIndex)
    }
    return distinctRounded.takeIf { it.size >= 3 }
  }

  private fun buildLineFeatureOrNull(vertices: List<LatLng>, colorCss: String): String? {
    if (vertices.size < 2) return null
    val simplified = limitVertices(vertices, MapboxStaticImages.MAX_FEATURE_VERTICES)
    val distinctRounded = distinctRoundedCoords(simplified)
    if (distinctRounded.size < 2) return null
    return buildString {
      append("""{"type":"Feature","properties":{"stroke":"""")
      append(colorCss)
      append(
        """","stroke-width":2.5,"stroke-opacity":0.95},"geometry":{"type":"LineString","coordinates":"""
      )
      appendCoordList(distinctRounded)
      append("""}}""")
    }
  }

  private fun buildPointFeatureOrNull(vertices: List<LatLng>, colorCss: String): String? {
    val first = vertices.firstOrNull() ?: return null
    val (lng, lat) = roundedLngLat(first)
    return buildString {
      append("""{"type":"Feature","properties":{"marker-size":"small","marker-color":"""")
      append(colorCss)
      append(""""},"geometry":{"type":"Point","coordinates":[""")
      append(lng)
      append(',')
      append(lat)
      append("""]}}""")
    }
  }

  private fun distinctRoundedCoords(vertices: List<LatLng>): MutableList<Pair<String, String>> {
    val distinct = mutableListOf<Pair<String, String>>()
    for (vertex in vertices) {
      val pair = roundedLngLat(vertex)
      if (distinct.lastOrNull() != pair) {
        distinct.add(pair)
      }
    }
    return distinct
  }

  private fun roundedLngLat(vertex: LatLng): Pair<String, String> =
    formatCoord(vertex.longitude.coerceIn(-180.0, 180.0), decimals = 5) to
      formatCoord(
        vertex.latitude.coerceIn(
          -SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
          SurveyThumbnailGenerator.MAX_THUMBNAIL_LAT,
        ),
        decimals = 5,
      )

  private fun limitVertices(vertices: List<LatLng>, maxVertices: Int): List<LatLng> {
    if (vertices.size <= maxVertices) return vertices
    if (maxVertices <= 1) return listOf(vertices.first())
    return List(maxVertices) { index ->
      val sourceIndex = ((index.toLong() * (vertices.size - 1)) / (maxVertices - 1)).toInt()
      vertices[sourceIndex]
    }
  }

  private fun formatColorCss(colorArgb: Long): String {
    val rgb = (colorArgb and 0xFFFFFFL).toString(16).padStart(6, '0').lowercase()
    return "#$rgb"
  }

  private fun StringBuilder.appendCoordList(coords: List<Pair<String, String>>) {
    append('[')
    coords.forEachIndexed { index, (lng, lat) ->
      if (index > 0) append(',')
      append('[')
      append(lng)
      append(',')
      append(lat)
      append(']')
    }
    append(']')
  }

  /**
   * Formats [value] rounded to at most [decimals] fractional digits without trailing zeros or `-0`.
   */
  fun formatCoord(value: Double, decimals: Int): String {
    if (!value.isFinite()) return "0"
    var factor = 1L
    repeat(decimals) { factor *= 10L }
    val scaled = round(abs(value) * factor).toLong()
    if (scaled == 0L) return "0"
    val whole = scaled / factor
    val frac = scaled % factor
    val sign = if (value < 0.0) "-" else ""
    if (frac == 0L || decimals == 0) return "$sign$whole"
    val fracTrimmed = frac.toString().padStart(decimals, '0').trimEnd('0')
    return "$sign$whole.$fracTrimmed"
  }
}

internal fun stripClosingVertex(ring: List<LatLng>): List<LatLng> =
  if (ring.size >= 2 && ring.first() == ring.last()) ring.dropLast(1) else ring
