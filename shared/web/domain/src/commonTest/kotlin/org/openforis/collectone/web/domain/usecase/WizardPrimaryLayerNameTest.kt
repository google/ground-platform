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
import kotlinx.coroutines.flow.first
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod

class WizardPrimaryLayerNameTest {
  private val kfs = SampleOrganizationsData.KENYA_FOREST_SERVICE
  private val useCase = ConfigureWizardSurveyDraftUseCase()

  private suspend fun loadLibrary(): ResolvedLibrary {
    val store = seededStore()
    val libraries = LibraryRepositoryImpl(store).observeLibraries().first()
    return ResolveLibraryUseCase().forOrganization(libraries, kfs)
  }

  private fun sync(
    library: ResolvedLibrary,
    draft: SurveyEditorDraft,
    source: WizardMapFeatureSource = WizardMapFeatureSource.FIELD_FREEFORM,
    geometryOverridden: Boolean = false,
    seededKeys: Set<String> = emptySet(),
  ) =
    useCase.synchronizePrimaryLayerAndForms(
      current = draft,
      library = library,
      startMethod = WizardStartMethod.FROM_SCRATCH,
      effectiveMode = SurveyCollectionMode.FIELD_SURVEY,
      mapFeatureSource = source,
      isGeometryTypeOverridden = geometryOverridden,
      isEudrPlotsUnderFourHaConfirmed = false,
      hasPurposeSelectionChanged = false,
      previousSeededFormKeys = seededKeys,
    )

  @Test
  fun blankSurveyTitle_leavesPrimaryMapLayerDisplayNameBlankWithFallbackId() = runNow {
    val library = loadLibrary()
    val seeded = sync(library, SurveyEditorDraft.blank(surveyId = "s-blank", title = "   "))
    val primaryLayer = seeded.draft.datasets.first { it.kind == DatasetKind.MAP_LAYER }

    assertEquals("", primaryLayer.displayName)
    assertEquals("dataset_1", primaryLayer.id)
  }

  @Test
  fun switchingBetweenSamplePlotsAndFreeform_usesSamplePlotsThenBlankWhenUntitled() = runNow {
    val library = loadLibrary()
    val seeded = sync(library, SurveyEditorDraft.blank(surveyId = "s-switch", title = ""))

    val asPlots =
      sync(
        library,
        seeded.draft,
        source = WizardMapFeatureSource.SAMPLE_PLOTS,
        seededKeys = seeded.seededFormKeys,
      )
    assertEquals(
      WizardDraftEdits.DEFAULT_SAMPLE_PLOTS_LAYER_NAME,
      asPlots.draft.datasets.first { it.kind == DatasetKind.MAP_LAYER }.displayName,
    )

    val backToFreeform =
      sync(
        library,
        asPlots.draft,
        source = WizardMapFeatureSource.FIELD_FREEFORM,
        seededKeys = asPlots.seededFormKeys,
      )
    assertEquals(
      "",
      backToFreeform.draft.datasets.first { it.kind == DatasetKind.MAP_LAYER }.displayName,
    )
  }

  @Test
  fun givingSurveyATitle_populatesBlankPrimaryLayerNameWithoutOverwritingCustomName() = runNow {
    val library = loadLibrary()
    val seeded = sync(library, SurveyEditorDraft.blank(surveyId = "s-title", title = ""))
    assertEquals("", seeded.draft.datasets.first { it.kind == DatasetKind.MAP_LAYER }.displayName)

    val titledDraft =
      seeded.draft.copy(details = seeded.draft.details.copy(title = "Mau Forest Inventory"))
    val populated =
      sync(library, titledDraft, geometryOverridden = true, seededKeys = seeded.seededFormKeys)
    val populatedLayer = populated.draft.datasets.first { it.kind == DatasetKind.MAP_LAYER }
    assertEquals("Mau Forest Inventory", populatedLayer.displayName)

    val customNamedDraft =
      populated.draft.copy(
        details = populated.draft.details.copy(title = "Updated Survey Title"),
        datasets =
          populated.draft.datasets.map {
            if (it.key == populatedLayer.key) it.copy(displayName = "Coffee stands") else it
          },
      )
    val keptCustom = sync(library, customNamedDraft, seededKeys = populated.seededFormKeys)
    assertEquals(
      "Coffee stands",
      keptCustom.draft.datasets.first { it.kind == DatasetKind.MAP_LAYER }.displayName,
    )
  }
}
