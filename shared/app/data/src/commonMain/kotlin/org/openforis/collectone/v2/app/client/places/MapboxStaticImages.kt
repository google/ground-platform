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
package org.openforis.collectone.v2.app.client.places

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round
import org.openforis.collectone.v2.app.domain.model.editor.SurveyAreaGeometry
import org.openforis.collectone.v2.app.domain.model.thumbnail.SurveyThumbnail
import org.openforis.collectone.v2.app.domain.model.thumbnail.SurveyThumbnailFeature
import org.openforis.collectone.v2.app.domain.model.thumbnail.SurveyThumbnailGenerator
import org.openforis.collectone.v2.app.domain.model.thumbnail.sampleEvenly
import org.openforis.collectone.v2.app.domain.model.thumbnail.sanitizeThumbnailBounds
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * Builds Mapbox Static Images API URLs (`mapbox/satellite-streets-v12`) for survey thumbnails: the
 * satellite image of a thumbnail's framed bounds with its map features drawn on top.
 */
object MapboxStaticImages {
  /** Mapbox Satellite Streets Static Images endpoint (satellite imagery + native place labels). */
  const val STYLE_BASE_URL: String =
    "https://api.mapbox.com/styles/v1/mapbox/satellite-streets-v12/static"

  const val MAX_IMAGE_PX: Int = 1280
  const val MAX_FEATURE_VERTICES: Int = 24

  /** Conservative ceiling below Mapbox's 8,192-character Static Images URL limit. */
  const val MAX_URL_LENGTH: Int = 7500

  /**
   * Deterministic Mapbox Static Images API URL (`mapbox/satellite-streets-v12`) for [thumbnail].
   *
   * Always frames the viewport using explicit `[west,south,east,north]` bounds (`6` decimals) and
   * never emits the survey area boundary ([SurveyThumbnail.areaParts]) in the GeoJSON overlay. When
   * [SurveyThumbnail.features] has valid map features, greedily encodes an RFC 7946
   * `FeatureCollection` (`Polygon`, `LineString`, and `Point` simplestyle features) while keeping
   * the full URL at or below [MAX_URL_LENGTH]. Omits `geojson(...)` when [SurveyThumbnail.features]
   * has no valid geometries.
   */
  fun url(
    thumbnail: SurveyThumbnail,
    accessToken: String,
    widthPx: Int = SurveyThumbnail.DEFAULT_STATIC_WIDTH_PX,
    heightPx: Int = SurveyThumbnail.DEFAULT_STATIC_HEIGHT_PX,
    highDpi: Boolean = true,
  ): String {
    val width = widthPx.coerceIn(1, MAX_IMAGE_PX)
    val height = heightPx.coerceIn(1, MAX_IMAGE_PX)
    val retina = if (highDpi) "@2x" else ""
    val encodedToken = MapboxStaticUrlEncoder.encodeComponent(accessToken.trim())
    val query = "attribution=false&logo=false&access_token=$encodedToken"

    val safeBounds = sanitizeThumbnailBounds(thumbnail.bounds)
    val west = MapboxStaticUrlEncoder.formatCoord(safeBounds.west, decimals = 6)
    val south = MapboxStaticUrlEncoder.formatCoord(safeBounds.south, decimals = 6)
    val east = MapboxStaticUrlEncoder.formatCoord(safeBounds.east, decimals = 6)
    val north = MapboxStaticUrlEncoder.formatCoord(safeBounds.north, decimals = 6)
    val viewportSuffix = "[$west,$south,$east,$north]/${width}x${height}$retina?$query"

    if (thumbnail.features.isNotEmpty()) {
      val geoJsonUrl =
        MapboxStaticUrlEncoder.buildGreedyFeatureCollectionUrl(
          baseUrl = STYLE_BASE_URL,
          viewportSuffix = viewportSuffix,
          features = thumbnail.features,
          bounds = safeBounds,
          maxUrlLength = MAX_URL_LENGTH,
        )
      if (geoJsonUrl != null) {
        return geoJsonUrl
      }
    }

    return "$STYLE_BASE_URL/$viewportSuffix"
  }
}

/** Compact RFC 7946 GeoJSON and RFC 3986 percent-encoding helpers for [MapboxStaticImages.url]. */
internal object MapboxStaticUrlEncoder {
  private const val HEX_DIGITS = "0123456789ABCDEF"
  private const val FEATURE_COLLECTION_PREFIX = """{"type":"FeatureCollection","features":["""
  private const val FEATURE_COLLECTION_SUFFIX = """]}"""
  private const val MIN_FEATURE_VIEWPORT_FRACTION = 0.022
  private const val MAX_VIEWPORT_SPAN_FOR_MIN_EXPANSION_DEG = 60.0
  private const val COMPACT_MULTIPOLYGON_THRESHOLD = 20
  private const val MAX_COMPACT_PLOT_VERTICES = 8

