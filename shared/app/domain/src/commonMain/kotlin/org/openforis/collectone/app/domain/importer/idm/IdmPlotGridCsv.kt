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
package org.openforis.collectone.app.domain.importer.idm

import kotlin.math.PI
import kotlin.math.cos
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.LayerStyle
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyAreaSource
import org.openforis.collectone.app.domain.model.editor.slugify
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng

/**
 * Parses the plot grid CSV of a Collect Earth project into its sample plot dataset and survey area.
 */
internal object IdmPlotGridCsv {
  private val LAT_HEADERS = setOf("ycoordinate", "latitude", "lat", "y")
  private val LNG_HEADERS = setOf("xcoordinate", "longitude", "lon", "lng", "x")
  private val HALF_SIDE_REGEX =
    Regex("""^distance_to_plot_boundaries\s*=\s*(\d+(?:\.\d+)?)""", RegexOption.MULTILINE)

  private data class GridColumns(
    val idIdx: Int,
    val latIdx: Int,
    val lngIdx: Int,
    val extraProperties: List<Pair<Int, EntityProperty>>,
  )

  private data class ParsedPlot(
    val lat: Double,
    val lng: Double,
    val row: EntityRow,
  )

  internal fun parsePlotGridCsv(
    csvText: String,
    propertiesText: String,
    projectTitle: String,
  ): Pair<EntityDataset?, SurveyArea?> {
    val lines = csvText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.size < 2) return null to null

    val columns = resolveColumns(parseCsvRow(lines.first()))
    val halfSideMeters = parseHalfSideMeters(propertiesText)
    val parsedPlots =
      lines.drop(1).take(150).mapIndexedNotNull { idx, line ->
        parsePlotLine(idx, line, columns, halfSideMeters)
      }
    if (parsedPlots.isEmpty()) return null to null

    val surveyArea = buildSurveyArea(parsedPlots, projectTitle)
    val dataset = buildPlotDataset(parsedPlots.map { it.row }, columns.extraProperties)
    return dataset to surveyArea
  }

  private fun resolveColumns(headers: List<String>): GridColumns {
    val idIdx = headers.indexOfFirst { it.equals("id", ignoreCase = true) }.takeIf { it >= 0 } ?: 0
    val latIdx = headers.indexOfFirst { it.lowercase() in LAT_HEADERS }.takeIf { it >= 0 } ?: 1
    val lngIdx = headers.indexOfFirst { it.lowercase() in LNG_HEADERS }.takeIf { it >= 0 } ?: 2
    val extraProperties =
      headers.indices
        .filter { idx -> idx != idIdx && idx != latIdx && idx != lngIdx }
        .map { idx ->
          val rawName = headers[idx].trim().ifBlank { "attr_$idx" }
          val cleanName = slugify(rawName).ifBlank { "attr_$idx" }
          val displayLabel =
            rawName.replace('_', ' ').replaceFirstChar {
              if (it.isLowerCase()) it.titlecase() else it.toString()
            }
          idx to EntityProperty(name = cleanName, label = displayLabel, type = PropertyType.TEXT)
        }
    return GridColumns(idIdx, latIdx, lngIdx, extraProperties)
  }

  private fun parseHalfSideMeters(propertiesText: String): Double =
    HALF_SIDE_REGEX.find(propertiesText)
      ?.groupValues
      ?.get(1)
      ?.toDoubleOrNull()
      ?.coerceIn(10.0, 500.0) ?: 35.0

  private fun parsePlotLine(
    idx: Int,
    line: String,
    columns: GridColumns,
    halfSideMeters: Double,
  ): ParsedPlot? {
    val cols = parseCsvRow(line)
    val lat =
      cols.getOrNull(columns.latIdx)?.toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
    val lng =
      cols.getOrNull(columns.lngIdx)?.toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
        ?: return null

    val rawId = cols.getOrNull(columns.idIdx)?.trim().orEmpty().ifBlank { "${idx + 1}" }
    val squareRing = buildPlotSquare(lat, lng, halfSideMeters)
    val values = buildMap {
      put("id", rawId)
      columns.extraProperties.forEach { (colIdx, prop) ->
        val cell = cols.getOrNull(colIdx)?.trim().orEmpty()
        if (cell.isNotEmpty()) put(prop.name, cell)
      }
    }
    val row = EntityRow(key = "cep_plot_${idx + 1}", values = values, geometry = squareRing)
    return ParsedPlot(lat, lng, row)
  }

  private fun buildPlotSquare(lat: Double, lng: Double, halfSideMeters: Double): List<LatLng> {
    val dLat = halfSideMeters / 111_320.0
    val cosLat = cos(lat * PI / 180.0).coerceAtLeast(0.01)
    val dLng = halfSideMeters / (111_320.0 * cosLat)
    return listOf(
      LatLng.coerced(lat - dLat, lng - dLng),
      LatLng.coerced(lat - dLat, lng + dLng),
      LatLng.coerced(lat + dLat, lng + dLng),
      LatLng.coerced(lat + dLat, lng - dLng),
    )
  }

  private fun buildSurveyArea(plots: List<ParsedPlot>, projectTitle: String): SurveyArea {
    val minLat = plots.minOf { it.lat }
    val maxLat = plots.maxOf { it.lat }
    val minLng = plots.minOf { it.lng }
    val maxLng = plots.maxOf { it.lng }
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
    return SurveyArea(
      name = "$projectTitle study area",
      parts = listOf(areaRing),
      source = SurveyAreaSource.CollectEarthGrid(plots.size),
    )
  }

  private fun buildPlotDataset(
    rows: List<EntityRow>,
    extraProperties: List<Pair<Int, EntityProperty>>,
  ): EntityDataset =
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
