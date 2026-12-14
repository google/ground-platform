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
import org.openforis.collectone.app.domain.model.OrganizationType
import org.openforis.collectone.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.editor.TemplateOrigin
import org.openforis.collectone.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_step_purpose
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.createSurveyWizard
import org.openforis.collectone.web.ui.surveyEditor
import org.openforis.collectone.web.ui.surveyeditor.ui
import org.openforis.collectone.web.ui.text.labelRes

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
  fun modeAndPurpose_sortsPurposePacksByCollectionModeAffinity_andSeedsTemplates() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Visual LULC Interpretation")
    wizard.nextStep()
    assertEquals(CreateSurveyWizardStep.MODE_AND_PURPOSE, wizard.uiState.value.progress.currentStep)

    // Switch to Visual Classification mode: LULC Training Data & REDD+ packs move ahead of field
    // packs.
    wizard.selectCollectionMode(SurveyCollectionMode.VISUAL_CLASSIFICATION)
    val visualUi = wizard.uiState.value
    assertEquals(WizardMapFeatureSource.SAMPLE_PLOTS, visualUi.mapFeatures.mapFeatureSource)
    val globalPackIds =
      visualUi.purpose.sortedPurposePacks
        .filterNot { visualUi.purpose.library.isOrganizationEntry(it.id) }
        .map { it.id }
    val lulcIndex = globalPackIds.indexOf("lulc_training_data")
    val eudrIndex = globalPackIds.indexOf("eudr_due_diligence")
    assertTrue(lulcIndex >= 0 && eudrIndex >= 0 && lulcIndex < eudrIndex)

    // Toggle LULC Training Data pack and advance through Step 3 -> Step 4 -> Step 5.
    wizard.togglePurposePack("lulc_training_data")
    wizard.nextStep() // SURVEY_AREA
    assertFalse(wizard.uiState.value.canSkipCurrentStep)
    assertEquals("Kenya", wizard.uiState.value.area.surveyArea?.name)
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)
    wizard.nextStep() // MAP_FEATURES

    val mapFeaturesUi = wizard.uiState.value
    assertEquals(CreateSurveyWizardStep.MAP_FEATURES, mapFeaturesUi.progress.currentStep)
    val primaryLayer = assertNotNull(mapFeaturesUi.mapFeatures.primaryMapLayer)
    assertTrue(primaryLayer.isGenerated)
    assertFalse(primaryLayer.fieldCreationEnabled)

    wizard.nextStep() // FORM_QUESTIONS
    val formUi = wizard.uiState.value
    assertEquals(CreateSurveyWizardStep.FORM_QUESTIONS, formUi.progress.currentStep)
    val primaryForm = assertNotNull(formUi.formQuestions.primaryForm)
    assertEquals(SaveToMode.UPDATE, primaryForm.form.saveTo.mode)
    val formEditorState = state.surveyEditor.formEditor(primaryForm.key).editor.uiState.value
    assertEquals(FormPreviewTarget.WEB, formEditorState.previewTarget)
    assertTrue(formUi.sharing.careReadiness.linkedConceptCount > 0)
  }

  @Test
  fun purposeSelection_isMultiSelect_andDrivesMapFeatureSourceAndPrimaryLayerDefaults() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Purpose-Driven Survey")
    wizard.nextStep() // PURPOSE
    assertEquals(Res.string.wizard_step_purpose, CreateSurveyWizardStep.MODE_AND_PURPOSE.labelRes)

    // 1. Selecting LULC Training Data sets SAMPLE_PLOTS automatically.
    wizard.togglePurposePack("lulc_training_data")
    assertEquals(listOf("lulc_training_data"), wizard.uiState.value.purpose.purposeIds)
    assertEquals(
      WizardMapFeatureSource.SAMPLE_PLOTS,
      wizard.uiState.value.mapFeatures.mapFeatureSource,
    )

    // 2. Selecting Producer Registration replaces LULC (single-select).
    wizard.togglePurposePack("producer_registration")
    assertEquals(
      listOf("producer_registration"),
      wizard.uiState.value.purpose.purposeIds,
    )
    assertEquals(
      WizardMapFeatureSource.FIELD_FREEFORM,
      wizard.uiState.value.mapFeatures.mapFeatureSource,
    )

    // 3. Deselecting Producer Registration leaves no purpose.
    wizard.togglePurposePack("producer_registration")
    assertEquals(emptyList(), wizard.uiState.value.purpose.purposeIds)
    wizard.togglePurposePack("producer_registration")
    assertEquals(listOf("producer_registration"), wizard.uiState.value.purpose.purposeIds)

    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES

    val producerLayer = assertNotNull(wizard.uiState.value.mapFeatures.primaryMapLayer)
    assertFalse(producerLayer.isGenerated)
    assertEquals(GeometryType.POINT, producerLayer.geometryType)
    val producerForm = assertNotNull(wizard.uiState.value.formQuestions.primaryForm)
    assertEquals("Producer & farm registration", producerForm.form.title)
    assertEquals(SaveToMode.CREATE, producerForm.form.saveTo.mode)
    assertEquals(1, state.surveyEditor.uiState.value.forms.size)

    // 4. Going back to Step 2 and swapping Producer Registration for FERM Restoration updates the
    // primary layer to POLYGON and replaces the single starting form.
    wizard.selectStep(CreateSurveyWizardStep.MODE_AND_PURPOSE)
    wizard.togglePurposePack("ferm_restoration")
    assertEquals(listOf("ferm_restoration"), wizard.uiState.value.purpose.purposeIds)
    wizard.selectStep(CreateSurveyWizardStep.MAP_FEATURES)

    val fermLayer = assertNotNull(wizard.uiState.value.mapFeatures.primaryMapLayer)
    assertEquals(GeometryType.POLYGON, fermLayer.geometryType)
    val fermForm = assertNotNull(wizard.uiState.value.formQuestions.primaryForm)
    assertEquals("Ecosystem restoration site check", fermForm.form.title)
    assertEquals(1, state.surveyEditor.uiState.value.forms.size)
  }

  @Test
  fun purposeSelection_choosesTheDefaultStarterTemplate_whichPresetsPrograms() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    wizard.updateTitle("Single-Purpose Survey")
    wizard.nextStep() // MODE_AND_PURPOSE
    val details = { state.surveyEditor.uiState.value.survey.draft.details }

    // EUDR offers starter templates; the first (EUDR) is chosen and presets its program.
    wizard.togglePurposePack("eudr_due_diligence")
    assertEquals(listOf("eudr_due_diligence"), wizard.uiState.value.purpose.purposeIds)
    assertEquals(
      listOf("eudr", "uk_frc"),
      assertNotNull(wizard.uiState.value.purpose.selectedPurposePack)
        .effectiveStarterTemplates
        .map {
          it.id
        },
    )
    assertEquals("eudr", wizard.uiState.value.purpose.starterTemplateId)
    assertEquals(listOf("eudr"), details().programIds)
    assertEquals(
      listOf("eudr", "uk_frc", "rainforest_alliance", "fairtrade"),
      wizard.uiState.value.purpose.offeredProgramIds,
    )
    assertTrue(wizard.uiState.value.purpose.isPurposeValid)

    // A pack without starter templates has a single default one, presetting its only program.
    wizard.togglePurposePack("forest_carbon_inventory")
    assertEquals("", wizard.uiState.value.purpose.starterTemplateId)
    assertEquals(listOf("art_trees"), details().programIds)

    // Deselecting the purpose drops its programs and template.
    wizard.togglePurposePack("forest_carbon_inventory")
    assertEquals(emptyList(), wizard.uiState.value.purpose.purposeIds)
    assertNull(wizard.uiState.value.purpose.selectedPurposePack)
    assertEquals(emptyList(), details().programIds)
    assertEquals("", wizard.uiState.value.purpose.starterTemplateId)
  }

  @Test
  fun starterTemplate_picksFormsAndRules_andPresetsEditablePrograms() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    wizard.updateTitle("UK FRC Survey")
    wizard.nextStep() // MODE_AND_PURPOSE
    val details = { state.surveyEditor.uiState.value.survey.draft.details }

    wizard.togglePurposePack("eudr_due_diligence")
    wizard.selectStarterTemplate("uk_frc")
    assertEquals("uk_frc", wizard.uiState.value.purpose.starterTemplateId)
    assertEquals(listOf("uk_frc"), details().programIds)
    // Program chips are freely editable and only tag the survey.
    wizard.toggleProgram("rainforest_alliance")
    assertEquals(listOf("uk_frc", "rainforest_alliance"), details().programIds)
    wizard.toggleProgram("uk_frc")
    assertEquals(listOf("rainforest_alliance"), details().programIds)
    assertEquals("uk_frc", wizard.uiState.value.purpose.starterTemplateId)
    // UK FRC has no polygon rule for plots over 4 ha.
    assertFalse(
      SurveyWizardRules.requiresEudrPolygonGuardrail(
        details().purposeIds,
        mapOf("eudr_due_diligence" to wizard.uiState.value.purpose.starterTemplateId),
      )
    )

    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES
    assertEquals(
      "UK forest risk commodity legality check",
      assertNotNull(wizard.uiState.value.formQuestions.primaryForm).form.title,
    )
    // UK FRC has its own (empty) export list rather than EUDR's.
    assertEquals(emptyList(), enabledExportProfileIds(state))

    // Switching back to EUDR (forms unedited) replaces the form without asking and presets EUDR.
    wizard.selectStep(CreateSurveyWizardStep.MODE_AND_PURPOSE)
    wizard.selectStarterTemplate("eudr")
    assertNull(wizard.uiState.value.purpose.pendingStarterTemplateId)
    assertEquals(listOf("eudr"), details().programIds)
    assertEquals(
      "Deforestation compliance plot check",
      assertNotNull(wizard.uiState.value.formQuestions.primaryForm).form.title,
    )
  }

  @Test
  fun starterTemplate_afterEditingTheForms_asksWhetherToReplaceThem() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    wizard.updateTitle("Edited Forms Survey")
    wizard.nextStep() // MODE_AND_PURPOSE
    wizard.togglePurposePack("eudr_due_diligence")
    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES
    val primaryForm = { assertNotNull(wizard.uiState.value.formQuestions.primaryForm) }
    val details = { state.surveyEditor.uiState.value.survey.draft.details }

    // The user edits the seeded form.
    val formKey = primaryForm().key
    state.surveyEditor
      .formEditor(formKey)
      .questions
      .deleteQuestion(primaryForm().form.questions.last().key)
    val editedQuestions = primaryForm().form.questions
    assertEquals(true, primaryForm().form.templateOrigin?.modified)
    wizard.selectStep(CreateSurveyWizardStep.MODE_AND_PURPOSE)

    // Cancelling keeps everything as it was.
    wizard.selectStarterTemplate("uk_frc")
    assertEquals("uk_frc", wizard.uiState.value.purpose.pendingStarterTemplateId)
    assertEquals("eudr", wizard.uiState.value.purpose.starterTemplateId)
    wizard.resolveStarterTemplateChange(null)
    assertNull(wizard.uiState.value.purpose.pendingStarterTemplateId)
    assertEquals("eudr", wizard.uiState.value.purpose.starterTemplateId)
    assertEquals(listOf("eudr"), details().programIds)

    // Keeping the forms switches the template (and its programs) but leaves the edited form.
    wizard.selectStarterTemplate("uk_frc")
    wizard.resolveStarterTemplateChange(false)
    assertEquals("uk_frc", wizard.uiState.value.purpose.starterTemplateId)
    assertEquals(listOf("uk_frc"), details().programIds)
    wizard.selectStep(CreateSurveyWizardStep.MAP_FEATURES)
    assertEquals(editedQuestions, primaryForm().form.questions)

    // Replacing them seeds the new template's form.
    wizard.selectStep(CreateSurveyWizardStep.MODE_AND_PURPOSE)
    wizard.selectStarterTemplate("eudr")
    assertEquals("eudr", wizard.uiState.value.purpose.pendingStarterTemplateId)
    wizard.resolveStarterTemplateChange(true)
    assertEquals("Deforestation compliance plot check", primaryForm().form.title)
    assertTrue(primaryForm().form.questions.any { it.name == "deforestation_free" })
    // The new form records the template it came from, unmodified.
    assertEquals(
      TemplateOrigin("eudr_plot_registration", 1, modified = false),
      primaryForm().form.templateOrigin,
    )
  }

  @Test
  fun switchingPurpose_replacesStarterTemplatesAndCleansUpSecondaryForms() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    wizard.updateTitle("Coop and Restoration")
    wizard.nextStep() // MODE_AND_PURPOSE
    val coopPack =
      wizard.uiState.value.purpose.sortedPurposePacks.first {
        it.title.get("en") == "Coop annual certification audit"
      }
    wizard.togglePurposePack(coopPack.id)
    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES

    val editor = state.surveyEditor.uiState.value
    assertEquals(2, editor.forms.size)
    val coopSecondaryForm = editor.forms[1]
    assertNotNull(editor.datasets.firstOrNull { it.linkedFormKey == coopSecondaryForm.key })

    // Switching purpose to FERM replaces the starter templates with FERM's single template
    wizard.selectStep(CreateSurveyWizardStep.MODE_AND_PURPOSE)
    wizard.togglePurposePack("ferm_restoration")
    wizard.selectStep(CreateSurveyWizardStep.MAP_FEATURES)
    val afterSwitch = state.surveyEditor.uiState.value
    assertEquals(1, afterSwitch.forms.size)
    assertEquals("Ecosystem restoration site check", afterSwitch.forms[0].form.title)
    assertTrue(afterSwitch.datasets.none { it.linkedFormKey == coopSecondaryForm.key })
  }

  @Test
  fun purposeWithSeveralTemplates_createsSeveralForms() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    wizard.updateTitle("Coop Audit")
    wizard.nextStep() // MODE_AND_PURPOSE
    val coopPack =
      wizard.uiState.value.purpose.sortedPurposePacks.first {
        it.title.get("en") == "Coop annual certification audit"
      }
    assertEquals(2, coopPack.formTemplateIds.size)

    wizard.togglePurposePack(coopPack.id)
    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES

    val forms = state.surveyEditor.uiState.value.forms
    assertEquals(2, forms.size)
    assertEquals("Coop member plot audit", forms[1].form.title)
  }

  @Test
  fun changingPurposes_keepsFormsTheOrganizerAdded() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    wizard.updateTitle("Organizer Forms")
    wizard.nextStep() // MODE_AND_PURPOSE
    wizard.togglePurposePack("producer_registration")
    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES
    wizard.nextStep() // FORM_QUESTIONS

    val keysBefore = state.surveyEditor.uiState.value.forms.map { it.key }.toSet()
    state.surveyEditor.addForm()
    val addedKey = state.surveyEditor.uiState.value.forms.map { it.key }.first { it !in keysBefore }

    wizard.selectStep(CreateSurveyWizardStep.MODE_AND_PURPOSE)
    wizard.togglePurposePack("ferm_restoration")
    wizard.selectStep(CreateSurveyWizardStep.FORM_QUESTIONS)

    val forms = state.surveyEditor.uiState.value.forms
    assertEquals(2, forms.size)
    assertEquals("Ecosystem restoration site check", forms[0].form.title)
    assertEquals(addedKey, forms[1].key)
  }

  @Test
  fun eudrPurposePack_enforcesPolygonGuardrail_andEnablesTheEudrExport() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Kirinyaga EUDR Coffee Plots")
    wizard.nextStep() // MODE_AND_PURPOSE
    wizard.selectCollectionMode(SurveyCollectionMode.FIELD_SURVEY)
    wizard.togglePurposePack("eudr_due_diligence")

    wizard.nextStep() // SURVEY_AREA (required in all collection modes; defaults to org country)
    assertFalse(wizard.uiState.value.canSkipCurrentStep)
    assertEquals("Kenya", wizard.uiState.value.area.surveyArea?.name)
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES

    val layer = assertNotNull(wizard.uiState.value.mapFeatures.primaryMapLayer)
    assertEquals(GeometryType.POLYGON, layer.geometryType)

    wizard.nextStep() // FORM_QUESTIONS
    assertTrue("eudr_geojson" in enabledExportProfileIds(state))
  }

  @Test
  fun careSovereigntyDefaults_applyForIplcOrganizationsOrTenureConcepts() {
    assertTrue(
      SurveyWizardRules.usesIplcCareDefaults(OrganizationType.IPLC_ORGANIZATION, emptySet())
    )
    assertTrue(
      SurveyWizardRules.usesIplcCareDefaults(
        OrganizationType.NGO,
        setOf("iplc.customary_rights"),
      )
    )
    assertFalse(SurveyWizardRules.usesIplcCareDefaults(OrganizationType.NGO, emptySet()))

    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    wizard.updateTitle("Community Forest Tenure Survey")
    wizard.applyCareSovereigntyDefaults()

    val sharing = state.surveyEditor.uiState.value.sharing
    assertEquals(SharingPolicy.RESTRICTED, sharing.policy)
    assertEquals(PeerDataVisibility.OWN_ONLY, sharing.peerDataVisibility)
    assertTrue(wizard.uiState.value.sharing.collectorConsentRequired)
    assertEquals(
      SurveyWizardRules.DEFAULT_FPIC_CONSENT_TEXT,
      wizard.uiState.value.sharing.collectorConsentText,
    )
    assertTrue(wizard.uiState.value.sharing.careReadiness.careSovereigntyApplied)
  }

  @Test
  fun artTreesPurposePacks_seedActivityDataAndBiomassInventoryTemplatesWithArtTreesProgram() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Jurisdictional REDD+ MRV")
    wizard.nextStep() // MODE_AND_PURPOSE

    // 1. Selecting Deforestation & land-use change (Activity Data) offers only art_trees,
    // defaults to SAMPLE_PLOTS + VISUAL_CLASSIFICATION, and enables ART-TREES Activity Data export.
    wizard.togglePurposePack("deforestation_activity_data")
    assertEquals(listOf("deforestation_activity_data"), wizard.uiState.value.purpose.purposeIds)
    assertEquals(listOf("art_trees"), wizard.uiState.value.purpose.offeredProgramIds)
    assertEquals(
      listOf("art_trees"),
      state.surveyEditor.uiState.value.survey.draft.details.programIds,
    )
    assertEquals(
      WizardMapFeatureSource.SAMPLE_PLOTS,
      wizard.uiState.value.mapFeatures.mapFeatureSource,
    )

    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES

    val activityUi = wizard.uiState.value
    assertEquals(
      "Forest change & activity data plot",
      assertNotNull(activityUi.formQuestions.primaryForm).form.title,
    )
    assertEquals(listOf("art_trees_activity_data_geojson"), enabledExportProfileIds(state))

    // 2. Switching to Forest carbon & biomass inventory (Emission Factors) also offers only
    // art_trees, keeps SAMPLE_PLOTS, and seeds the ground biomass inventory plot form.
    wizard.selectStep(CreateSurveyWizardStep.MODE_AND_PURPOSE)
    wizard.togglePurposePack("forest_carbon_inventory")
    assertEquals(listOf("forest_carbon_inventory"), wizard.uiState.value.purpose.purposeIds)
    assertEquals(listOf("art_trees"), wizard.uiState.value.purpose.offeredProgramIds)
    assertEquals(
      listOf("art_trees"),
      state.surveyEditor.uiState.value.survey.draft.details.programIds,
    )
    assertEquals(
      WizardMapFeatureSource.SAMPLE_PLOTS,
      wizard.uiState.value.mapFeatures.mapFeatureSource,
    )

    wizard.selectStep(CreateSurveyWizardStep.MAP_FEATURES)
    val biomassUi = wizard.uiState.value
    assertEquals(
      "Forest carbon & biomass inventory plot",
      assertNotNull(biomassUi.formQuestions.primaryForm).form.title,
    )
    assertEquals(listOf("art_trees_biomass_inventory_geojson"), enabledExportProfileIds(state))
  }

  /** A data holder whose organizations load only when the returned callback runs. */
  /** The export profiles the wizard's survey enables: those of its purposes and form templates. */
  private fun enabledExportProfileIds(state: WebAppState): List<String> {
    val draft = state.surveyEditor.uiState.value.survey.draft
    return ExportSurveyDataUseCase()
      .enabledProfiles(
        library = state.createSurveyWizard.uiState.value.purpose.library,
        purposeIds = draft.details.purposeIds,
        usedTemplateIds = draft.forms.mapNotNull { it.form.templateOrigin?.templateId }.toSet(),
      )
      .map { it.id }
  }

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
