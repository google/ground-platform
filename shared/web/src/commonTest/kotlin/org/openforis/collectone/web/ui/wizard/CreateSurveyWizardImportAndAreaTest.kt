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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.data.seed.SampleSurveyEditorData
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.navigation.CreateSurveyRoute
import org.openforis.collectone.web.navigation.NavigationRecorder
import org.openforis.collectone.web.navigation.NavigationRequest
import org.openforis.collectone.web.navigation.SurveysRoute
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.createSurveyWizard
import org.openforis.collectone.web.ui.surveyEditor

class CreateSurveyWizardImportAndAreaTest {

  @Test
  fun surveyArea_isRequired_andCannotBeSkipped() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard()
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Field Survey Requiring Area")
    wizard.nextStep() // SURVEY_AREA

    assertEquals(CreateSurveyWizardStep.SURVEY_AREA, wizard.uiState.value.progress.currentStep)
    assertNull(wizard.uiState.value.area.surveyArea)
    assertFalse(wizard.uiState.value.canSkipCurrentStep)
    assertFalse(wizard.uiState.value.canProceedFromCurrentStep)
    assertFalse(wizard.uiState.value.area.isSurveyAreaValid)
    assertFalse(wizard.uiState.value.area.isSurveyAreaInvalid)

    // Attempting to advance or skip without setting a survey area stays on Step 3 and flags error.
    wizard.skipStep()
    assertEquals(CreateSurveyWizardStep.SURVEY_AREA, wizard.uiState.value.progress.currentStep)
    wizard.nextStep()
    assertEquals(CreateSurveyWizardStep.SURVEY_AREA, wizard.uiState.value.progress.currentStep)
    assertTrue(wizard.uiState.value.area.isSurveyAreaInvalid)

    // Setting a survey area clears validation error and allows advancing to Step 4.
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    assertTrue(wizard.uiState.value.area.isSurveyAreaValid)
    assertFalse(wizard.uiState.value.area.isSurveyAreaInvalid)
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)

    wizard.nextStep()
    assertEquals(CreateSurveyWizardStep.MAP_FEATURES, wizard.uiState.value.progress.currentStep)
  }

  @Test
  fun mapFeatureSource_exposesGroundTag() {
    assertEquals(listOf("Ground"), WizardMapFeatureSource.FIELD_FREEFORM.tags)
    assertTrue(WizardMapFeatureSource.IMPORT_FILE.tags.isEmpty())
  }

  @Test
  fun cancelWizard_discardsWorkingSurvey_andReturnsToPreviousPage() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    val initialSurveyIds =
      state.viewModels.dashboardSurveys.uiState.value.surveys.map { it.id }.toSet()
    state.createSurveyWizard.startWizard()
    val navigation = NavigationRecorder(state, start = CreateSurveyRoute())

    val workingId = state.createSurveyWizard.uiState.value.progress.workingSurveyId
    assertTrue(workingId.isNotBlank())
    assertTrue(state.viewModels.dashboardSurveys.uiState.value.surveys.any { it.id == workingId })

    state.createSurveyWizard.updateTitle("Discarded Survey")
    state.createSurveyWizard.cancelWizard()

    assertFalse(state.viewModels.dashboardSurveys.uiState.value.surveys.any { it.id == workingId })
    assertEquals(
      initialSurveyIds,
      state.viewModels.dashboardSurveys.uiState.value.surveys.map { it.id }.toSet(),
    )
    assertEquals(NavigationRequest.Back(fallback = SurveysRoute), navigation.requests.single())
  }
}
