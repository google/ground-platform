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
package org.openforis.collectone.web.ui.surveyeditor

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.map.Basemap
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.MapContent
import org.openforis.collectone.map.MapLayer
import org.openforis.collectone.map.StyleValue
import org.openforis.collectone.web.ui.surveyeditor.layermap.EXAMPLE_PREVIEW_DASH_PATTERN
import org.openforis.collectone.web.ui.surveyeditor.layermap.LAYER_EDITOR_BACKDROP_SOURCE
import org.openforis.collectone.web.ui.surveyeditor.layermap.layerEditorContent
import org.openforis.collectone.web.ui.surveyeditor.layermap.withBackdropPolygons

/**
 * The overlays of [LayerEditorMapContent.kt]'s builders that [LayerEditorGeometryTest] doesn't
 * cover: the backdrop polygons and example preview styling.
 */
class LayerEditorMapContentTest {
  private val ring = listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(1.0, 1.0))

  private fun plots(vararg keys: String) =
    EntityDataset(
      key = "plots",
      kind = DatasetKind.MAP_LAYER,
      id = "plot",
      displayName = "Plots",
      geometryType = GeometryType.POLYGON,
      keyProperty = "id",
      labelProperty = "id",
      properties = emptyList(),
      rows = keys.map { key -> EntityRow(key, emptyMap(), ring) },
    )

  @Test
  fun withBackdropPolygons_drawsUsableRingsUnderTheLayer() {
    val content = layerEditorContent(plots("a"), null, Color.Red, Basemap.None())
    val sliver = listOf(LatLng(0.0, 0.0), LatLng(1.0, 1.0))

    val withBackdrop = withBackdropPolygons(content, listOf(ring, sliver), Color.Blue)

    val backdrop = withBackdrop.sources.first()
    assertEquals(LAYER_EDITOR_BACKDROP_SOURCE, backdrop.id)
    assertEquals(listOf("backdrop-1"), backdrop.features.map { it.id }, "two-vertex rings dropped")
    assertEquals(content.sources, withBackdrop.sources.drop(1))
    assertTrue(withBackdrop.layers.take(3).all { it.sourceId == LAYER_EDITOR_BACKDROP_SOURCE })
    assertEquals(content.layers, withBackdrop.layers.drop(3))
  }

  @Test
  fun withBackdropPolygons_withoutUsableRings_returnsTheContentUnchanged() {
    val content = MapContent()

    assertSame(content, withBackdropPolygons(content, emptyList(), Color.Blue))
    assertSame(content, withBackdropPolygons(content, listOf(ring.take(2)), Color.Blue))
  }

  @Test
  fun layerEditorContent_examplePreviewUsesDashedLinesSofterFillAndDashedPin() {
    val dataset = plots("a")
    val normal = layerEditorContent(dataset, null, Color.Red, Basemap.None())
    val example =
      layerEditorContent(dataset, null, Color.Red, Basemap.None(), isExamplePreview = true)

    val normalLine =
      normal.layers.filterIsInstance<MapLayer.Line>().single {
        it.id == "layer-editor-line"
      }
    val exampleLine =
      example.layers.filterIsInstance<MapLayer.Line>().single {
        it.id == "layer-editor-line"
      }
    assertNull(normalLine.dashPattern)
    assertEquals(EXAMPLE_PREVIEW_DASH_PATTERN, exampleLine.dashPattern)

    val normalFill = normal.layers.filterIsInstance<MapLayer.Fill>().single()
    val exampleFill = example.layers.filterIsInstance<MapLayer.Fill>().single()
    val normalOpacity = (normalFill.opacity as StyleValue.Constant).value
    val exampleOpacity = (exampleFill.opacity as StyleValue.Constant).value
    assertTrue(exampleOpacity < normalOpacity, "Expected softer fill for example preview")

    val normalPinSvg = normal.icons.single().svg
    val examplePinSvg = example.icons.single().svg
    assertFalse("stroke-dasharray" in normalPinSvg)
    assertTrue("stroke-dasharray" in examplePinSvg)
  }
}
