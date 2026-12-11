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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.data.seed.SampleSurveyEditorData
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.web.domain.model.ImpactMessage
import org.openforis.collectone.web.domain.model.ImpactText
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.web.navigation.CreateSurveyRoute
import org.openforis.collectone.web.navigation.NavigationRecorder
import org.openforis.collectone.web.navigation.NavigationRequest
import org.openforis.collectone.web.navigation.SurveyDashboardRoute
import org.openforis.collectone.web.navigation.SurveyEditorRoute
import org.openforis.collectone.web.navigation.SurveysRoute
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_save_changes
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.createSurveyWizard
import org.openforis.collectone.web.ui.surveyEditor

class CreateSurveyWizardImportAndAreaTest {
  @Test
  fun startMethod_copyExisting_and_importXForms_populateDraft() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val navigation = NavigationRecorder(state, start = CreateSurveyRoute())
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Imported XForms Survey")
    wizard.selectStartMethod(WizardStartMethod.IMPORT_XFORMS)
    assertFalse(wizard.uiState.value.canProceedFromCurrentStep)

    val sampleXml =
      """
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
        <h:head>
          <h:title>Tree Health Form</h:title>
          <model>
            <instance>
              <data id="tree_health">
                <species/>
              </data>
            </instance>
            <bind nodeset="/data/species" type="string" required="true()"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/species">
            <label>Tree species</label>
          </input>
        </h:body>
      </h:html>
      """
        .trimIndent()

