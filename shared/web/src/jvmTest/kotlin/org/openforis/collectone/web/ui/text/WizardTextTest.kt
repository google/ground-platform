/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.web.ui.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.web.domain.model.ImpactText
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.web.domain.usecase.EvaluateWizardImpactReadinessUseCase

/** The English labels of the Survey Creation Wizard's choices and readiness summary. */
class WizardTextTest {

  private fun english(resources: List<StringResource>) = runBlocking {
    resources.map { getString(it) }
  }

  private fun english(text: ImpactText) = runBlocking { text.load() }

  @Test
  fun stepLabels() {
    assertEquals(
      listOf("Overview", "Purpose", "Survey area", "Map features", "Forms", "Sharing"),
      english(CreateSurveyWizardStep.entries.map { it.labelRes }),
    )
  }

  @Test
  fun startMethodLabels() {
    assertEquals(
      listOf("Build a new survey", "Copy an existing survey", "Import from file"),
      english(WizardStartMethod.entries.map { it.labelRes }),
    )
    assertEquals(
      listOf(
        "Configure map layers and forms step by step or from purpose packs.",
        "Clone forms, map layer schemas, survey area, and purpose packs without data.",
        "Import a form definition from ODK XForms (.xml) or Collect Earth (.cep).",
      ),
      english(WizardStartMethod.entries.map { it.descriptionRes }),
    )
  }

  @Test
  fun collectionModeLabels() {
    assertEquals(
      listOf("Field survey", "Visual classification", "Both"),
      english(SurveyCollectionMode.entries.map { it.labelRes }),
    )
  }

  @Test
  fun mapFeatureSourceLabels() {
    assertEquals(
      listOf(
        "Data collectors add map features in the field",
        "Generate sample plots",
        "Import map features (GeoJSON / KML)",
      ),
      english(WizardMapFeatureSource.entries.map { it.labelRes }),
    )
    assertEquals(
      listOf(
        "Collectors capture new points or polygons on site during field visits.",
        "Create systematic or random sample plots (and sub-plot grids) inside the survey area.",
        "Upload pre-defined plot boundaries, parcels, or points from a file.",
      ),
      english(WizardMapFeatureSource.entries.map { it.descriptionRes }),
    )
  }

  @Test
  fun readinessOtherPurposeTitles() {
    val draft = SurveyEditorSamples.draft()
    fun packTitles(otherPurpose: String) =
      EvaluateWizardImpactReadinessUseCase()(
          draft.copy(
            details =
              draft.details.copy(
                purposeIds = listOf(SurveyWizardRules.OTHER_PURPOSE_ID),
                otherPurpose = otherPurpose,
              )
          ),
          ResolvedLibrary(organizationId = null),
          selectedOrganization = null,
          language = "en",
          isCareSovereigntyApplied = false,
          isCollectorConsentRequired = false,
        )
        .selectedPackTitles
        .map(::english)

    assertEquals(listOf("Other: Amphibian habitats"), packTitles(" Amphibian habitats "))
    assertEquals(listOf("Other"), packTitles(""))
  }
}
