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
package org.openforis.collectone.web.ui.surveyeditor.layermap

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.formatHexColorCss
import org.openforis.collectone.app.ui.map.AppPin
import org.openforis.collectone.map.Basemap
import org.openforis.collectone.map.FeatureFilter
import org.openforis.collectone.map.GeoJsonSource
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.MapContent
import org.openforis.collectone.map.MapFeature
import org.openforis.collectone.map.MapIcon
import org.openforis.collectone.map.MapLayer
import org.openforis.collectone.map.MarkerAnchor
import org.openforis.collectone.map.StyleValue

// The map content (sources, style layers, and overlays) the Map layer editor's map draws. Pure
// functions of the layer and its selection, kept apart from the composable so they can be tested.

internal const val LAYER_EDITOR_SOURCE = "layer-editor-features"

/** Feature property marking the selected row (`"true"` or `"false"`). */
internal const val LAYER_EDITOR_SELECTED = "selected"

internal const val LAYER_EDITOR_CENTROIDS_SOURCE = "layer-editor-centroids"

/** Dash pattern applied to illustrative example lines and polygon outlines. */
internal val EXAMPLE_PREVIEW_DASH_PATTERN = listOf(4f, 3f)

private const val EXAMPLE_FILL_OPACITY_SCALE = 0.45f
private const val EXAMPLE_MAX_FILL_OPACITY = 0.16f
private const val EXAMPLE_LINE_OPACITY = 0.8f
private const val EXAMPLE_CENTROID_ALPHA = 0.55f

/**
 * What [InteractiveLayerMapCard] draws with the map's style layers: every row of [dataset] as a
 * feature styled like the layer, with the [selectedRow] haloed and on top.
 *
 * When [isExamplePreview] is true, features are rendered in a softer preview style (dashed lines,
 * lighter fills, and dashed translucent pins) so they are unmistakably illustrative examples rather
 * than saved survey features.
 *
 * Non-point features also emit a centroid point in [LAYER_EDITOR_CENTROIDS_SOURCE] rendered with a
 * [MapLayer.Circle] so small polygons (such as 30 m × 30 m sample plots spaced across a region or
 * country) remain visible at low and medium zoom levels where Mapbox's tile simplification drops
 * sub-pixel polygon rings.
 */
internal fun layerEditorContent(
  dataset: EntityDataset,
  selectedRow: String?,
  layerColor: Color,
  basemap: Basemap,
  isExamplePreview: Boolean = false,
): MapContent {
  val sortedRows = dataset.rows.sortedBy { it.key == selectedRow }
  val features = sortedRows.mapNotNull { row ->
    val geometry = row.geometry.toMapGeometry(dataset.geometryType) ?: return@mapNotNull null
    MapFeature(
      id = row.key,
      geometry = geometry,
      properties = mapOf(LAYER_EDITOR_SELECTED to (row.key == selectedRow).toString()),
    )
  }
  val centroidFeatures =
    if (dataset.geometryType == GeometryType.POINT) {
      emptyList()
    } else {
      sortedRows.mapNotNull { row ->
        val center = row.geometry.centroidOrNull() ?: return@mapNotNull null
        MapFeature(
          id = row.key,
          geometry = Geometry.Point(center),
          properties = mapOf(LAYER_EDITOR_SELECTED to (row.key == selectedRow).toString()),
        )
      }
    }
  val pinColor = formatHexColorCss(layerColor.toArgb().toLong())
  val iconName = dataset.style.iconName
  val pin =
    MapIcon(
      AppPin.iconId(pinColor, iconName, isPending = isExamplePreview),
      AppPin.svg(pinColor, iconName, isPending = isExamplePreview),
    )
  return MapContent(
    basemap = basemap,
    sources =
      listOf(
        GeoJsonSource(LAYER_EDITOR_SOURCE, features),
        GeoJsonSource(LAYER_EDITOR_CENTROIDS_SOURCE, centroidFeatures),
      ),
    layers = layerEditorStyleLayers(dataset, layerColor, pin, isExamplePreview),
    icons = listOf(pin),
  )
}

/**
 * The style layers of [layerEditorContent]: fills, a halo under the selected feature, casings and
 * lines, the centroid dots, and [pin] for point features.
 */
