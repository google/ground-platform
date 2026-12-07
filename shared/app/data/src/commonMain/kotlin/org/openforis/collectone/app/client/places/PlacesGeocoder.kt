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
package org.openforis.collectone.app.client.places

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.round
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.openforis.collectone.app.domain.model.PlaceFraming
import org.openforis.collectone.app.domain.model.PlaceSource
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.roundTo
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailPlaceLabel
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.LngLatBounds

/** HTTP client for place search, or `null` on platforms without a network client yet. */
internal expect fun createPlacesHttpClient(): HttpClient?

/** A Mapbox public access token (`pk.…`) configured for this session, if any. */
internal expect fun mapboxAccessToken(): String?

/**
 * Returns `true` when both a platform HTTP client and a Mapbox public access token (`pk.…`) are
 * available to query the live Mapbox Geocoding API.
 */
fun hasLivePlacesGeocoder(): Boolean =
  createPlacesHttpClient() != null && mapboxAccessToken()?.startsWith("pk.") == true

/**
 * Searches places near a survey with the Mapbox Geocoding API when a public token is configured.
 * Network errors, missing tokens, and timeouts yield no results rather than errors.
 */
class PlacesGeocoder(
  private val httpClient: HttpClient? = createPlacesHttpClient(),
  private val accessToken: () -> String? = ::mapboxAccessToken,
  private val timeoutMillis: Long = REQUEST_TIMEOUT_MS,
) {
  suspend fun search(
    query: String,
    near: SurveyMapAnchor,
    defaultSubtitle: String,
  ): List<SurveyPlaceItem> {
    val client = httpClient ?: return emptyList()
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val token = accessToken()?.takeIf { it.startsWith("pk.") } ?: return emptyList()
    val url = mapboxUrl(q, token, near.center)
    return try {
      withTimeoutOrNull(timeoutMillis) {
        val response = client.get(url)
        if (!response.status.isSuccess()) return@withTimeoutOrNull emptyList()
        PlacesResponseMapper.map(response.bodyAsText(), q, near, defaultSubtitle)
      } ?: emptyList()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Throwable) {
      emptyList()
    }
  }

  /**
   * Queries the Mapbox Reverse Geocoding API (`mapbox.places`) around [center] when a public token
   * (`pk.…`) is configured, returning up to [limit] place labels for thumbnail rendering.
   */
  suspend fun reverseGeocodePlaceLabels(
    center: LatLng,
    limit: Int = 2,
  ): List<SurveyThumbnailPlaceLabel> {
    val client = httpClient ?: return emptyList()
    val token = accessToken()?.takeIf { it.startsWith("pk.") } ?: return emptyList()
    val url =
      URLBuilder("https://api.mapbox.com")
        .apply {
          appendPathSegments(
            "geocoding",
            "v5",
            "mapbox.places",
            "${center.longitude},${center.latitude}.json",
          )
          parameters.append("access_token", token)
          parameters.append("limit", "4")
          parameters.append("types", "neighborhood,locality,place,district,poi")
        }
        .buildString()
    val near = SurveyMapAnchor(center, 14.5, "")
    return try {
      withTimeoutOrNull(timeoutMillis) {
        val response = client.get(url)
        if (!response.status.isSuccess()) return@withTimeoutOrNull emptyList()
        PlacesResponseMapper.map(response.bodyAsText(), "", near, "")
          .filter { it.name.isNotBlank() }
          .take(limit)
          .map { SurveyThumbnailPlaceLabel(it.name, it.position) }
      } ?: emptyList()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Throwable) {
      emptyList()
    }
  }

  private fun mapboxUrl(query: String, token: String, proximity: LatLng): String =
    URLBuilder("https://api.mapbox.com")
      .apply {
        appendPathSegments("geocoding", "v5", "mapbox.places", "$query.json")
        parameters.append("access_token", token)
        if (proximity.latitude != 0.0 || proximity.longitude != 0.0) {
          parameters.append("proximity", "${proximity.longitude},${proximity.latitude}")
        }
        parameters.append("limit", "8")
        parameters.append(
          "types",
          "country,region,postcode,district,place,locality,neighborhood,address,poi",
        )
      }
      .buildString()

  companion object {
    const val REQUEST_TIMEOUT_MS: Long = 5_000L
  }
}

