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
package org.openforis.collectone.workbench.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.ui.datacollection.DataCollectionSurveyState
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.datacollection.RecordSelectionState
import org.openforis.collectone.mobile.ui.MobileAppState

/** The workbench's `▶ Test / Launch Form Now` form-choice helper. */
class WorkbenchFormLaunchTest {
  private fun entity(id: String, datasetId: String = "plots") =
    GeospatialEntityItem(
      id = id,
      label = "Feature $id",
      datasetId = datasetId,
      datasetName = datasetId,
      layerId = "layer-$datasetId",
      geoId = "",
      geometry = null,
      areaHectares = 0.0,
      perimeterMeters = 0,
      colorArgb = 0xFF2E7D32L,
      properties = emptyMap(),
      submissions = emptyList(),
    )

  private fun form(id: String, targetDatasetId: String? = null) =
    FormPreviewItem(
      id = id,
      title = "Form $id",
      description = "",
      version = "1",
      targetDatasetId = targetDatasetId.orEmpty(),
      targetDatasetName = targetDatasetId.orEmpty(),
      questionCount = 1,
      collectDataButtonLabel = "",
    )

  private fun ui(
    entities: List<GeospatialEntityItem>,
    forms: List<FormPreviewItem>,
    selectedEntityId: String? = null,
  ) =
    DataCollectionUiState(
      survey = DataCollectionSurveyState(entities = entities, forms = forms),
      selection = RecordSelectionState(selectedEntityId = selectedEntityId),
    )

  @Test
  fun testingLaunch_withoutForms_opensNothing() {
    assertNull(chooseTestingFormLaunch(ui(emptyList(), emptyList())))
    assertNull(chooseTestingFormLaunch(ui(listOf(entity("a")), emptyList())))
  }

  @Test
  fun testingLaunch_withoutFeatures_prefersAStandaloneForm() {
    val forms = listOf(form("on-plots", "plots"), form("standalone"))

    assertEquals(
      TestingFormLaunch.FromFab("standalone"),
      chooseTestingFormLaunch(ui(emptyList(), forms)),
    )
    assertEquals(
      TestingFormLaunch.FromFab("on-plots"),
      chooseTestingFormLaunch(ui(emptyList(), listOf(form("on-plots", "plots")))),
    )
  }

  @Test
  fun testingLaunch_prefersTheSelectedFeature_thenTheWorkbenchDefault_thenAnyFeature() {
    val forms = listOf(form("plot-form", "plots"))
    val first = entity("first")
    val default = entity("default-feature")
    val selected = entity("selected")
    val entities = listOf(first, default, selected)

    assertEquals(
      TestingFormLaunch.ForEntity("selected", "plot-form"),
      chooseTestingFormLaunch(
        ui(entities, forms, selectedEntityId = "selected"),
        defaultEntityId = default.id,
      ),
    )
    assertEquals(
      TestingFormLaunch.ForEntity(default.id, "plot-form"),
      chooseTestingFormLaunch(ui(entities, forms), defaultEntityId = default.id),
    )
    assertEquals(
      TestingFormLaunch.ForEntity("first", "plot-form"),
      chooseTestingFormLaunch(ui(listOf(first, selected), forms), defaultEntityId = default.id),
    )
  }

  @Test
  fun testingLaunch_fallsBackToAFeatureWithAForm_thenToTheFirstForm() {
    val trees = entity("tree", datasetId = "trees")
    val plot = entity("plot")

    assertEquals(
      TestingFormLaunch.ForEntity("plot", "plot-form"),
      chooseTestingFormLaunch(ui(listOf(trees, plot), listOf(form("plot-form", "plots")))),
    )
    assertEquals(
      TestingFormLaunch.FromFab("standalone"),
      chooseTestingFormLaunch(ui(listOf(trees), listOf(form("standalone")))),
    )
  }

  @Test
  fun launchActiveOrDefaultFormForTesting_opensTheFormTheWorkbenchChooses() {
    val mobile = MobileAppState(dataHolder = sampleDataHolder())
    val dataCollection = mobile.viewModels.dataCollection
    val expected = assertNotNull(chooseTestingFormLaunch(dataCollection.uiState.value))

    dataCollection.launchActiveOrDefaultFormForTesting()

    val uiState = dataCollection.uiState.value
    assertTrue(uiState.isDataCollectionFormOpen)
    when (expected) {
      is TestingFormLaunch.ForEntity -> {
        assertEquals(expected.formId, uiState.openForm.activeDataCollectionFormId)
        assertEquals(expected.entityId, uiState.openForm.activeDataCollectionEntityId)
      }
      is TestingFormLaunch.FromFab -> {
        assertEquals(expected.formId, uiState.openForm.activeDataCollectionFormId)
        assertNull(uiState.openForm.activeDataCollectionEntityId)
      }
    }
  }
}