  /**
   * Greedily encodes [features] as an RFC 7946 `FeatureCollection` embedded in
   * `$baseUrl/geojson($encoded)/$viewportSuffix`, keeping the full URL `<= maxUrlLength`. When
   * [features] contains a dense grid of small polygons (`> 20` plots with `<= 8` vertices), groups
   * same-color polygons into compact `MultiPolygon` features and samples evenly across the grid so
   * the full spatial distribution fits within the URL budget. Returns `null` when zero valid
   * features fit.
   */
  private data class CollectionUrlSpec(
    val baseUrl: String,
    val viewportSuffix: String,
    val encodedPrefix: String,
    val encodedSuffix: String,
    val encodedComma: String,
    val fixedUrlOverhead: Int,
    val maxUrlLength: Int,
  )

  fun buildGreedyFeatureCollectionUrl(
    baseUrl: String,
    viewportSuffix: String,
    features: List<SurveyThumbnailFeature>,
    bounds: LngLatBounds? = null,
    maxUrlLength: Int,
  ): String? {
    val encodedPrefix = encodeComponent(FEATURE_COLLECTION_PREFIX)
    val encodedSuffix = encodeComponent(FEATURE_COLLECTION_SUFFIX)
    val encodedComma = "%2C"
    val fixedUrlOverhead =
      baseUrl.length +
        "/geojson(".length +
        encodedPrefix.length +
        encodedSuffix.length +
        ")/".length +
        viewportSuffix.length
    val spec =
      CollectionUrlSpec(
        baseUrl = baseUrl,
        viewportSuffix = viewportSuffix,
        encodedPrefix = encodedPrefix,
        encodedSuffix = encodedSuffix,
        encodedComma = encodedComma,
        fixedUrlOverhead = fixedUrlOverhead,
        maxUrlLength = maxUrlLength,
      )

    val smallPolygonCount = features.count {
      it.type == GeometryType.POLYGON &&
        stripClosingVertex(it.vertices).size in 3..MAX_COMPACT_PLOT_VERTICES
    }
    val compactUrl =
      if (smallPolygonCount > COMPACT_MULTIPOLYGON_THRESHOLD) {
        buildBestCompactMultiPolygonUrl(spec = spec, features = features, bounds = bounds)
      } else {
        null
      }
    if (compactUrl != null) return compactUrl

    val acceptedEncodedFeatures =
      features
        .mapNotNull { feature ->
          buildFeatureGeoJsonOrNull(feature, bounds)?.let(::encodeComponent)
        }
        .takeIf { it.isNotEmpty() }
        ?.let { encoded ->
          selectFittingSubset(
            allEncodedFeatures = encoded,
            fixedUrlOverhead = fixedUrlOverhead,
            separatorLength = encodedComma.length,
            maxUrlLength = maxUrlLength,
          )
        }
        .orEmpty()

    return acceptedEncodedFeatures
      .takeIf { it.isNotEmpty() }
      ?.let {
        assembleCollectionUrl(
          baseUrl = baseUrl,
          viewportSuffix = viewportSuffix,
          encodedPrefix = encodedPrefix,
          encodedSuffix = encodedSuffix,
          encodedComma = encodedComma,
          encodedFeatures = it,
        )
      }
  }

  private fun buildBestCompactMultiPolygonUrl(
    spec: CollectionUrlSpec,
    features: List<SurveyThumbnailFeature>,
    bounds: LngLatBounds?,
  ): String? {
    var low = 1
    var high = features.size
    var bestEncodedFeatures: List<String>? = null

    while (low <= high) {
      val mid = (low + high) ushr 1
      val subset = features.sampleEvenly(mid)
      val encodedCandidate = buildCompactFeatureJsonList(subset, bounds).map(::encodeComponent)
      val totalLen =
        spec.fixedUrlOverhead +
          encodedCandidate.sumOf { it.length } +
          (encodedCandidate.size - 1).coerceAtLeast(0) * spec.encodedComma.length
      if (encodedCandidate.isNotEmpty() && totalLen <= spec.maxUrlLength) {
        bestEncodedFeatures = encodedCandidate
        low = mid + 1
      } else {
        high = mid - 1
      }
    }

    val accepted = bestEncodedFeatures ?: return null
    return assembleCollectionUrl(
      baseUrl = spec.baseUrl,
      viewportSuffix = spec.viewportSuffix,
      encodedPrefix = spec.encodedPrefix,
      encodedSuffix = spec.encodedSuffix,
      encodedComma = spec.encodedComma,
      encodedFeatures = accepted,
    )
  }

