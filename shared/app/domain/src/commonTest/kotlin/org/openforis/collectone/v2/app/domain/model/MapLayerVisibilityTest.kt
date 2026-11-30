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
package org.openforis.collectone.v2.app.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

/** Showing and hiding Map layers in a survey's layer list. */
class MapLayerVisibilityTest {
  private fun layer(id: String, isVisible: Boolean) =
    MapLayerItem(id = id, label = id, colorHex = 0, geometryType = null, isVisible = isVisible)

  private fun entity(layerId: String) =
    GeospatialEntityItem(
      id = "e",
      label = "e",
      datasetId = "d",
      datasetName = "d",
      layerId = layerId,
      geoId = "",
      geometry = null,
      areaHectares = 0.0,
      perimeterMeters = 0,
      colorHex = 0,
      properties = emptyMap(),
      submissions = emptyList(),
    )

  private val layers = listOf(layer("parcels", isVisible = true), layer("plots", isVisible = false))

  @Test
  fun withLayerVisible_changesOnlyThatLayer() {
    assertEquals(
      listOf(layer("parcels", isVisible = false), layer("plots", isVisible = false)),
      layers.withLayerVisible("parcels", visible = false),
    )
    assertEquals(
      listOf(layer("parcels", isVisible = true), layer("plots", isVisible = true)),
      layers.withLayerVisible("plots", visible = true),
    )
  }

  @Test
  fun withLayerVisible_forAnUnknownLayer_changesNothing() {
    assertEquals(layers, layers.withLayerVisible("missing", visible = false))
  }

  @Test
  fun showingLayerOf_showsTheLayerThatDrawsTheFeature() {
    assertEquals(
      listOf(layer("parcels", isVisible = true), layer("plots", isVisible = true)),
      layers.showingLayerOf(entity(layerId = "plots")),
    )
  }

  @Test
  fun showingLayerOf_withoutAFeatureOrItsLayer_changesNothing() {
    assertEquals(layers, layers.showingLayerOf(null))
    assertEquals(layers, layers.showingLayerOf(entity(layerId = "missing")))
  }
}