    wizard.importXFormsXml("tree_health.xml", sampleXml)
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)

    wizard.nextStep() // MODE_AND_PURPOSE
    wizard.selectCollectionMode(SurveyCollectionMode.BOTH)
    wizard.togglePurposePack(SurveyWizardRules.OTHER_PURPOSE_ID)
    wizard.updateOtherPurpose("Custom tree health inventory")
    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES
    wizard.nextStep() // FORM_QUESTIONS

    val primaryForm = assertNotNull(wizard.uiState.value.formQuestions.primaryForm)
    assertEquals("Tree Health Form", primaryForm.form.title)
    assertEquals(
      GeometryCapture.GPS_OR_MAP,
      SurveyCollectionMode.BOTH.defaultGeometryCapture,
    )

    // Clicking "Create survey" commits the draft and lands directly on the survey dashboard.
    wizard.finishWizard()
    assertIs<SurveyDashboardRoute>(navigation.currentRoute)
    assertEquals("Imported XForms Survey", state.surveyEditor.uiState.value.details.title)
    assertEquals(
      org.openforis.collectone.app.domain.model.SurveyLifecycleState.DRAFT,
      state.surveyEditor.uiState.value.survey.lifecycleState,
    )
    assertTrue(state.surveyEditor.uiState.value.isDraft)
    assertEquals(
      Res.string.surveyeditor_save_changes,
      state.surveyEditor.uiState.value.saveActionLabel,
    )
  }

  @Test
  fun importCollectEarthIdm_and_openInSurveyEditor_supportsCepSchemasAndEditorEscapeHatch() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val navigation = NavigationRecorder(state, start = CreateSurveyRoute())
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Imported Collect Earth Survey")
    wizard.selectStartMethod(WizardStartMethod.IMPORT_XFORMS)

    val cepIdmXml =
      """
      <survey xmlns="http://www.openforis.org/idml/3.0">
        <project>Forest Assessment</project>
        <codeLists>
          <list name="land_use">
            <items>
              <item><code>forest</code><label>Forest</label></item>
              <item><code>cropland</code><label>Cropland</label></item>
            </items>
          </list>
        </codeLists>
        <schema>
          <entity name="plot">
            <code name="land_use_category" list="land_use" required="true">
              <label>Land use category</label>
            </code>
            <number name="canopy_cover_pct" type="real">
              <label>Canopy cover (%)</label>
            </number>
          </entity>
        </schema>
      </survey>
      """
        .trimIndent()

    wizard.importXFormsXml("forest_assessment.cep", cepIdmXml)
    assertEquals(null, wizard.uiState.value.progress.importErrorMessage)
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)

    // Escape hatch: "Open in advanced survey editor" commits the imported form and shows the Survey
    // editor in place of the wizard.
    wizard.openInSurveyEditor()
    val request = assertIs<NavigationRequest.Replace>(navigation.requests.single())
    assertIs<SurveyEditorRoute>(request.route)

    val primaryForm = assertNotNull(wizard.uiState.value.formQuestions.primaryForm)
    assertEquals("Forest Assessment", primaryForm.form.title)
    assertTrue(
      primaryForm.form.questions.any {
        it.name == "land_use_category" && it.type == EditorQuestionType.SELECT_ONE
      }
    )
    assertTrue(
      primaryForm.form.questions.any {
        it.name == "canopy_cover_pct" && it.type == EditorQuestionType.NUMBER
      }
    )
  }

  @Test
  fun modeAndPurpose_requiresAtLeastOnePurpose_orNonBlankOtherPurpose() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Custom Biodiversity Baseline")
    wizard.nextStep()
    assertEquals(CreateSurveyWizardStep.MODE_AND_PURPOSE, wizard.uiState.value.progress.currentStep)
    assertFalse(wizard.uiState.value.canProceedFromCurrentStep)
    assertFalse(wizard.uiState.value.purpose.isPurposeInvalid)
    val attemptsBefore = wizard.uiState.value.progress.validationAttemptCount

    // Attempting to advance without selecting a purpose stays on Step 2 and flags validation error.
    wizard.nextStep()
    assertEquals(CreateSurveyWizardStep.MODE_AND_PURPOSE, wizard.uiState.value.progress.currentStep)
    assertTrue(wizard.uiState.value.purpose.isPurposeInvalid)
    assertEquals(attemptsBefore + 1, wizard.uiState.value.progress.validationAttemptCount)
    assertNotNull(wizard.uiState.value.currentStepValidationMessage)

    // Selecting "Other" requires non-blank free text, and clicking Next again increments
    // validationAttemptCount so the UI re-scrolls to the error.
    wizard.togglePurposePack(SurveyWizardRules.OTHER_PURPOSE_ID)
    assertFalse(wizard.uiState.value.canProceedFromCurrentStep)
    assertTrue(wizard.uiState.value.purpose.isPurposeInvalid)
    wizard.nextStep()
    assertEquals(attemptsBefore + 2, wizard.uiState.value.progress.validationAttemptCount)

    wizard.updateOtherPurpose(" Amphibian habitat monitoring ")
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)
    assertFalse(wizard.uiState.value.purpose.isPurposeInvalid)
    assertEquals(null, wizard.uiState.value.currentStepValidationMessage)
    assertTrue(
      wizard.uiState.value.sharing.impactReadiness.selectedPackTitles.contains(
        ImpactText.of(ImpactMessage.OTHER_PURPOSE_NAMED, "Amphibian habitat monitoring")
      )
    )

    wizard.nextStep()
    assertEquals(CreateSurveyWizardStep.SURVEY_AREA, wizard.uiState.value.progress.currentStep)
  }

  @Test
  fun defaultSurveyArea_usesOrganizationCountry_orNullWhenNoCountrySet() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    // Kenya Forest Service has countryCode = "KE", so default survey area is "Kenya" (not org
    // name).
    assertEquals("Kenya", wizard.uiState.value.area.surveyArea?.name)
    assertTrue(wizard.uiState.value.area.isSurveyAreaValid)

    // Switching to Mekong Mangrove Alliance (countryCode = "VN") updates default area to "Vietnam".
    wizard.selectOrganization(SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE)
    assertEquals("Vietnam", wizard.uiState.value.area.surveyArea?.name)

    // Switching to Open Foris Community (countryCode = null) clears default survey area to null.
    wizard.selectOrganization(SampleOrganizationsData.OPEN_FORIS_COMMUNITY)
    assertNull(wizard.uiState.value.area.surveyArea)
    assertFalse(wizard.uiState.value.area.isSurveyAreaValid)

    // Switching to personal survey (organizationId = null) also leaves survey area null.
    wizard.selectOrganization(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    assertEquals("Kenya", wizard.uiState.value.area.surveyArea?.name)
    wizard.selectOrganization(null)
    assertNull(wizard.uiState.value.area.surveyArea)

    // Once a custom survey area is chosen, changing the organization preserves the custom area.
    val customArea = SampleSurveyEditorData.kenyaSurveyArea()
    state.surveyEditor.setSurveyArea(customArea)
    wizard.selectOrganization(SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE)
    assertEquals(customArea, wizard.uiState.value.area.surveyArea)
  }

  @Test
  fun surveyArea_isRequiredInAllModes_andCannotBeSkipped() {
    assertTrue(SurveyCollectionMode.entries.all { it.surveyAreaRequired })

    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.OPEN_FORIS_COMMUNITY)
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Field Survey Requiring Area")
    wizard.nextStep() // MODE_AND_PURPOSE
    wizard.selectCollectionMode(SurveyCollectionMode.FIELD_SURVEY)
    wizard.togglePurposePack("eudr_due_diligence")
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
  fun collectionMode_and_mapFeatureSource_exposeGroundAndCollectEarthOnlineTags() {
    assertEquals(listOf("Ground"), SurveyCollectionMode.FIELD_SURVEY.tags)
    assertEquals(listOf("Collect Earth Online"), SurveyCollectionMode.VISUAL_CLASSIFICATION.tags)
    assertEquals(listOf("Ground", "Collect Earth Online"), SurveyCollectionMode.BOTH.tags)

    assertEquals(listOf("Ground"), WizardMapFeatureSource.FIELD_FREEFORM.tags)
    assertEquals(listOf("Collect Earth Online"), WizardMapFeatureSource.SAMPLE_PLOTS.tags)
    assertTrue(WizardMapFeatureSource.IMPORT_FILE.tags.isEmpty())
  }

  @Test
  fun cancelWizard_discardsWorkingSurvey_andReturnsToPreviousPage() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    val initialSurveyIds =
      state.viewModels.dashboardSurveys.uiState.value.surveys.map { it.id }.toSet()
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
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

  @Test
  fun samplePlots_deferredUntilPreviewClickedOrWizardSaved() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    val workingId = wizard.uiState.value.progress.workingSurveyId

    wizard.updateTitle("Deferred Sample Plots Survey")
    wizard.nextStep() // MODE_AND_PURPOSE
    wizard.selectCollectionMode(SurveyCollectionMode.VISUAL_CLASSIFICATION)
    wizard.togglePurposePack(SurveyWizardRules.OTHER_PURPOSE_ID)
    wizard.updateOtherPurpose("Canopy interpretation")
    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES

    val layerBeforeFinish = assertNotNull(wizard.uiState.value.mapFeatures.primaryMapLayer)
    assertTrue(layerBeforeFinish.isGenerated)
    assertTrue(layerBeforeFinish.rows.isEmpty())
    assertEquals(null, layerBeforeFinish.generator?.lastRun)

    wizard.nextStep() // FORM_QUESTIONS
    wizard.nextStep() // ACCESS_AND_SHARING
    wizard.finishWizard()

    val savedLayer =
      assertNotNull(
        state.surveyEditor.uiState.value.datasets.firstOrNull { it.key == layerBeforeFinish.key }
      )
    assertTrue(savedLayer.rows.isNotEmpty())
    assertNotNull(savedLayer.generator?.lastRun)
    val surveyCard =
      assertNotNull(
        state.viewModels.dashboardSurveys.uiState.value.surveys.firstOrNull { it.id == workingId }
      )
    assertEquals(savedLayer.rows.size, surveyCard.entityCount)
  }

  @Test
  fun importCollectEarthCepBundle_parsesQuestionsRelevancePlotsAndAllowsProjectSwitch() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    wizard.selectStartMethod(WizardStartMethod.IMPORT_XFORMS)
    wizard.importXFormsXml("UMD_Brazil_Congo_surveys_and_data.cep.zip", SAMPLE_CEP_BUNDLE_XML)

    val uiAfterImport = wizard.uiState.value
    assertEquals(2, uiAfterImport.overview.importedCepProjects.size)
    assertEquals(
      "Collect Earth - Forest Disturbance of the Congo Basin",
      uiAfterImport.overview.title,
    )
    assertEquals(2, uiAfterImport.overview.importedXForms?.form?.questions?.size)
    val yearQuestion = uiAfterImport.overview.importedXForms?.form?.questions?.get(1)
    val yearRelevance = assertNotNull(yearQuestion?.relevance)
    assertEquals("yes", yearRelevance.value)
    assertEquals(2, uiAfterImport.overview.selectedCepProject?.plotDataset?.rows?.size)
    assertNotNull(uiAfterImport.area.surveyArea)

    // Switch to the second Collect Earth project in the archive.
    wizard.selectImportedCepProject("umd_brazil_deforestation.cep")
    assertEquals("Forest Disturbance of the BLA", wizard.uiState.value.overview.title)
    assertEquals(1, wizard.uiState.value.overview.selectedCepProject?.plotDataset?.rows?.size)
  }
}

