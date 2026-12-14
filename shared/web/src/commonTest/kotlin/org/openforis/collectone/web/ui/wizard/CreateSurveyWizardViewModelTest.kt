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
package org.openforis.collectone.web.ui.wizard

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runDirect
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.data.seed.SampleSurveyEditorData
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.createSurveyWizard
import org.openforis.collectone.web.ui.surveyEditor
import org.openforis.collectone.web.ui.surveyeditor.ui

class CreateSurveyWizardViewModelTest {

  @Test
  fun startWizard_startsOnOverview() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)

    val ui = state.createSurveyWizard.uiState.value
    assertEquals(CreateSurveyWizardStep.OVERVIEW, ui.progress.currentStep)
    assertEquals(SampleOrganizationsData.KENYA_FOREST_SERVICE, ui.overview.organizationId)
    assertFalse(ui.canProceedFromCurrentStep)
    assertFalse(ui.overview.isTitleInvalid)

    state.createSurveyWizard.nextStep()
    assertEquals(
      CreateSurveyWizardStep.OVERVIEW,
      state.createSurveyWizard.uiState.value.progress.currentStep,
    )
    assertTrue(state.createSurveyWizard.uiState.value.overview.isTitleInvalid)

    state.createSurveyWizard.updateTitle("Nyeri Agroforestry Monitoring")
    assertFalse(state.createSurveyWizard.uiState.value.overview.isTitleInvalid)
    assertTrue(state.createSurveyWizard.uiState.value.canProceedFromCurrentStep)
  }

  @Test
  fun blankSurveyFlow_advancesThroughAreaMapFeaturesAndFormQuestions() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Visual LULC Interpretation")
    wizard.nextStep() // SURVEY_AREA
    assertEquals(CreateSurveyWizardStep.SURVEY_AREA, wizard.uiState.value.progress.currentStep)
    assertFalse(wizard.uiState.value.canSkipCurrentStep)
    assertEquals("Kenya", wizard.uiState.value.area.surveyArea?.name)
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)
    wizard.nextStep() // MAP_FEATURES

    wizard.selectMapFeatureSource(WizardMapFeatureSource.IMPORT_FILE)
    val mapFeaturesUi = wizard.uiState.value
    assertEquals(CreateSurveyWizardStep.MAP_FEATURES, mapFeaturesUi.progress.currentStep)
    val primaryLayer = assertNotNull(mapFeaturesUi.mapFeatures.primaryMapLayer)
    assertFalse(primaryLayer.fieldCreationEnabled)

    wizard.nextStep() // FORM_QUESTIONS
    val formUi = wizard.uiState.value
    assertEquals(CreateSurveyWizardStep.FORM_QUESTIONS, formUi.progress.currentStep)
    val primaryForm = assertNotNull(formUi.formQuestions.primaryForm)
    assertEquals(SaveToMode.UPDATE, primaryForm.form.saveTo.mode)
  }

  /** A data holder whose organizations load only when the returned callback runs. */
  private fun dataHolderWithLateOrganizations() =
    sampleDataHolder().let { holder ->
      val organizations = runDirect { holder.localStore.transaction { organizations() } }
      runDirect {
        holder.localStore.transaction { organizations.forEach { deleteOrganization(it.id) } }
      }
      holder to
        {
          runDirect {
            holder.localStore.transaction { organizations.forEach { upsertOrganization(it) } }
          }
        }
    }

  @Test
  fun startWizard_beforeOrganizationsLoad_selectsDefaultOrganizationOnceTheyDo() {
    val (dataHolder, loadOrganizations) = dataHolderWithLateOrganizations()
    val state = WebAppState(dataHolder = dataHolder)
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    assertNull(wizard.uiState.value.overview.organizationId)
    assertNull(wizard.uiState.value.area.surveyArea)

    loadOrganizations()

    assertEquals(
      SampleOrganizationsData.KENYA_FOREST_SERVICE,
      wizard.uiState.value.overview.organizationId,
    )
    assertNotNull(wizard.uiState.value.area.surveyArea)
    assertEquals(
      SharingPolicy.ORGANIZATION,
      state.surveyEditor.uiState.value.survey.draft.sharing.policy,
    )
  }

  @Test
  fun startWizard_beforeOrganizationsLoad_keepsTheOrganizersOwnChoice() {
    val (dataHolder, loadOrganizations) = dataHolderWithLateOrganizations()
    val state = WebAppState(dataHolder = dataHolder)
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    wizard.selectOrganization(null)
    loadOrganizations()

    assertNull(wizard.uiState.value.overview.organizationId)
  }
}
