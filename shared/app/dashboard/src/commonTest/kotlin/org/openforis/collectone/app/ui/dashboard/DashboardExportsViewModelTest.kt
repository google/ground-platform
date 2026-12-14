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
package org.openforis.collectone.app.ui.dashboard

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.usecase.ExportSurveyDataUseCase

/** Which exports the datasets of the active survey offer, on [DashboardFixture]. */
class DashboardExportsViewModelTest {
  @Test
  fun exportOptions_marksMapLayersWithGeometry() {
    val f = DashboardFixture()
    val exportOptions = f.exportsState.exportOptions

    assertTrue(assertNotNull(exportOptions["coffee_parcels"]).hasGeometry)
    assertTrue(assertNotNull(exportOptions["shade_monitoring_plots"]).hasGeometry)
    assertTrue(assertNotNull(exportOptions["washing_stations"]).hasGeometry)
    assertFalse(assertNotNull(exportOptions["farmers"]).hasGeometry)
  }

  @Test
  fun withoutAnEditorDraft_noExportsAreOffered_orMade() {
    val f = DashboardFixture()
    val exports =
      DashboardExportsViewModel(
        surveyRepository = f.surveyRepository,
        exportSurveyData = ExportSurveyDataUseCase(),
      )
    val datasetId = f.uiState.survey.entities.first().datasetId
    assertTrue(exports.uiState.value.exportOptions.isEmpty())
    assertNull(exports.exportGeoJson(datasetId))
  }
}
