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

import kotlin.io.encoding.Base64
import kotlin.math.abs
import kotlin.math.roundToLong
import org.openforis.collectone.core.geo.GeoCoord
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.sampling.SampleDesign
import org.openforis.collectone.proto.common.Geometry
import org.openforis.collectone.proto.common.Position
import org.openforis.collectone.proto.forms.FormDef

/**
 * Shared OGC KML 2.2 writer used by both the Web Console exporter (`KmlSurveyExporter`) and the
 * backend `GET /kml/surveys/{surveyId}.kml` endpoint (`KmlExportWebService`).
 *
 * Organizes map features into one KML `<Folder>` per map layer, each paired with a layer-specific
 * `<Style>` whose `<BalloonStyle>` (`<gx:displayMode>panel</gx:displayMode>`) embeds Collect One's
 * standalone Kotlin/Wasm web form runner (`balloon-form.html`).
 */
public object KmlBalloonWriter {
  public const val KML_MIME: String = "application/vnd.google-earth.kml+xml;charset=utf-8"

  public const val DEFAULT_BALLOON_PATH: String = "/balloon/balloon-form.html"

  public const val DEFAULT_LAYER_COLOR_ARGB: Long = 0xFF2E7D32L

  public const val STATUS_IN_PROGRESS_COLOR_ARGB: Long = 0xFFF9AB00L

  public const val STATUS_COMPLETED_COLOR_ARGB: Long = 0xFF00C853L

  public const val STATUS_NEEDS_REVIEW_COLOR_ARGB: Long = 0xFFF37C22L

  public const val STATUS_FLAGGED_COLOR_ARGB: Long = 0xFFD13135L

  public const val DEFAULT_DOCUMENT_NAME: String = "Collect One"

  public const val DEFAULT_NETWORK_LINK_NAME: String = "Collect One live data"

  public const val DEFAULT_REFRESH_INTERVAL_SECONDS: Int = 15

  /** A web-enabled [FormDef] embedded in a KML layer's `<BalloonStyle>`. */
  public data class EmbeddedForm(
    val id: String,
    val title: String,
    val version: String,
    val formDef: FormDef,
  )

  /** Host and session credentials passed to the embedded `balloon-form.html` runner. */
  public data class SessionConfig(
    val balloonAppUrl: String = "",
    val serviceUrl: String = "",
    val authToken: String? = null,
    val devRole: String? = null,
    val collectorName: String = "",
    val collectorEmail: String = "",
  )

  /** One placemark inside a map-layer `<Folder>`. */
  public data class PlacemarkSpec(
    val id: String,
    val title: String,
    val geoId: String = "",
    val status: String = "",
    val markerSymbol: String = "",
    val geometry: Geometry? = null,
    val properties: Map<String, String> = emptyMap(),
    val subPlots: List<GeoCoord> = emptyList(),
  )

  /** One map-layer `<Folder>` in a survey KML `<Document>`. */
  public data class LayerFolderSpec(
    val layerId: String,
    val datasetId: String,
    val name: String,
    val description: String = "",
    val colorArgb: Long = DEFAULT_LAYER_COLOR_ARGB,
    val isVisible: Boolean = true,
    val forms: List<EmbeddedForm> = emptyList(),
    val placemarks: List<PlacemarkSpec> = emptyList(),
    val sampleDesign: SampleDesign? = null,
  )