private fun layerEditorStyleLayers(
  dataset: EntityDataset,
  layerColor: Color,
  pin: MapIcon,
  isExamplePreview: Boolean,
): List<MapLayer> {
  val stroke = dataset.style.strokeWidth.toFloat().dp
  val src = LAYER_EDITOR_SOURCE
  val points = FeatureFilter.GeometryTypeIs(GeometryType.POINT)
  val notPoints = FeatureFilter.Not(points)
  val isSelected = FeatureFilter.Equals(LAYER_EDITOR_SELECTED, "true")
  val casing =
    if (isExamplePreview) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.35f)
  val halo = Color.White.copy(alpha = 0.9f)
  val fillOpacity =
    if (isExamplePreview) {
      (dataset.style.fillOpacity.toFloat() * EXAMPLE_FILL_OPACITY_SCALE).coerceAtMost(
        EXAMPLE_MAX_FILL_OPACITY
      )
    } else {
      dataset.style.fillOpacity.toFloat()
    }
  val dashPattern = if (isExamplePreview) EXAMPLE_PREVIEW_DASH_PATTERN else null
  val lineOpacity = if (isExamplePreview) EXAMPLE_LINE_OPACITY else 1f
  val centroidColor =
    if (isExamplePreview) layerColor.copy(alpha = EXAMPLE_CENTROID_ALPHA) else layerColor
  return listOf(
    MapLayer.Fill(
      id = "layer-editor-fill",
      sourceId = src,
      color = StyleValue.Constant(layerColor),
      opacity = StyleValue.Constant(fillOpacity),
    ),
    MapLayer.Line(
      id = "layer-editor-halo",
      sourceId = src,
      filter = FeatureFilter.All(listOf(notPoints, isSelected)),
      color = StyleValue.Constant(halo),
      width = StyleValue.Constant(stroke + 6.dp),
    ),
    MapLayer.Line(
      id = "layer-editor-casing",
      sourceId = src,
      filter = notPoints,
      color = StyleValue.Constant(casing),
      width = StyleValue.Constant(stroke + 2.dp),
      dashPattern = dashPattern,
      opacity = StyleValue.Constant(lineOpacity),
    ),
    MapLayer.Line(
      id = "layer-editor-line",
      sourceId = src,
      filter = notPoints,
      color = StyleValue.Constant(layerColor),
      width = StyleValue.Constant(stroke),
      dashPattern = dashPattern,
      opacity = StyleValue.Constant(lineOpacity),
    ),
    MapLayer.Circle(
      id = "layer-editor-centroid",
      sourceId = LAYER_EDITOR_CENTROIDS_SOURCE,
      color = StyleValue.Constant(centroidColor),
      radius = StyleValue.Match(LAYER_EDITOR_SELECTED, mapOf("true" to 6.dp), 4.dp),
      strokeColor = StyleValue.Constant(Color.White),
      strokeWidth = 1.5.dp,
    ),
    // Points are drawn as the same app pin the survey map uses: layer color and icon.
    MapLayer.Symbol(
      id = "layer-editor-point",
      sourceId = src,
      filter = points,
      iconId = StyleValue.Constant(pin.id),
      iconSize = StyleValue.Match(LAYER_EDITOR_SELECTED, mapOf("true" to 1.85f), 1.5f),
      iconAnchor = MarkerAnchor.BOTTOM,
      // Moves the pin down so its tip, not the bottom of its shadow, sits on the location.
      iconOffset = DpOffset(0.dp, (AppPin.HEIGHT - AppPin.TIP_Y).toFloat().dp),
    ),
  )
}

internal const val LAYER_EDITOR_BACKDROP_SOURCE = "layer-editor-backdrop"

/**
 * Draws [polygons] (such as the survey area boundary) underneath the layer's own features so the
 * organizer has spatial context while previewing or editing map features.
 */
internal fun withBackdropPolygons(
  content: MapContent,
  polygons: List<List<LatLng>>,
  outlineColor: Color,
): MapContent {
  val validRings = polygons.filter { it.size >= 3 }
  if (validRings.isEmpty()) return content
  val features = validRings.mapIndexed { idx, ring ->
    MapFeature(
      id = "backdrop-${idx + 1}",
      geometry = Geometry.Polygon(listOf(ring.map { it })),
    )
  }
  val backdropLayers =
    listOf(
      MapLayer.Fill(
        id = "layer-editor-backdrop-fill",
        sourceId = LAYER_EDITOR_BACKDROP_SOURCE,
        color = StyleValue.Constant(outlineColor),
        opacity = StyleValue.Constant(0.08f),
      ),
      MapLayer.Line(
        id = "layer-editor-backdrop-casing",
        sourceId = LAYER_EDITOR_BACKDROP_SOURCE,
        color = StyleValue.Constant(Color.White.copy(alpha = 0.7f)),
        width = StyleValue.Constant(3.dp),
      ),
      MapLayer.Line(
        id = "layer-editor-backdrop-line",
        sourceId = LAYER_EDITOR_BACKDROP_SOURCE,
        color = StyleValue.Constant(outlineColor),
        width = StyleValue.Constant(1.75.dp),
      ),
    )
  return content.copy(
    sources = listOf(GeoJsonSource(LAYER_EDITOR_BACKDROP_SOURCE, features)) + content.sources,
    layers = backdropLayers + content.layers,
  )
}

/**
 * These vertices as a map geometry of [kind], or the simplest geometry they can form while still
 * being drawn (e.g. a two-vertex polygon renders as a line).
 */
internal fun List<LatLng>.toMapGeometry(kind: GeometryType): Geometry? {
  val pts = map { it }
  return when {
    pts.isEmpty() -> null
    pts.size == 1 || kind == GeometryType.POINT -> Geometry.Point(pts.first())
    kind == GeometryType.POLYGON && pts.size >= 3 -> Geometry.Polygon(listOf(pts))
    else -> Geometry.LineString(pts)
  }
}
