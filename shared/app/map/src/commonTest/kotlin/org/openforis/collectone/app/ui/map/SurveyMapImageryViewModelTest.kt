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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.model.OfflineImageryType

/**
 * [SurveyMapImageryViewModel] on the sample data: what it reads from the repositories, how its
 * intents change its UI state, and that it changes nothing of [SurveyMapViewModel]'s.
 */
class SurveyMapImageryViewModelTest {
  @Test
  fun imagerySources_areThoseOfTheActiveSurveysOrganizations() {
    val f = MapViewModelFixture()
    val seeded = surveyMapImageryUiState(seededImageryData(f.store), SurveyMapImagerySession())
    assertEquals(seeded, f.imageryUiState)
    assertTrue(f.imageryUiState.availableImagerySources.any { it.id == SEEDED_IMAGERY_SOURCE_ID })
    assertTrue(f.imageryUiState.enabledImagerySources.isEmpty())
  }

  @Test
  fun intents_changeOnlyTheImageryState() {
    val f = MapViewModelFixture()
    val mapBefore = f.uiState

    f.imagery.selectBasemapType(BasemapType.SATELLITE)
    f.imagery.toggleImagerySource(SEEDED_IMAGERY_SOURCE_ID)
    f.imagery.toggleDownloadedImagery(OfflineImageryType.TERRAIN)

    assertEquals(BasemapType.SATELLITE, f.imageryUiState.selectedBasemapType)
    assertTrue(f.imageryUiState.isImagerySourceEnabled(SEEDED_IMAGERY_SOURCE_ID))
    assertTrue(f.imageryUiState.isDownloadedVisible(OfflineImageryType.SATELLITE))
    assertFalse(f.imageryUiState.isDownloadedVisible(OfflineImageryType.TERRAIN))
    assertEquals(mapBefore, f.uiState)
  }

  @Test
  fun mapIntents_leaveTheImageryStateAlone() {
    val f = MapViewModelFixture()
    f.imagery.selectBasemapType(BasemapType.SATELLITE)
    val imageryBefore = f.imageryUiState

    f.viewModel.updateLayersSheetOpen(true)
    f.viewModel.selectEntity(SEEDED_ENTITY_ID)
    f.viewModel.reset()

    assertEquals(imageryBefore, f.imageryUiState)
  }

  @Test
  fun reset_restoresTheDefaults() {
    val f = MapViewModelFixture()
    f.imagery.toggleBasemapType()
    f.imagery.toggleImagerySource(SEEDED_IMAGERY_SOURCE_ID)
    f.imagery.toggleDownloadedImagery(OfflineImageryType.SATELLITE)

    f.imagery.reset()

    assertEquals(BasemapType.NORMAL, f.imageryUiState.selectedBasemapType)
    assertTrue(f.imageryUiState.enabledImagerySourceIds.isEmpty())
    assertTrue(f.imageryUiState.isDownloadedSatelliteVisible)
  }
}