  private fun buildCompactFeatureJsonList(
    features: List<SurveyThumbnailFeature>,
    bounds: LngLatBounds?,
  ): List<String> {
    val result = mutableListOf<String>()
    val smallPolygonsByColor = LinkedHashMap<String, MutableList<List<Pair<String, String>>>>()

    for (feature in features) {
      val colorCss = formatColorCss(feature.colorHex)
      val isSmallPolygon =
        feature.type == GeometryType.POLYGON &&
          stripClosingVertex(feature.vertices).size in 3..MAX_COMPACT_PLOT_VERTICES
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

  private fun selectFittingSubset(
    allEncodedFeatures: List<String>,
    fixedUrlOverhead: Int,
    separatorLength: Int,
    maxUrlLength: Int,
  ): List<String> {
    fun fits(candidate: List<String>): Boolean {
      if (candidate.isEmpty()) return false
      val contentLen = candidate.sumOf { it.length } + (candidate.size - 1) * separatorLength
      return fixedUrlOverhead + contentLen <= maxUrlLength
    }
    if (fits(allEncodedFeatures)) return allEncodedFeatures

    var low = 1
    var high = allEncodedFeatures.size - 1
    var best: List<String> = emptyList()
    while (low <= high) {
      val mid = (low + high) ushr 1
      val candidate = allEncodedFeatures.sampleEvenly(mid)
      if (fits(candidate)) {
        best = candidate
        low = mid + 1
      } else {
        high = mid - 1
      }
    }
    return best
  }

  private fun assembleCollectionUrl(
    baseUrl: String,
    viewportSuffix: String,
    encodedPrefix: String,
    encodedSuffix: String,
    encodedComma: String,
    encodedFeatures: List<String>,
  ): String {
    val encodedFeaturesLength =
      encodedFeatures.sumOf { it.length } +
        (encodedFeatures.size - 1).coerceAtLeast(0) * encodedComma.length
    val encodedCollection =
      buildString(encodedPrefix.length + encodedFeaturesLength + encodedSuffix.length) {
        append(encodedPrefix)
        encodedFeatures.forEachIndexed { index, encoded ->
          if (index > 0) append(encodedComma)
          append(encoded)
        }
        append(encodedSuffix)
      }
    return "$baseUrl/geojson($encodedCollection)/$viewportSuffix"
  }

  internal fun buildFeatureGeoJsonOrNull(
    feature: SurveyThumbnailFeature,
    bounds: LngLatBounds? = null,
  ): String? {
    val colorCss = formatColorCss(feature.colorHex)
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
        SurveyAreaGeometry.displayParts(
            listOf(openVertices),
            maxVerticesPerPart = MapboxStaticImages.MAX_FEATURE_VERTICES,
          )
          .firstOrNull()
          ?.let { limitVertices(it, MapboxStaticImages.MAX_FEATURE_VERTICES) }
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

  private fun formatColorCss(colorHex: Long): String {
    val rgb = (colorHex and 0xFFFFFFL).toString(16).padStart(6, '0').lowercase()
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

  /**
   * Percent-encodes every byte outside RFC 3986 unreserved characters (`A-Za-z0-9-_.~`) so GeoJSON
   * punctuation (`[`, `]`, `{`, `}`, `"`, `:`, `,`, `#`, `(`, `)`, spaces) is safely embedded in a
   * Mapbox `geojson(...)` path overlay.
   */
  fun encodeComponent(value: String): String {
    val bytes = value.encodeToByteArray()
    val out = StringBuilder(bytes.size * 2)
    for (b in bytes) {
      val code = b.toInt() and 0xFF
      if (isUnreservedAscii(code)) {
        out.append(code.toChar())
      } else {
        out.append('%')
        out.append(HEX_DIGITS[code ushr 4])
        out.append(HEX_DIGITS[code and 0x0F])
      }
    }
    return out.toString()
  }

  private fun isUnreservedAscii(code: Int): Boolean =
    code in 'A'.code..'Z'.code ||
      code in 'a'.code..'z'.code ||
      code in '0'.code..'9'.code ||
      code == '-'.code ||
      code == '_'.code ||
      code == '.'.code ||
      code == '~'.code
}

private fun stripClosingVertex(ring: List<LatLng>): List<LatLng> =
  if (ring.size >= 2 && ring.first() == ring.last()) ring.dropLast(1) else ring
