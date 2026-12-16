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

private const val DEFAULT_ICON_HREF = "https://maps.google.com/mapfiles/kml/paddle/wht-circle.png"

private const val IN_PROGRESS_ICON_HREF =
  "https://maps.google.com/mapfiles/kml/paddle/wht-diamond.png"

private const val COMPLETED_ICON_HREF = "https://maps.google.com/mapfiles/kml/paddle/wht-stars.png"

private const val NEEDS_REVIEW_ICON_HREF =
  "https://maps.google.com/mapfiles/kml/paddle/wht-square.png"

private const val FLAGGED_ICON_HREF = "https://maps.google.com/mapfiles/kml/paddle/wht-square.png"

private fun StringBuilder.appendStyle(
  styleId: String,
  colorArgb: Long,
  balloonHtml: String,
  iconHref: String = DEFAULT_ICON_HREF,
  iconScale: String = "1.1",
  polyAlpha: Int = 0x4D,
  lineWidth: String = "2.5",
) {
  val lineColor = KmlBalloonWriter.kmlColor(colorArgb, alpha = 0xFF)
  val polyColor = KmlBalloonWriter.kmlColor(colorArgb, alpha = polyAlpha)
  val safeCdata = balloonHtml.replace("]]>", "]]]]><![CDATA[>")
  appendLine("""    <Style id="${KmlBalloonWriter.escapeXml(styleId)}">""")
  appendLine("      <IconStyle>")
  appendLine("        <color>$lineColor</color>")
  appendLine("        <scale>$iconScale</scale>")
  appendLine("        <Icon>")
  appendLine("          <href>${KmlBalloonWriter.escapeXml(iconHref)}</href>")
  appendLine("        </Icon>")
  appendLine("      </IconStyle>")
  appendLine("      <LineStyle>")
  appendLine("        <color>$lineColor</color>")
  appendLine("        <width>$lineWidth</width>")
  appendLine("      </LineStyle>")
  appendLine("      <PolyStyle>")
  appendLine("        <color>$polyColor</color>")
  appendLine("        <fill>1</fill>")
  appendLine("        <outline>1</outline>")
  appendLine("      </PolyStyle>")
  appendLine("      <BalloonStyle>")
  appendLine("        <bgColor>ffffffff</bgColor>")
  appendLine("        <textColor>ff1f1f1f</textColor>")
  appendLine("        <gx:displayMode>panel</gx:displayMode>")
  appendLine("        <text><![CDATA[$safeCdata]]></text>")
  appendLine("      </BalloonStyle>")
  appendLine("    </Style>")
}

internal fun StringBuilder.appendLayerStyles(
  baseStyleId: String,
  layer: KmlBalloonWriter.LayerFolderSpec,
  resolvedSubPlots: List<KmlSubPlots.ResolvedSubPlots>,
  resolvedBalloonUrl: String,
  surveyId: String,
  surveyTitle: String,
  session: KmlBalloonWriter.SessionConfig,
) {
  val hasSubPlots = resolvedSubPlots.any { it.isNotEmpty }
  val balloonHtml =
    if (layer.forms.isNotEmpty()) {
      KmlBalloonHtml.buildTemplateHtml(
        balloonAppUrl = resolvedBalloonUrl,
        surveyId = surveyId,
        surveyTitle = surveyTitle,
        datasetId = layer.datasetId,
        datasetName = layer.name,
        formsPayloadBase64 = KmlBalloonWriter.encodeFormsPayload(layer.forms),
        session = session,
      )
    } else {
      KmlBalloonHtml.buildReadOnlyPropertiesHtml(
        surveyTitle = surveyTitle,
        datasetName = layer.name.ifBlank { layer.datasetId },
        propertyKeys = collectReadOnlyPropertyKeys(layer.placemarks, resolvedSubPlots),
      )
    }
  val lineWidth = if (hasSubPlots) "2.0" else "2.5"
  appendStyle(
    styleId = baseStyleId,
    colorArgb = layer.colorArgb,
    balloonHtml = balloonHtml,
    iconHref = DEFAULT_ICON_HREF,
    iconScale = "1.1",
    polyAlpha = if (hasSubPlots) 0x14 else 0x4D,
    lineWidth = lineWidth,
  )
  appendStyle(
    styleId = "$baseStyleId-in-progress",
    colorArgb = KmlBalloonWriter.STATUS_IN_PROGRESS_COLOR_ARGB,
    balloonHtml = balloonHtml,
    iconHref = IN_PROGRESS_ICON_HREF,
    iconScale = "1.15",
    polyAlpha = if (hasSubPlots) 0x22 else 0x66,
    lineWidth = lineWidth,
  )
  appendStyle(
    styleId = "$baseStyleId-completed",
    colorArgb = KmlBalloonWriter.STATUS_COMPLETED_COLOR_ARGB,
    balloonHtml = balloonHtml,
    iconHref = COMPLETED_ICON_HREF,
    iconScale = "1.2",
    polyAlpha = if (hasSubPlots) 0x2E else 0x80,
    lineWidth = lineWidth,
  )
  val usedStyles =
    layer.placemarks.mapTo(mutableSetOf()) {
      resolvePlacemarkStyleId(baseStyleId, it.status, it.markerSymbol)
    }
  if ("$baseStyleId-needs-review" in usedStyles) {
    appendStyle(
      styleId = "$baseStyleId-needs-review",
      colorArgb = KmlBalloonWriter.STATUS_NEEDS_REVIEW_COLOR_ARGB,
      balloonHtml = balloonHtml,
      iconHref = NEEDS_REVIEW_ICON_HREF,
      iconScale = "1.15",
      polyAlpha = if (hasSubPlots) 0x22 else 0x66,
      lineWidth = lineWidth,
    )
  }
  if ("$baseStyleId-flagged" in usedStyles) {
    appendStyle(
      styleId = "$baseStyleId-flagged",
      colorArgb = KmlBalloonWriter.STATUS_FLAGGED_COLOR_ARGB,
      balloonHtml = balloonHtml,
      iconHref = FLAGGED_ICON_HREF,
      iconScale = "1.15",
      polyAlpha = if (hasSubPlots) 0x22 else 0x66,
      lineWidth = lineWidth,
    )
  }
}

internal fun resolvePlacemarkStyleId(
  baseStyleId: String,
  status: String,
  markerSymbol: String,
): String =
  when (
    KmlPlacemarkStatus.resolvePlacemarkStatusSymbol(status = status, markerSymbol = markerSymbol)
  ) {
    "✓" -> "$baseStyleId-completed"
    "◐" -> "$baseStyleId-in-progress"
    "!" -> "$baseStyleId-needs-review"
    "✕" -> "$baseStyleId-flagged"
    else -> baseStyleId
  }
