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
package org.openforis.collectone.app.ui.map.content

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.ui.map.AppPin
import org.openforis.collectone.core.forms.ui.AppAccentColors
import org.openforis.collectone.core.forms.ui.AppStaticColors
import org.openforis.collectone.map.FeatureFilter
import org.openforis.collectone.map.MapLayer
import org.openforis.collectone.map.MarkerAnchor
import org.openforis.collectone.map.StyleValue

/** The style layers of a survey map, which draw the features of its sources by their properties. */
internal object SurveyMapStyleLayers {
  /** Always the same layers, so content changes only update source data and paint. */
  internal fun layers(
    satellite: Boolean,
    palette: Map<String, Color>,
    pinIds: List<String>,
  ): List<MapLayer> {
    val strokeColor = StyleValue.Match(SurveyMapContent.PROP_STROKE, palette, Color.Gray)
    return savedAreaLayers(satellite) +
      navigationTargetLayer() +
      entityShapeLayers(palette, strokeColor) +
      SurveyMapHover.shapeLayers(strokeColor) +
      entitySubPlotLayers(palette) +
      navigationLineLayers() +
      entityPointLayers(strokeColor, pinIds) +
      SurveyMapHover.pinLayer(pinIds) +
      formAndDraftLayers()
  }

  private val navigationCyan = AppAccentColors.MapNavigationCyan

