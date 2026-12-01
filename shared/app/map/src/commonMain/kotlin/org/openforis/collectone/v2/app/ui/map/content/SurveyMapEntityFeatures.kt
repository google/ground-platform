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
package org.openforis.collectone.v2.app.ui.map.content

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.app.domain.model.BasemapType
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MapLayerItem
import org.openforis.collectone.v2.app.domain.model.formatHexColorCss
import org.openforis.collectone.v2.app.ui.map.AppPin
import org.openforis.collectone.v2.app.ui.map.EntityGeometry
import org.openforis.collectone.v2.app.ui.map.EntitySubPlots
import org.openforis.collectone.v2.app.ui.map.SurveyMapIds
import org.openforis.collectone.v2.app.ui.map.SurveyMapScene
import org.openforis.collectone.v2.app.ui.map.SurveyMarker
import org.openforis.collectone.v2.core.sampling.SampleDesign
import org.openforis.collectone.v2.map.Geometry
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.map.MapFeature
import org.openforis.collectone.v2.map.MapIcon
import org.openforis.collectone.v2.map.MapMarker
import org.openforis.collectone.v2.map.MarkerAnchor

/** The map features and markers of a survey map's entities. */
internal object SurveyMapEntityFeatures {
  /** Map features and markers of a scene's entities, with the colors and pins they use. */
  internal class EntityParts(scene: SurveyMapScene) {
    val palette = linkedMapOf<String, Color>()
    val icons = linkedMapOf<String, MapIcon>()
    val features = mutableListOf<MapFeature>()
    val markers = mutableListOf<Pair<MapMarker, SurveyMarker>>()
    private val satellite = scene.basemapType == BasemapType.SATELLITE

    init {
      val layersById = scene.layers.associateBy { it.id }
      val layersByDatasetId =
        scene.layers
          .mapNotNull { layer -> layer.datasetId?.takeIf { it.isNotBlank() }?.let { it to layer } }
          .toMap()
      // Selected last, so it draws above the rest in its layers and among the markers.
      val ordered =
        if (scene.clusters != null) emptyList()
        else scene.entities.sortedBy { it.id == scene.selectedEntityId }
      for (entity in ordered) {
        val geometry = entity.geometry ?: continue
        val layer = layersById[entity.layerId] ?: layersByDatasetId[entity.datasetId]
        add(
          entity,
          geometry,
          layer,
          selected = entity.id == scene.selectedEntityId,
          pending = entity.id in scene.pendingIds,
        )
      }
    }