  /**
   * Writes a complete OGC KML 2.2 `<Document>` with one `<Folder>` per entry in [layers].
   *
   * When [flattenSingleLayer] is `true` and [layers] has exactly one entry, its placemarks are
   * emitted directly inside `<Document>` (named after that layer) instead of wrapping them in a
   * redundant nested `<Folder>`.
   */
  public fun writeDocument(
    surveyId: String,
    surveyTitle: String,
    documentName: String,
    documentDescription: String = "",
    layers: List<LayerFolderSpec>,
    session: SessionConfig = SessionConfig(),
    fallbackLookAt: Position? = null,
    flattenSingleLayer: Boolean = false,
  ): String {
    val resolvedBalloonUrl = session.balloonAppUrl.ifBlank { DEFAULT_BALLOON_PATH }
    val documentCentroid =
      layers
        .asSequence()
        .flatMap { it.placemarks.asSequence() }
        .firstNotNullOfOrNull { it.geometry?.let(GeometryProtos::representativePosition) }
        ?: fallbackLookAt

    val styleIds = layers.indices.map { index -> "collectone-layer-${index + 1}" }
    val resolvedSubPlotsByLayer = layers.map { layer ->
      layer.placemarks.map { placemark -> KmlSubPlots.resolve(placemark, layer.sampleDesign) }
    }
    val flattenedLayer = if (flattenSingleLayer && layers.size == 1) layers[0] else null

    return buildString {
      appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
      appendLine(
        """<kml xmlns="http://www.opengis.net/kml/2.2" xmlns:gx="http://www.google.com/kml/ext/2.2">"""
      )
      if (flattenedLayer != null) {
        val docId =
          flattenedLayer.layerId.ifBlank { flattenedLayer.datasetId.ifBlank { styleIds[0] } }
        val resolvedName =
          flattenedLayer.name.ifBlank {
            flattenedLayer.datasetId.ifBlank { documentName.ifBlank { DEFAULT_DOCUMENT_NAME } }
          }
        val resolvedDescription = flattenedLayer.description.ifBlank { documentDescription }
        appendLine("""  <Document id="${escapeXml(docId)}">""")
        appendLine("    <name>${escapeXml(resolvedName)}</name>")
        appendLine("    <visibility>${if (flattenedLayer.isVisible) 1 else 0}</visibility>")
        appendLine("    <open>1</open>")
        if (resolvedDescription.isNotBlank()) {
          appendLine("    <description>${escapeXml(resolvedDescription)}</description>")
        }
      } else {
        appendLine("  <Document>")
        appendLine("    <name>${escapeXml(documentName.ifBlank { DEFAULT_DOCUMENT_NAME })}</name>")
        appendLine("    <open>1</open>")
        if (documentDescription.isNotBlank()) {
          appendLine("    <description>${escapeXml(documentDescription)}</description>")
        }
      }
      if (documentCentroid != null) {
        appendLookAt(indent = "    ", center = documentCentroid, range = 1200)
      }
      layers.forEachIndexed { index, layer ->
        appendLayerStyles(
          baseStyleId = styleIds[index],
          layer = layer,
          resolvedSubPlots = resolvedSubPlotsByLayer[index],
          resolvedBalloonUrl = resolvedBalloonUrl,
          surveyId = surveyId,
          surveyTitle = surveyTitle,
          session = session,
        )
      }
      if (flattenedLayer != null) {
        flattenedLayer.placemarks.forEachIndexed { index, placemark ->
          appendPlacemark(
            indent = "    ",
            placemark = placemark,
            styleId = styleIds[0],
            subPlots =
              resolvedSubPlotsByLayer[0].getOrElse(index) { KmlSubPlots.ResolvedSubPlots.EMPTY },
            sampleDesign = flattenedLayer.sampleDesign,
          )
        }
      } else {
        layers.forEachIndexed { index, layer ->
          appendFolder(
            layer = layer,
            styleId = styleIds[index],
            resolvedSubPlots = resolvedSubPlotsByLayer[index],
          )
        }
      }
      appendLine("  </Document>")
      append("</kml>")
    }
  }

  /**
   * Writes a self-refreshing OGC KML 2.2 wrapper `<Document>` containing a `<NetworkLink>` that
   * polls [targetKmlUrl] every [refreshIntervalSeconds] without resetting camera view
   * (`<flyToView>0</flyToView>`) or user folder visibility
   * (`<refreshVisibility>0</refreshVisibility>`).
   */
  public fun writeNetworkLinkDocument(
    surveyId: String,
    documentName: String,
    documentDescription: String = "",
    targetKmlUrl: String,
    refreshIntervalSeconds: Int = DEFAULT_REFRESH_INTERVAL_SECONDS,
    networkLinkName: String = DEFAULT_NETWORK_LINK_NAME,
    lookAt: Position? = null,
  ): String {
    val cleanSurveyId = surveyId.trim().ifEmpty { "survey" }
    val networkLinkId = "collectone-networklink-$cleanSurveyId"
    return buildString {
      appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
      appendLine(
        """<kml xmlns="http://www.opengis.net/kml/2.2" xmlns:gx="http://www.google.com/kml/ext/2.2">"""
      )
      appendLine("  <Document>")
      appendLine("    <name>${escapeXml(documentName.ifBlank { DEFAULT_DOCUMENT_NAME })}</name>")
      appendLine("    <open>1</open>")
      if (documentDescription.isNotBlank()) {
        appendLine("    <description>${escapeXml(documentDescription)}</description>")
      }
      if (lookAt != null) {
        appendLookAt(indent = "    ", center = lookAt, range = 1200)
      }
      appendLine("""    <NetworkLink id="${escapeXml(networkLinkId)}">""")
      appendLine("      <name>${escapeXml(networkLinkName)}</name>")
      appendLine("      <visibility>1</visibility>")
      appendLine("      <open>1</open>")
      appendLine("      <refreshVisibility>0</refreshVisibility>")
      appendLine("      <flyToView>0</flyToView>")
      appendLine("      <Link>")
      appendLine("        <href>${escapeXml(targetKmlUrl)}</href>")
      if (refreshIntervalSeconds > 0) {
        appendLine("        <refreshMode>onInterval</refreshMode>")
        appendLine("        <refreshInterval>$refreshIntervalSeconds</refreshInterval>")
      }
      appendLine("      </Link>")
      appendLine("    </NetworkLink>")
      appendLine("  </Document>")
      append("</kml>")
    }
  }

