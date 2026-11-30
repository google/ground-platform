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
package org.openforis.collectone.v2.app.ui.dashboard

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.v2.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase

/** Which exports the datasets of the active survey offer, on [DashboardFixture]. */
class DashboardExportsViewModelTest {
  @Test
  fun exportOptions_scopesProfilePlansOnlyToDatasetsWithMappedFields() {
    val f = DashboardFixture()
    val viewModel =
      DashboardExportsViewModel(
        surveyRepository = f.surveyRepository,
        libraryRepository = LibraryRepositoryImpl(f.store),
        resolveLibraryUseCase = ResolveLibraryUseCase(),
        exportSurveyData = ExportSurveyDataUseCase(),
        surveyEditorRepository = f.surveyEditorRepository,
      )
    val exportOptions = viewModel.uiState.value.exportOptions

    // Coffee parcels link properties to EUDR concepts, so they receive the EUDR GeoJSON profile.
    val parcels = assertNotNull(exportOptions["coffee_parcels"])
    assertTrue(parcels.hasGeometry)
    assertEquals(listOf("eudr_geojson"), parcels.profilePlans.map { it.profile.id })

    // Other map layers in the same survey have no fields mapped to EUDR concepts, so they only
    // offer plain GeoJSON and no extraneous EUDR GeoJSON profile.
    val shadePlots = assertNotNull(exportOptions["shade_monitoring_plots"])
    assertTrue(shadePlots.hasGeometry)
    assertTrue(shadePlots.profilePlans.isEmpty())
    assertNull(viewModel.exportWithProfile("shade_monitoring_plots", "eudr_geojson"))

    val washingStations = assertNotNull(exportOptions["washing_stations"])
    assertTrue(washingStations.hasGeometry)
    assertTrue(washingStations.profilePlans.isEmpty())
    assertNull(viewModel.exportWithProfile("washing_stations", "eudr_geojson"))
  }

  @Test
  fun withoutAnEditorDraft_noExportsAreOffered_orMade() {
    // The fixture has no SurveyEditorRepository, so the active survey has no draft.
    val f = DashboardFixture()
    val datasetId = f.uiState.survey.entities.first().datasetId
    assertTrue(f.exportsState.exportOptions.isEmpty())
    assertNull(f.exports.exportGeoJson(datasetId))
    assertNull(f.exports.exportWithProfile(datasetId, "eudr_geojson"))
  }
}
