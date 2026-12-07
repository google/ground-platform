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
package org.openforis.collectone.app.ui.map

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.domain.model.ImagerySourceType

/**
 * [SurveyMapImageryUiState.isEarthEngineLayerShown], which decides whether the map carries the
 * "Powered by Google Earth Engine" attribution: only while an Earth Engine layer is drawn.
 */
class SurveyMapImageryUiStateTest {
  private val earthEngine =
    ImagerySource(id = "ee", name = "Earth Engine", type = ImagerySourceType.EARTH_ENGINE)
  private val otherEarthEngine =
    ImagerySource(id = "ee-2", name = "Earth Engine 2", type = ImagerySourceType.EARTH_ENGINE)
  private val xyz =
    ImagerySource(
      id = "xyz",
      name = "Tiles",
      urlTemplate = "https://tiles.example/{z}/{x}/{y}.png",
      type = ImagerySourceType.XYZ_TILES,
    )
  private val tileUrl = "https://earthengine.example/tiles/{z}/{x}/{y}"

  /** A survey whose organizations offer an Earth Engine source and an XYZ one. */
  private val configured =
    SurveyMapImageryUiState(
      allUsersImagerySources = listOf(earthEngine, xyz),
      activeSurveyOrganizationImagerySources = listOf(otherEarthEngine),
    )

  @Test
  fun configuredButSwitchedOff_isNotShown() {
    assertFalse(SurveyMapImageryUiState().isEarthEngineLayerShown)
    assertFalse(configured.isEarthEngineLayerShown)
    // A tile URL left over for a source that is switched off draws nothing either.
    assertFalse(
      configured
        .copy(resolvedOverlayTileUrls = mapOf(earthEngine.id to tileUrl))
        .isEarthEngineLayerShown
    )
  }

  @Test
  fun switchedOn_isShownOnlyOnceItsTilesResolve() {
    val enabled = configured.copy(enabledImagerySourceIds = setOf(earthEngine.id))
    // Still resolving, or failed to resolve: the layer is skipped, so there is nothing to credit.
    assertFalse(enabled.isEarthEngineLayerShown)
    assertFalse(
      enabled.copy(resolvedOverlayTileUrls = mapOf(earthEngine.id to " ")).isEarthEngineLayerShown
    )
    // The tiles of another, switched-off source don't count.
    assertFalse(
      enabled
        .copy(resolvedOverlayTileUrls = mapOf(otherEarthEngine.id to tileUrl))
        .isEarthEngineLayerShown
    )

    assertTrue(
      enabled
        .copy(resolvedOverlayTileUrls = mapOf(earthEngine.id to tileUrl))
        .isEarthEngineLayerShown
    )
  }

  @Test
  fun anEarthEngineSourceOfTheSurveysOrganization_countsToo() {
    assertTrue(
      configured
        .copy(
          enabledImagerySourceIds = setOf(otherEarthEngine.id),
          resolvedOverlayTileUrls = mapOf(otherEarthEngine.id to tileUrl),
        )
        .isEarthEngineLayerShown
    )
  }

  @Test
  fun otherImagery_isNotEarthEngine() {
    assertFalse(configured.copy(enabledImagerySourceIds = setOf(xyz.id)).isEarthEngineLayerShown)
  }

  @Test
  fun aSourceThatIsNoLongerAvailable_isNotShown() {
    val stale =
      SurveyMapImageryUiState(
        allUsersImagerySources = listOf(xyz),
        enabledImagerySourceIds = setOf(earthEngine.id),
        resolvedOverlayTileUrls = mapOf(earthEngine.id to tileUrl),
      )
    assertFalse(stale.isEarthEngineLayerShown)
  }

  @Test
  fun pinnedScene_isShownWhileItHasTilesToDraw() {
    val scene = ImagerySource(id = "scene", name = "Scene", urlTemplate = tileUrl)
    assertTrue(SurveyMapImageryUiState(pinnedSceneOverlay = scene).isEarthEngineLayerShown)
    assertFalse(
      SurveyMapImageryUiState(pinnedSceneOverlay = scene.copy(urlTemplate = ""))
        .isEarthEngineLayerShown
    )
  }
}