  private fun StringBuilder.appendFolder(
    layer: LayerFolderSpec,
    styleId: String,
    resolvedSubPlots: List<KmlSubPlots.ResolvedSubPlots>,
  ) {
    val folderId = layer.layerId.ifBlank { layer.datasetId.ifBlank { styleId } }
    appendLine("""    <Folder id="${escapeXml(folderId)}">""")
    appendLine("      <name>${escapeXml(layer.name.ifBlank { layer.datasetId })}</name>")
    appendLine("      <visibility>${if (layer.isVisible) 1 else 0}</visibility>")
    appendLine("      <open>1</open>")
    if (layer.description.isNotBlank()) {
      appendLine("      <description>${escapeXml(layer.description)}</description>")
    }
    val folderCentroid =
      layer.placemarks.firstNotNullOfOrNull {
        it.geometry?.let(GeometryProtos::representativePosition)
      }
    if (folderCentroid != null) {
      appendLookAt(indent = "      ", center = folderCentroid, range = 900)
    }
    layer.placemarks.forEachIndexed { index, placemark ->
      appendPlacemark(
        indent = "      ",
        placemark = placemark,
        styleId = styleId,
        subPlots = resolvedSubPlots.getOrElse(index) { KmlSubPlots.ResolvedSubPlots.EMPTY },
        sampleDesign = layer.sampleDesign,
      )
    }
    appendLine("    </Folder>")
  }

  internal fun encodeFormsPayload(forms: List<EmbeddedForm>): String {
    if (forms.isEmpty()) return ""
    val jsonArray =
      forms.joinToString(",", prefix = "[", postfix = "]") { form ->
        val protoB64 =
          Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
            .encode(FormDef.ADAPTER.encode(form.formDef))
        "{\"id\":${jsonString(form.id)}," +
          "\"title\":${jsonString(form.title)}," +
          "\"version\":${jsonString(form.version)}," +
          "\"protoBase64\":${jsonString(protoB64)}}"
      }
    return Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
      .encode(jsonArray.encodeToByteArray())
  }

  /** KML 32-bit hex color in `aabbggrr` order from `0xAARRGGBB` [argb]. */
  public fun kmlColor(argb: Long, alpha: Int): String {
    val a = (alpha and 0xFF).toString(16).padStart(2, '0')
    val r = ((argb ushr 16) and 0xFFL).toString(16).padStart(2, '0')
    val g = ((argb ushr 8) and 0xFFL).toString(16).padStart(2, '0')
    val b = (argb and 0xFFL).toString(16).padStart(2, '0')
    return "$a$b$g$r"
  }

  /** Parses `#RRGGBB` or `#AARRGGBB` CSS hex color into an ARGB `Long`. */
  public fun parseCssHexColor(raw: String?, fallback: Long = DEFAULT_LAYER_COLOR_ARGB): Long {
    val hex = raw?.trim()?.removePrefix("#")?.takeIf { it.length == 6 || it.length == 8 }
    val parsed = hex?.toLongOrNull(16) ?: return fallback
    return 0xFF000000L or (parsed and 0xFFFFFFL)
  }

  /** [value] with exactly [decimals] decimal places, without locale-dependent formatting. */
  public fun formatDecimal(value: Double, decimals: Int): String {
    var scale = 1L
    repeat(decimals) { scale *= 10 }
    val scaled = (abs(value) * scale).roundToLong()
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    val whole = scaled / scale
    val fraction = (scaled % scale).toString().padStart(decimals, '0')
    return if (decimals == 0) "$sign$whole" else "$sign$whole.$fraction"
  }

  /** [text] as a JSON string literal. */
  public fun jsonString(text: String): String {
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

  public fun escapeXml(text: String): String =
    buildString(text.length) {
      text.forEach { ch ->
        when (ch) {
          '&' -> append("&amp;")
          '<' -> append("&lt;")
          '>' -> append("&gt;")
          '"' -> append("&quot;")
          '\'' -> append("&apos;")
          else -> append(ch)
        }
      }
    }
}