/**
 * Maps a Mapbox Geocoding v5 or Nominatim GeoJSON response to [SurveyPlaceItem]s. Both are
 * FeatureCollections; field names differ, so each value is read from whichever is present.
 */
object PlacesResponseMapper {
  private const val MAX_RESULTS = 8
  private val json = Json { ignoreUnknownKeys = true }

  fun map(
    body: String,
    query: String,
    near: SurveyMapAnchor,
    defaultSubtitle: String,
  ): List<SurveyPlaceItem> {
    val features =
      runCatching { json.parseToJsonElement(body).jsonObject["features"]?.jsonArray }.getOrNull()
        ?: return emptyList()
    return features.take(MAX_RESULTS).mapIndexedNotNull { index, element ->
      (element as? JsonObject)?.let { toPlace(it, index, query, near, defaultSubtitle) }
    }
  }

  private fun toPlace(
    feature: JsonObject,
    index: Int,
    query: String,
    near: SurveyMapAnchor,
    defaultSubtitle: String,
  ): SurveyPlaceItem {
    val props = feature["properties"] as? JsonObject
    val position = parsePosition(feature, near.center)
    val category = parseCategory(feature, props)
    val placeName = feature.string("place_name")
    val name =
      feature.string("text") ?: props.string("name") ?: placeName?.substringBefore(',') ?: query
    val subtitle = placeName ?: props.string("display_name") ?: defaultSubtitle
    val bounds = PlaceFraming.bounds(position, category, parseBbox(feature))
    val zoom = PlaceFraming.zoom(bounds).toFloat()
    val (nx, ny) = near.toNormalized(position)
    val id =
      feature.string("id") ?: "places.$index.${abs(round(position.longitude * 1000).toLong())}"
    return SurveyPlaceItem(
      id = id,
      name = name,
      categoryLabel = category,
      regionSubtitle = subtitle,
      normalizedX = nx.coerceIn(0.05, 0.95).roundTo(4).toFloat(),
      normalizedY = ny.coerceIn(0.05, 0.95).roundTo(4).toFloat(),
      zoomDelta = (zoom - near.zoom.toFloat()).coerceIn(-13.0f, 3.2f),
      position = LatLng(position.latitude.roundTo(6), position.longitude.roundTo(6)),
      bounds =
        LngLatBounds(
          west = bounds.west.roundTo(6),
          south = bounds.south.roundTo(6),
          east = bounds.east.roundTo(6),
          north = bounds.north.roundTo(6),
        ),
      targetZoom = zoom,
      mapboxPlaceId = id,
      source = PlaceSource.PLACES_API,
    )
  }

  private fun parsePosition(feature: JsonObject, fallback: LatLng): LatLng {
    val center =
      (feature["center"] ?: (feature["geometry"] as? JsonObject)?.get("coordinates")).doubles()
    val lng = center.getOrNull(0)?.takeIf { it != 0.0 } ?: fallback.longitude
    val lat = center.getOrNull(1)?.takeIf { it != 0.0 } ?: fallback.latitude
    return LatLng(lat, lng)
  }

  private fun parseCategory(feature: JsonObject, props: JsonObject?): String {
    val rawType =
      (feature["place_type"] as? JsonArray)?.firstOrNull()?.string()
        ?: props.string("addresstype")
        ?: props.string("type")
        ?: props.string("category")
        ?: "Place"
    return rawType.replaceFirstChar { it.uppercaseChar() }.replace('_', ' ')
  }

  private fun parseBbox(feature: JsonObject): LngLatBounds? {
    val coords = feature["bbox"].doubles().takeIf { it.size >= 4 } ?: return null
    val w = coords[0]
    val s = coords[1]
    val e = coords[2]
    val n = coords[3]
    return LngLatBounds(minOf(w, e), minOf(s, n), maxOf(w, e), maxOf(s, n))
  }

  private fun JsonElement?.doubles(): List<Double> =
    (this as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull } ?: emptyList()

  private fun JsonElement?.string(): String? =
    (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }

  private fun JsonObject?.string(key: String): String? = this?.get(key).string()
}
