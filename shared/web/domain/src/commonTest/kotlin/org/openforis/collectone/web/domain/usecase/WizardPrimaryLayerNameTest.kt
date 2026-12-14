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
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod

class WizardPrimaryLayerNameTest {
  private val useCase = ConfigureWizardSurveyDraftUseCase()

  private fun sync(
    draft: SurveyEditorDraft,
    source: WizardMapFeatureSource = WizardMapFeatureSource.FIELD_FREEFORM,
    geometryOverridden: Boolean = false,
  ) =
    useCase.synchronizePrimaryLayerAndForms(
      current = draft,
      startMethod = WizardStartMethod.FROM_SCRATCH,
      mapFeatureSource = source,
      isGeometryTypeOverridden = geometryOverridden,
    )

  @Test
  fun blankSurveyTitle_leavesPrimaryMapLayerDisplayNameBlankWithFallbackId() {
    val seeded = sync(SurveyEditorDraft.blank(surveyId = "s-blank", title = "   "))
    val primaryLayer = seeded.datasets.first { it.kind == DatasetKind.MAP_LAYER }

    assertEquals("", primaryLayer.displayName)
    assertEquals("dataset_1", primaryLayer.id)
  }

  @Test
  fun givingSurveyATitle_populatesBlankPrimaryLayerNameWithoutOverwritingCustomName() {
    val seeded = sync(SurveyEditorDraft.blank(surveyId = "s-title", title = ""))
    assertEquals("", seeded.datasets.first { it.kind == DatasetKind.MAP_LAYER }.displayName)

    val titledDraft = seeded.copy(details = seeded.details.copy(title = "Mau Forest Inventory"))
    val populated = sync(titledDraft, geometryOverridden = true)
    val populatedLayer = populated.datasets.first { it.kind == DatasetKind.MAP_LAYER }
    assertEquals("Mau Forest Inventory", populatedLayer.displayName)

    val customNamedDraft =
      populated.copy(
        details = populated.details.copy(title = "Updated Survey Title"),
        datasets =
          populated.datasets.map {
            if (it.key == populatedLayer.key) it.copy(displayName = "Coffee stands") else it
          },
      )
    val keptCustom = sync(customNamedDraft)
    assertEquals(
      "Coffee stands",
      keptCustom.datasets.first { it.kind == DatasetKind.MAP_LAYER }.displayName,
    )
  }
}