private val SAMPLE_CEP_BUNDLE_XML =
  """
  <!--COLLECT_EARTH_FILE_NAME:umd_congo_deforestation.cep-->
  <!--COLLECT_EARTH_PROPERTIES
  distance_to_plot_boundaries=24
  csv=grid/plotsCongo_10000_1.csv
  -->
  <!--COLLECT_EARTH_PLOT_CSV
  "id","YCoordinate","XCoordinate","country","stratum"
  "10","8.574875","13.597625","Cameroon","1"
  "20","9.268375","13.228375","Cameroon","2"
  -->
  <survey xmlns="http://www.openforis.org/idml/3.0">
    <project>Collect Earth - Forest Disturbance of the Congo Basin</project>
    <description>Congo Basin study</description>
    <language>en</language>
    <language>fr</language>
    <codeLists>
      <list id="1016" name="years">
        <items>
          <item id="1017"><code>2000</code><label>2000</label></item>
          <item id="1018"><code>2001</code><label>2001</label></item>
        </items>
      </list>
    </codeLists>
    <schema>
      <entity id="1" name="plot">
        <text id="2" name="id" required="true" key="true" type="short"><label>Id</label></text>
        <date id="9" name="actively_saved_on" relevant="false()"><label>Saved on</label></date>
        <text id="1002" name="country" collectearth:fromcsv="true"><label>Country</label></text>
        <boolean id="1010" name="forest_loss" required="true"><label>Forest Loss</label></boolean>
        <code id="1015" name="forest_loss_year" relevant="forest_loss" required="true" list="years">
          <label>Forest Loss Year</label>
        </code>
      </entity>
    </schema>
  </survey>
  <!--COLLECT_EARTH_PROJECT_SEPARATOR-->
  <!--COLLECT_EARTH_FILE_NAME:umd_brazil_deforestation.cep-->
  <!--COLLECT_EARTH_PROPERTIES
  distance_to_plot_boundaries=24
  csv=grid/plotsBazil_10000_1.csv
  -->
  <!--COLLECT_EARTH_PLOT_CSV
  "id","YCoordinate","XCoordinate","state"
  "10","-13.963375","-51.975625","Mato Grosso"
  -->
  <survey xmlns="http://www.openforis.org/idml/3.0">
    <project>Forest Disturbance of the BLA</project>
    <description>Brazilian Legal Amazon study</description>
    <language>en</language>
    <language>es</language>
    <codeLists>
      <list id="1043" name="forest_cover">
        <items>
          <item id="1045"><code>prim</code><label>Primary forest</label></item>
        </items>
      </list>
    </codeLists>
    <schema>
      <entity id="1" name="plot">
        <boolean id="1002" name="forest_loss" required="true"><label>Forest Loss</label></boolean>
        <code id="1042" name="pre_disturbance_forest_cover" relevant="forest_loss" required="true" list="forest_cover">
          <label>Pre-Disturbance Forest Cover</label>
        </code>
      </entity>
    </schema>
  </survey>
  """
    .trimIndent()
