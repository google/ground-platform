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
@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.openforis.collectone.core.geo.io

import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.sampling.SampleDesign

private val PRESENTATION_PROPERTY_KEYS =
  setOf("marker-symbol", "marker-color", "stroke", "fill", "status")

internal fun StringBuilder.appendPlacemark(
  indent: String,
  placemark: KmlBalloonWriter.PlacemarkSpec,
  styleId: String,
  subPlots: KmlSubPlots.ResolvedSubPlots,
  sampleDesign: SampleDesign?,
) {
  val centroid =
    placemark.geometry?.let(GeometryProtos::representativePosition)
      ?: subPlots.rings.firstOrNull()?.center?.let {
        GeometryProtos.position(it.lat, it.lng)
      }
  val rawTitle = placemark.title.ifBlank { placemark.geoId.ifBlank { placemark.id } }
  val cleanTitle = KmlPlacemarkStatus.stripLeadingStatusSymbol(rawTitle)
  val statusSymbol =
    KmlPlacemarkStatus.resolvePlacemarkStatusSymbol(
      status = placemark.status,
      markerSymbol = placemark.markerSymbol,
    )
  val placemarkName = KmlPlacemarkStatus.formatPlacemarkName(cleanTitle, statusSymbol)
  val resolvedStyleId = resolvePlacemarkStyleId(styleId, placemark.status, placemark.markerSymbol)
  val lookAtRange = if (subPlots.isNotEmpty) KmlSubPlots.lookAtRange(sampleDesign) else 450

  appendLine("""$indent<Placemark id="${KmlBalloonWriter.escapeXml(placemark.id)}">""")
  appendLine("$indent  <name>${KmlBalloonWriter.escapeXml(placemarkName)}</name>")
  appendLine("$indent  <styleUrl>#${KmlBalloonWriter.escapeXml(resolvedStyleId)}</styleUrl>")
  if (centroid != null) {
    appendLookAt(indent = "$indent  ", center = centroid, range = lookAtRange)
  }
  appendLine("$indent  <ExtendedData>")
  appendExtendedData("$indent    ", "c1_entity_id", placemark.id)
  appendExtendedData("$indent    ", "c1_entity_title", cleanTitle)
  appendExtendedData("$indent    ", "c1_geo_id", placemark.geoId)
  appendExtendedData(
    "$indent    ",
    "c1_latitude",
    centroid?.let { KmlBalloonWriter.formatDecimal(it.latitude, 6) }.orEmpty(),
  )
  appendExtendedData(
    "$indent    ",
    "c1_longitude",
    centroid?.let { KmlBalloonWriter.formatDecimal(it.longitude, 6) }.orEmpty(),
  )
  appendExtendedData("$indent    ", "c1_status", placemark.status)
  appendExtendedData("$indent    ", "c1_marker_symbol", placemark.markerSymbol)
  if (subPlots.isNotEmpty) {
    appendExtendedData("$indent    ", "c1_subplot_count", subPlots.rings.size.toString())
  }
  visibleProperties(placemark, subPlots)
    .entries
    .sortedBy { it.key }
    .forEach { (key, value) -> appendExtendedData("$indent    ", key, value) }
  appendLine("$indent  </ExtendedData>")
  KmlGeometryWriter.appendPlacemarkGeometry(
    out = this,
    indent = "$indent  ",
    geometry = placemark.geometry,
    subPlots = subPlots,
  )
  appendLine("$indent</Placemark>")
}

private fun visibleProperties(
  placemark: KmlBalloonWriter.PlacemarkSpec,
  subPlots: KmlSubPlots.ResolvedSubPlots,
): Map<String, String> {
  val merged =
    if (subPlots.synthesizedProperties.isEmpty()) {
      placemark.properties
    } else {
      placemark.properties + subPlots.synthesizedProperties
    }
  return merged.filterKeys { it !in PRESENTATION_PROPERTY_KEYS && !it.startsWith("c1_") }
}

internal fun collectReadOnlyPropertyKeys(
  placemarks: List<KmlBalloonWriter.PlacemarkSpec>,
  resolvedSubPlots: List<KmlSubPlots.ResolvedSubPlots>,
): List<String> =
  placemarks.indices
    .flatMap { index ->
      visibleProperties(
          placemarks[index],
          resolvedSubPlots.getOrElse(index) { KmlSubPlots.ResolvedSubPlots.EMPTY },
        )
        .keys
    }
    // The key is written into the balloon's HTML as `$[key]`, so one with markup is left out.
    .filter { key -> key.isNotBlank() && key.none { it in UNSAFE_PROPERTY_KEY_CHARS } }
    .distinct()
    .sorted()

private const val UNSAFE_PROPERTY_KEY_CHARS = "$[]<>&\"'"

private fun StringBuilder.appendExtendedData(indent: String, name: String, value: String) {
  appendLine(
    """$indent<Data name="${KmlBalloonWriter.escapeXml(name)}"><value>${KmlBalloonWriter.escapeXml(value)}</value></Data>"""
  )
}
