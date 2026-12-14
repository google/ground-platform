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

import kotlin.math.abs
import kotlin.math.roundToLong
import org.openforis.collectone.app.domain.model.EntityPresentationPropertyKeys
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.LatLng

/** Exports a survey's map layers as GeoJSON. */
class ExportSurveyDataUseCase {
  /** A plain GeoJSON `FeatureCollection` of [entities] in [dataset] with all their properties. */
  fun geoJson(
    dataset: EntityDataset,
    entities: List<GeospatialEntityItem>,
  ): ExportFile {
    val features =
      entities
        .filter { it.datasetId == dataset.id }
        .map { entity ->
          val properties = buildList {
            add("id" to entity.id)
            if (entity.geoId.isNotBlank() && "geo_id" !in entity.properties) {
              add("geo_id" to entity.geoId)
            }
            addAll(entity.properties.filterKeys { it !in EntityPresentationPropertyKeys }.toList())
          }
          feature(entity, properties)
        }
    return ExportFile(
      fileName = fileName(dataset.displayName, "geojson"),
      mimeType = GEOJSON_MIME,
      content = featureCollection(features),
    )
  }

  // --- GeoJSON ---

  private fun feature(
    entity: GeospatialEntityItem,
    properties: List<Pair<String, String>>,
  ): String {
    val geometry = entity.geometry?.let(::geometry) ?: "null"
    val props = properties.joinToString(",") { (k, v) -> "${jsonString(k)}:${jsonString(v)}" }
    return "{\"type\":\"Feature\",\"id\":${jsonString(entity.id)},\"geometry\":$geometry," +
      "\"properties\":{$props}}"
  }

  /** [geometry] as a GeoJSON geometry, with every part and polygon rings closed (RFC 7946). */
  private fun geometry(geometry: Geometry): String =
    when (geometry) {
      is Geometry.Point -> geoJson("Point", position(geometry.position))
      is Geometry.LineString -> geoJson("LineString", line(geometry))
      is Geometry.Polygon -> geoJson("Polygon", rings(geometry))
      is Geometry.MultiPoint ->
        geoJson("MultiPoint", list(geometry.parts) { position(it.position) })
      is Geometry.MultiLineString -> geoJson("MultiLineString", list(geometry.parts, ::line))
      is Geometry.MultiPolygon -> geoJson("MultiPolygon", list(geometry.parts, ::rings))
    }

  private fun geoJson(type: String, coordinates: String): String =
    "{\"type\":\"$type\",\"coordinates\":$coordinates}"

  private fun line(line: Geometry.LineString): String = list(line.points, ::position)

  private fun rings(polygon: Geometry.Polygon): String =
    list(polygon.rings) { ring -> list(ring + ring.first(), ::position) }

  private fun <T> list(items: List<T>, transform: (T) -> String): String =
    items.joinToString(",", prefix = "[", postfix = "]", transform = transform)

  /** A GeoJSON position, `[longitude, latitude]` in WGS84 with 6 decimal places (about 0.1 m). */
  private fun position(point: LatLng): String =
    "[${formatDecimal(point.longitude, 6)},${formatDecimal(point.latitude, 6)}]"

  private fun featureCollection(features: List<String>): String =
    "{\"type\":\"FeatureCollection\",\"features\":[${features.joinToString(",")}]}"

  companion object {
    private const val GEOJSON_MIME = "application/geo+json"

    /** [value] with exactly [decimals] decimal places, without locale-dependent formatting. */
    fun formatDecimal(value: Double, decimals: Int): String {
      var scale = 1L
      repeat(decimals) { scale *= 10 }
      val scaled = (abs(value) * scale).roundToLong()
      val sign = if (value < 0 && scaled != 0L) "-" else ""
      val whole = scaled / scale
      val fraction = (scaled % scale).toString().padStart(decimals, '0')
      return if (decimals == 0) "$sign$whole" else "$sign$whole.$fraction"
    }

    /** [text] as a JSON string literal. */
    fun jsonString(text: String): String {
      val builder = StringBuilder("\"")
      text.forEach { c ->
        when {
          c == '"' -> builder.append("\\\"")
          c == '\\' -> builder.append("\\\\")
          c == '\n' -> builder.append("\\n")
          c == '\r' -> builder.append("\\r")
          c == '\t' -> builder.append("\\t")
          c < ' ' -> builder.append("\\u").append(c.code.toString(16).padStart(4, '0'))
          else -> builder.append(c)
        }
      }
      return builder.append('"').toString()
    }

    /** A file name from [title] (characters invalid in file names replaced) and [extension]. */
    fun fileName(title: String, extension: String): String {
      val base =
        title.replace(Regex("""[\\/:*?"<>|\x00-\x1F]"""), "_").trim().trim('.').ifEmpty { "export" }
      return "$base.$extension"
    }
  }
}