    private fun colorKey(hex: Long): String {
      val key = "#" + (hex and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()
      palette.getOrPut(key) { Color(0xFF000000 or (hex and 0xFFFFFF)) }
      return key
    }

    private fun add(
      entity: GeospatialEntityItem,
      geometry: Geometry,
      layer: MapLayerItem?,
      selected: Boolean,
      pending: Boolean,
    ) {
      val variant =
        when {
          selected && pending -> SurveyMapContent.Variant.SELECTED_PENDING
          selected -> SurveyMapContent.Variant.SELECTED
          pending -> SurveyMapContent.Variant.PENDING
          else -> SurveyMapContent.Variant.NORMAL
        }
      val layerColor = entity.mapColorHex(layer)
      val stroke = if (selected && satellite) colorKey(0xFFFFFF) else colorKey(layerColor)
      val common =
        mapOf(SurveyMapContent.PROP_VARIANT to variant, SurveyMapContent.PROP_STROKE to stroke)
      val subPlots = if (selected) EntitySubPlots.resolve(entity, layer) else emptyList()
      val hasSubPlots = subPlots.isNotEmpty()
      if (geometry.type == GeometryType.POINT) {
        val pinColor = formatHexColorCss(layerColor)
        val pinId = AppPin.iconId(pinColor, layer?.iconName, pending)
        icons.getOrPut(pinId) { MapIcon(pinId, AppPin.svg(pinColor, layer?.iconName, pending)) }
        features +=
          MapFeature(
            SurveyMapIds.entity(entity.id),
            geometry,
            common +
              mapOf(
                SurveyMapContent.PROP_KIND to SurveyMapContent.KIND_POINT,
                SurveyMapContent.PROP_PIN to pinId,
              ),
          )
      } else {
        addShape(entity.id, geometry, common, colorKey(layerColor), selected, hasSubPlots)
      }
      if (hasSubPlots) {
        addSubPlots(entity.id, subPlots, layer?.sampleDesign, common, colorKey(layerColor))
      }
      markers += marker(entity, geometry, Color(layerColor), selected, pending, hasSubPlots)
    }

    /** A line or polygon of entity [id], plus a circle per vertex. */
    private fun addShape(
      id: String,
      geometry: Geometry,
      common: Map<String, String>,
      fill: String,
      selected: Boolean,
      hasSubPlots: Boolean,
    ) {
      val isPolygon = geometry.type == GeometryType.POLYGON
      val fillStyle =
        if (isPolygon && selected && hasSubPlots) {
          SurveyMapContent.FillStyle.SELECTED_SUBPLOTS
        } else {
          common.getValue(SurveyMapContent.PROP_VARIANT)
        }
      features +=
        MapFeature(
          SurveyMapIds.entity(id),
          geometry,
          common +
            mapOf(
              SurveyMapContent.PROP_KIND to
                if (isPolygon) SurveyMapContent.KIND_POLYGON else SurveyMapContent.KIND_LINE,
              SurveyMapContent.PROP_FILL to fill,
              SurveyMapContent.PROP_FILL_STYLE to fillStyle,
            ),
        )
      val size = (if (isPolygon) "polygon" else "line") + if (selected) "-selected" else ""
      EntityGeometry.vertices(geometry).forEachIndexed { i, vertex ->
        features +=
          MapFeature(
            SurveyMapIds.vertex(id, i),
            Geometry.Point(vertex),
            common +
              mapOf(
                SurveyMapContent.PROP_KIND to SurveyMapContent.KIND_VERTEX,
                SurveyMapContent.PROP_VERTEX_SIZE to size,
              ),
          )
      }
    }

    /** Hollow ground-scaled square boxes for the selected plot's sub-plot sample points. */
    private fun addSubPlots(
      id: String,
      subPlots: List<LatLng>,
      design: SampleDesign?,
      common: Map<String, String>,
      fill: String,
    ) {
      val sizeM = EntitySubPlots.sizeM(design, subPlots)
      subPlots.forEachIndexed { index, center ->
        features +=
          MapFeature(
            SurveyMapIds.subPlot(id, index),
            Geometry.Polygon(listOf(EntitySubPlots.groundSquare(center, sizeM))),
            common +
              mapOf(
                SurveyMapContent.PROP_KIND to SurveyMapContent.KIND_SUBPLOT,
                SurveyMapContent.PROP_FILL to fill,
              ),
          )
      }
    }

    private fun marker(
      entity: GeospatialEntityItem,
      geometry: Geometry,
      color: Color,
      selected: Boolean,
      pending: Boolean,
      hasSubPlots: Boolean,
    ): Pair<MapMarker, SurveyMarker> {
      val label = entity.label.substringBefore(" •").ifBlank { entity.id }
      val status =
        if (entity.hasMarkerSymbol) {
          SurveyMarker.StatusBadge(entity.markerSymbol, Color(entity.markerColorHex))
        } else {
          null
        }
      return when {
        geometry.type == GeometryType.POINT ->
          MapMarker(
            SurveyMapIds.entity(entity.id),
            geometry.representativePoint,
            MarkerAnchor.TOP,
            DpOffset(0.dp, 6.dp),
            collides = true,
          ) to SurveyMarker.PinLabel(label, color, selected, pending, status)
        selected && hasSubPlots && geometry.type == GeometryType.POLYGON -> {
          // Place the pill below the selected plot so it doesn't obscure internal sub-plot rings.
          val bounds = geometry.bounds()
          MapMarker(
            SurveyMapIds.entity(entity.id),
            LatLng(bounds.south, bounds.center.longitude),
            MarkerAnchor.TOP,
            DpOffset(0.dp, 8.dp),
            collides = true,
          ) to SurveyMarker.GeometryPill(label, color, selected, pending, status)
        }
        else ->
          MapMarker(
            SurveyMapIds.entity(entity.id),
            EntityGeometry.labelPosition(geometry),
            MarkerAnchor.CENTER,
            collides = true,
          ) to SurveyMarker.GeometryPill(label, color, selected, pending, status)
      }
    }
  }
}