  /**
   * Outlines of saved areas, below everything else: satellite areas dashed, terrain areas solid, in
   * App static colors that read on the current basemap.
   */
  private fun savedAreaLayers(satellite: Boolean) =
    listOf(
      MapLayer.Line(
        id = "saved-satellite-outline",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_SAVED_SATELLITE),
        color =
          StyleValue.Constant(if (satellite) AppStaticColors.Yellow else AppStaticColors.Blue),
        width = StyleValue.Constant(2.5.dp),
        dashPattern = listOf(3f, 2f),
      ),
      MapLayer.Line(
        id = "saved-terrain-outline",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_SAVED_TERRAIN),
        color = StyleValue.Constant(if (satellite) Color.White else AppStaticColors.Purple),
        width = StyleValue.Constant(2.5.dp),
      ),
    )

  private fun navigationTargetLayer() =
    MapLayer.Circle(
      id = "navigation-target",
      sourceId = SurveyMapContent.OVERLAY_SOURCE,
      filter = kind(SurveyMapContent.KIND_NAV_TARGET),
      color = StyleValue.Constant(navigationCyan.copy(alpha = 0.22f)),
      radius = StyleValue.Constant(28.dp),
      strokeColor = StyleValue.Constant(navigationCyan),
      strokeWidth = 3.dp,
    )

  private fun entityShapeLayers(palette: Map<String, Color>, strokeColor: StyleValue<Color>) =
    listOf(
      MapLayer.Fill(
        id = "entity-fill",
        sourceId = SurveyMapContent.ENTITY_SOURCE,
        filter = kind(SurveyMapContent.KIND_POLYGON),
        color = StyleValue.Match(SurveyMapContent.PROP_FILL, palette, Color.Gray),
        opacity =
          StyleValue.Match(
            SurveyMapContent.PROP_FILL_STYLE,
            mapOf(
              SurveyMapContent.FillStyle.SELECTED_SUBPLOTS to 0.10f,
              SurveyMapContent.Variant.SELECTED to 0.52f,
              SurveyMapContent.Variant.SELECTED_PENDING to 0.35f,
              SurveyMapContent.Variant.PENDING to 0.14f,
            ),
            0.28f,
          ),
      ),
      MapLayer.Line(
        id = "entity-outline",
        sourceId = SurveyMapContent.ENTITY_SOURCE,
        filter =
          FeatureFilter.All(
            listOf(kind(SurveyMapContent.KIND_POLYGON), FeatureFilter.Not(pendingFilter))
          ),
        color = strokeColor,
        width = outlineWidth,
      ),
      MapLayer.Line(
        id = "entity-outline-pending",
        sourceId = SurveyMapContent.ENTITY_SOURCE,
        filter = FeatureFilter.All(listOf(kind(SurveyMapContent.KIND_POLYGON), pendingFilter)),
        color = strokeColor,
        width = outlineWidth,
        dashPattern = listOf(2.6f, 1.8f),
      ),
      MapLayer.Line(
        id = "entity-line-casing",
        sourceId = SurveyMapContent.ENTITY_SOURCE,
        filter = kind(SurveyMapContent.KIND_LINE),
        color = StyleValue.Constant(AppAccentColors.MapInk),
        width = StyleValue.Constant(6.5.dp),
        opacity = StyleValue.Constant(0.85f),
      ),
      MapLayer.Line(
        id = "entity-line",
        sourceId = SurveyMapContent.ENTITY_SOURCE,
        filter = kind(SurveyMapContent.KIND_LINE),
        color = strokeColor,
        width =
          StyleValue.Match(
            SurveyMapContent.PROP_VARIANT,
            mapOf(
              SurveyMapContent.Variant.SELECTED to 4.4.dp,
              SurveyMapContent.Variant.SELECTED_PENDING to 4.4.dp,
            ),
            3.2.dp,
          ),
      ),
    )

  /**
   * Hollow ground-scaled sub-plot rings of the selected plot: a layer-colored stroke over a wider
   * white halo so each ring stays readable on both satellite and terrain basemaps without obscuring
   * the imagery inside it.
   */
  private fun entitySubPlotLayers(palette: Map<String, Color>) =
    listOf(
      MapLayer.Line(
        id = "entity-subplots-halo",
        sourceId = SurveyMapContent.ENTITY_SOURCE,
        filter = kind(SurveyMapContent.KIND_SUBPLOT),
        color = StyleValue.Constant(Color.White),
        width = StyleValue.Constant(3.dp),
      ),
      MapLayer.Line(
        id = "entity-subplots",
        sourceId = SurveyMapContent.ENTITY_SOURCE,
        filter = kind(SurveyMapContent.KIND_SUBPLOT),
        color = StyleValue.Match(SurveyMapContent.PROP_FILL, palette, Color.Gray),
        width = StyleValue.Constant(1.5.dp),
      ),
    )

  private fun navigationLineLayers() =
    listOf(
      MapLayer.Line(
        id = "navigation-casing",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_NAV),
        color = StyleValue.Constant(AppAccentColors.MapNavigationDark),
        width = StyleValue.Constant(6.5.dp),
        opacity = StyleValue.Constant(0.9f),
      ),
      MapLayer.Line(
        id = "navigation-line",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_NAV),
        color = StyleValue.Constant(navigationCyan),
        width = StyleValue.Constant(3.6.dp),
        dashPattern = listOf(2.2f, 1.3f),
      ),
    )

  private fun entityPointLayers(strokeColor: StyleValue<Color>, pinIds: List<String>) =
    listOf(
      MapLayer.Circle(
        id = "entity-vertices",
        sourceId = SurveyMapContent.ENTITY_SOURCE,
        filter = kind(SurveyMapContent.KIND_VERTEX),
        color = StyleValue.Constant(Color.White),
        radius =
          StyleValue.Match(
            SurveyMapContent.PROP_VERTEX_SIZE,
            mapOf(
              "polygon-selected" to 4.2.dp,
              "polygon" to 3.2.dp,
              "line-selected" to 4.4.dp,
              "line" to 3.4.dp,
            ),
            3.2.dp,
          ),
        strokeColor = strokeColor,
        strokeWidth = 2.dp,
      ),
      MapLayer.Symbol(
        id = "entity-pins",
        sourceId = SurveyMapContent.ENTITY_SOURCE,
        filter = kind(SurveyMapContent.KIND_POINT),
        iconId =
          StyleValue.Match(
            SurveyMapContent.PROP_PIN,
            pinIds.associateWith { it },
            pinIds.firstOrNull() ?: "",
          ),
        iconSize =
          StyleValue.Match(
            SurveyMapContent.PROP_VARIANT,
            mapOf(
              SurveyMapContent.Variant.SELECTED to 1.85f,
              SurveyMapContent.Variant.SELECTED_PENDING to 1.85f,
            ),
            1.5f,
          ),
        iconAnchor = MarkerAnchor.BOTTOM,
        // Moves the pin down so its tip, not the bottom of its shadow, sits on the location.
        iconOffset = DpOffset(0.dp, (AppPin.HEIGHT - AppPin.TIP_Y).toFloat().dp),
      ),
    )

  private fun formAndDraftLayers() =
    listOf(
      // Geometry answers already held by the open form: settled in-flow style, above the entities.
      MapLayer.Fill(
        id = "form-geometry-fill",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_FORM_POLYGON),
        color = StyleValue.Constant(draftColor),
        opacity = StyleValue.Constant(0.18f),
      ),
      MapLayer.Line(
        id = "form-geometry-outline",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter =
          FeatureFilter.In(
            SurveyMapContent.PROP_KIND,
            setOf(SurveyMapContent.KIND_FORM_LINE, SurveyMapContent.KIND_FORM_POLYGON),
          ),
        color = StyleValue.Constant(draftColor),
        width = StyleValue.Constant(2.5.dp),
      ),
      MapLayer.Circle(
        id = "form-geometry-vertices",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_FORM_VERTEX),
        color = StyleValue.Constant(Color.White),
        radius = StyleValue.Constant(3.6.dp),
        strokeColor = StyleValue.Constant(draftColor),
        strokeWidth = 2.dp,
      ),
      MapLayer.Circle(
        id = "form-geometry-points",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_FORM_POINT),
        color = StyleValue.Constant(Color.White),
        radius = StyleValue.Constant(6.dp),
        strokeColor = StyleValue.Constant(draftColor),
        strokeWidth = 3.dp,
      ),
      // The geometry being drawn for a form question sits above every entity.
      MapLayer.Fill(
        id = "draft-fill",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_DRAFT_POLYGON),
        color = StyleValue.Constant(draftColor),
        opacity = StyleValue.Constant(0.3f),
      ),
      MapLayer.Line(
        id = "draft-outline",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter =
          FeatureFilter.In(
            SurveyMapContent.PROP_KIND,
            setOf(SurveyMapContent.KIND_DRAFT_LINE, SurveyMapContent.KIND_DRAFT_POLYGON),
          ),
        color = StyleValue.Constant(draftColor),
        width = StyleValue.Constant(3.4.dp),
        dashPattern = listOf(2.2f, 1.3f),
      ),
      MapLayer.Circle(
        id = "draft-vertices",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_DRAFT_VERTEX),
        color = StyleValue.Constant(Color.White),
        radius = StyleValue.Constant(5.dp),
        strokeColor = StyleValue.Constant(draftColor),
        strokeWidth = 2.5.dp,
      ),
      // The vertex to click to close the polygon: larger and filled, so it reads as a target.
      MapLayer.Circle(
        id = "draft-closing-vertex",
        sourceId = SurveyMapContent.OVERLAY_SOURCE,
        filter = kind(SurveyMapContent.KIND_DRAFT_CLOSING_VERTEX),
        color = StyleValue.Constant(draftColor),
        radius = StyleValue.Constant(7.dp),
        strokeColor = StyleValue.Constant(Color.White),
        strokeWidth = 2.5.dp,
      ),
    )

  /** Stroke and fill of a geometry being drawn; legible on streets and satellite basemaps. */
  private val draftColor = AppAccentColors.MapDraftAmber

  private fun kind(kind: String) = FeatureFilter.Equals(SurveyMapContent.PROP_KIND, kind)

  private val pendingFilter =
    FeatureFilter.In(
      SurveyMapContent.PROP_VARIANT,
      setOf(SurveyMapContent.Variant.PENDING, SurveyMapContent.Variant.SELECTED_PENDING),
    )

  private val outlineWidth =
    StyleValue.Match(
      SurveyMapContent.PROP_VARIANT,
      mapOf(
        SurveyMapContent.Variant.SELECTED to 3.8.dp,
        SurveyMapContent.Variant.SELECTED_PENDING to 3.8.dp,
      ),
      2.3.dp,
    )
}
