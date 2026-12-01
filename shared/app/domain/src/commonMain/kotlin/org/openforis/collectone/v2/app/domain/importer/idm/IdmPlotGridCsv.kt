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
package org.openforis.collectone.v2.app.domain.importer.idm

import kotlin.math.PI
import kotlin.math.cos
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.app.domain.model.editor.EntityRow
import org.openforis.collectone.v2.app.domain.model.editor.LayerStyle
import org.openforis.collectone.v2.app.domain.model.editor.PropertyType
import org.openforis.collectone.v2.app.domain.model.editor.SurveyArea
import org.openforis.collectone.v2.app.domain.model.editor.SurveyAreaSource
import org.openforis.collectone.v2.app.domain.model.editor.slugify
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.map.LatLng

/**
 * Parses the plot grid CSV of a Collect Earth project into its sample plot dataset and survey area.
 */
internal object IdmPlotGridCsv {
  internal fun parsePlotGridCsv(
    csvText: String,
    propertiesText: String,
    projectTitle: String,
  ): Pair<EntityDataset?, SurveyArea?> {
    val lines = csvText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.size < 2) return null to null

    val headers = parseCsvRow(lines.first())
    val idIdx = headers.indexOfFirst { it.equals("id", ignoreCase = true) }.takeIf { it >= 0 } ?: 0
    val latIdx =
      headers
        .indexOfFirst {
          it.equals("YCoordinate", ignoreCase = true) ||
            it.equals("latitude", ignoreCase = true) ||
            it.equals("lat", ignoreCase = true) ||
            it.equals("y", ignoreCase = true)
        }
        .takeIf { it >= 0 } ?: 1
    val lngIdx =
      headers
        .indexOfFirst {
          it.equals("XCoordinate", ignoreCase = true) ||
            it.equals("longitude", ignoreCase = true) ||
            it.equals("lon", ignoreCase = true) ||
            it.equals("lng", ignoreCase = true) ||
            it.equals("x", ignoreCase = true)
        }
        .takeIf { it >= 0 } ?: 2

    val extraAttrIndices =
      headers.indices.filter { idx -> idx != idIdx && idx != latIdx && idx != lngIdx }
    val extraProperties = extraAttrIndices.map { idx ->
      val rawName = headers[idx].trim().ifBlank { "attr_$idx" }
      val cleanName = slugify(rawName).ifBlank { "attr_$idx" }
      val displayLabel =
        rawName.replace('_', ' ').replaceFirstChar {
          if (it.isLowerCase()) it.titlecase() else it.toString()
        }
      idx to EntityProperty(name = cleanName, label = displayLabel, type = PropertyType.TEXT)
    }

    val halfSideMeters =
      Regex("""^distance_to_plot_boundaries\s*=\s*(\d+(?:\.\d+)?)""", RegexOption.MULTILINE)
        .find(propertiesText)
        ?.groupValues
        ?.get(1)
        ?.toDoubleOrNull()
        ?.coerceIn(10.0, 500.0) ?: 35.0

    val rows = mutableListOf<EntityRow>()
    var minLat = Double.POSITIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY
    var minLng = Double.POSITIVE_INFINITY
    var maxLng = Double.NEGATIVE_INFINITY

    lines.drop(1).take(150).forEachIndexed { idx, line ->
      val cols = parseCsvRow(line)
      if (cols.size <= maxOf(latIdx, lngIdx)) return@forEachIndexed
      val lat = cols[latIdx].toDoubleOrNull() ?: return@forEachIndexed
      val lng = cols[lngIdx].toDoubleOrNull() ?: return@forEachIndexed
      if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return@forEachIndexed

      val rawId = cols.getOrNull(idIdx)?.trim().orEmpty().ifBlank { "${idx + 1}" }
      minLat = minOf(minLat, lat)
      maxLat = maxOf(maxLat, lat)
      minLng = minOf(minLng, lng)
      maxLng = maxOf(maxLng, lng)

      val dLat = halfSideMeters / 111_320.0
      val cosLat = cos(lat * PI / 180.0).coerceAtLeast(0.01)
      val dLng = halfSideMeters / (111_320.0 * cosLat)
      val squareRing =
        listOf(
          LatLng.coerced(lat - dLat, lng - dLng),
          LatLng.coerced(lat - dLat, lng + dLng),
          LatLng.coerced(lat + dLat, lng + dLng),
          LatLng.coerced(lat + dLat, lng - dLng),
        )

      val values = buildMap {
        put("id", rawId)
        extraProperties.forEach { (colIdx, prop) ->
          val cell = cols.getOrNull(colIdx)?.trim().orEmpty()
          if (cell.isNotEmpty()) put(prop.name, cell)
        }
      }
      rows.add(
        EntityRow(
          key = "cep_plot_${idx + 1}",
          values = values,
          geometry = squareRing,
        )
      )
    }

    if (rows.isEmpty()) return null to null

    val latPad = ((maxLat - minLat) * 0.04).coerceAtLeast(0.02)
    val lngPad = ((maxLng - minLng) * 0.04).coerceAtLeast(0.02)
    val bMinLat = (minLat - latPad).coerceIn(-85.0, 85.0)
    val bMaxLat = (maxLat + latPad).coerceIn(-85.0, 85.0)
    val bMinLng = (minLng - lngPad).coerceIn(-179.9, 179.9)
    val bMaxLng = (maxLng + lngPad).coerceIn(-179.9, 179.9)
    val areaRing =
      listOf(
        LatLng(bMinLat, bMinLng),
        LatLng(bMinLat, bMaxLng),
        LatLng(bMaxLat, bMaxLng),
        LatLng(bMaxLat, bMinLng),
      )
    val surveyArea =
      SurveyArea(
        name = "$projectTitle study area",
        parts = listOf(areaRing),
        source = SurveyAreaSource.CollectEarthGrid(rows.size),
      )

    val dataset =
      EntityDataset(
        key = "d1",
        kind = DatasetKind.MAP_LAYER,
        id = "sample_plots",
        displayName = "Sample plots",
        description = "Predefined sample plots imported from Collect Earth (.cep) grid.",
        geometryType = GeometryType.POLYGON,
        keyProperty = "id",
        labelProperty = "id",
        fieldCreationEnabled = false,
        properties =
          listOf(EntityProperty("id", "Plot ID", PropertyType.TEXT, required = true)) +
            extraProperties.map { it.second },
        rows = rows,
        style = LayerStyle(colorHex = "#F9A825", fillOpacity = 0.18),
      )

    return dataset to surveyArea
  }

  private fun parseCsvRow(line: String): List<String> {
    val result = mutableListOf<String>()
    val sb = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val c = line[i]
      when {
        c == '"' -> {
          if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
            sb.append('"')
            i++
          } else {
            inQuotes = !inQuotes
          }
        }
        c == ',' && !inQuotes -> {
          result.add(sb.toString().trim())
          sb.clear()
        }
        else -> sb.append(c)
      }
      i++
    }
    result.add(sb.toString().trim())
    return result
  }
}
