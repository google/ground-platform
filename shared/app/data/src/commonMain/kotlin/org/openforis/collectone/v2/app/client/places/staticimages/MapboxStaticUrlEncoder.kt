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
package org.openforis.collectone.v2.app.client.places.staticimages

import org.openforis.collectone.v2.app.domain.model.thumbnail.SurveyThumbnailFeature
import org.openforis.collectone.v2.app.domain.model.thumbnail.sampleEvenly
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.map.LngLatBounds

/** Compact RFC 7946 GeoJSON and RFC 3986 percent-encoding helpers for [MapboxStaticImages.url]. */
internal object MapboxStaticUrlEncoder {
  private const val HEX_DIGITS = "0123456789ABCDEF"

  private const val FEATURE_COLLECTION_PREFIX = """{"type":"FeatureCollection","features":["""

  private const val FEATURE_COLLECTION_SUFFIX = """]}"""

  private const val COMPACT_MULTIPOLYGON_THRESHOLD = 20

  internal const val MAX_COMPACT_PLOT_VERTICES = 8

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
          MapboxStaticGeoJson.buildFeatureGeoJsonOrNull(feature, bounds)?.let(::encodeComponent)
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
      val encodedCandidate =
        MapboxStaticGeoJson.buildCompactFeatureJsonList(subset, bounds).map(::encodeComponent)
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
