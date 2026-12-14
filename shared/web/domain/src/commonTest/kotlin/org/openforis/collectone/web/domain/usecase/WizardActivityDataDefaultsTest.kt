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
package org.openforis.collectone.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod

class WizardActivityDataDefaultsTest {
  @Test
  fun synchronizePrimaryLayerAndForms_preservesExistingDataTablesWhenCreatingPrimaryLayer() =
    runNow {
      val useCase = ConfigureWizardSurveyDraftUseCase()
      val dataTable =
        EntityDataset(
          key = "d-table-1",
          id = "species_list",
          displayName = "Species list",
          kind = DatasetKind.DATA_TABLE,
          keyProperty = "id",
          labelProperty = "id",
          properties = emptyList(),
        )
      val draftWithTable =
        SurveyEditorDraft.blank(surveyId = "s-tables").copy(datasets = listOf(dataTable))

      for (source in
        listOf(WizardMapFeatureSource.FIELD_FREEFORM, WizardMapFeatureSource.IMPORT_FILE)) {
        val synced =
          useCase.synchronizePrimaryLayerAndForms(
            current = draftWithTable,
            startMethod = WizardStartMethod.FROM_SCRATCH,
            mapFeatureSource = source,
            isGeometryTypeOverridden = false,
          )

        assertEquals(
          listOf(DatasetKind.MAP_LAYER, DatasetKind.DATA_TABLE),
          synced.datasets.map { it.kind },
          "Expected existing DATA_TABLE to survive creating primary MAP_LAYER for $source",
        )
        assertEquals(dataTable, synced.datasets.last())
      }
    }

  @Test
  fun synchronizePrimaryLayerAndForms_preservesExistingDataTablesAcrossSourceChanges() = runNow {
    val useCase = ConfigureWizardSurveyDraftUseCase()
    val dataTable =
      EntityDataset(
        key = "d-table-1",
        id = "species_list",
        displayName = "Species list",
        kind = DatasetKind.DATA_TABLE,
        keyProperty = "id",
        labelProperty = "id",
        properties = emptyList(),
      )
    val initial =
      SurveyEditorDraft.blank(surveyId = "s-tables-update").copy(datasets = listOf(dataTable))

    val firstSync =
      useCase.synchronizePrimaryLayerAndForms(
        current = initial,
        startMethod = WizardStartMethod.FROM_SCRATCH,
        mapFeatureSource = WizardMapFeatureSource.IMPORT_FILE,
      )
    assertTrue(firstSync.datasets.any { it.key == dataTable.key })

    val switchedSync =
      useCase.synchronizePrimaryLayerAndForms(
        current = firstSync,
        startMethod = WizardStartMethod.FROM_SCRATCH,
        mapFeatureSource = WizardMapFeatureSource.FIELD_FREEFORM,
      )
    assertEquals(
      dataTable,
      switchedSync.datasets.firstOrNull { it.key == dataTable.key },
      "Expected existing DATA_TABLE to survive switching source",
    )
  }
}
