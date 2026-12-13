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
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.SampleDeviceStorage
import org.openforis.collectone.app.data.datasource.local.store.runDirect
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.datasource.remote.SeedUserDataService
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.data.seed.SampleSurveyEditorData
import org.openforis.collectone.app.data.sync.Rebaser
import org.openforis.collectone.app.data.sync.RecordFolds
import org.openforis.collectone.app.di.AppDataHolder
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationRole
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.SampleMethod
import org.openforis.collectone.app.resources.Res as AppRes
import org.openforis.collectone.app.resources.domain_quota_max_surveys_per_owner
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.SamplingAreaResult
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.ui.WebAppState
import org.openforis.collectone.web.ui.createSurveyWizard
import org.openforis.collectone.web.ui.surveyEditor
import org.openforis.collectone.web.ui.surveyeditor.sampling.SampleGenerationOutcome
import org.openforis.collectone.web.ui.surveyeditor.ui

class CreateSurveyWizardPersistenceAndFinishTest {
  @Test
  fun finishWizard_whenSurveyCreationLimitExceeded_abortsAndShowsErrorMessage() {
    // Local data only, so the edits below aren't replaced by the sample service's view.
    val dataHolder = AppDataHolder(localStore = seededStore())
    runDirect {
      dataHolder.localStore.transaction {
        updateOrganization(Organization.ALL_USERS_ID) { org ->
          val currentLimits = org.quotaLimits
          org.copy(
            quotaLimits = currentLimits.copy(maxSurveysPerOwner = 1),
            // The sample user is a platform admin, who isn't limited; make them a regular user.
            members = org.members.map { it.copy(role = OrganizationRole.MEMBER) },
          )
        }
      }
    }
    val state = WebAppState(dataHolder = dataHolder)
    state.createSurveyWizard.startWizard(null)
    val wizard = state.createSurveyWizard
    wizard.updateTitle("Survey Exceeding Limits")
    wizard.finishWizard()
    val ui = wizard.uiState.value
    assertEquals(
      AppRes.string.domain_quota_max_surveys_per_owner,
      assertIs<UiText.Resource>(ui.progress.importErrorMessage).resource,
    )
  }

  @Test
  fun finishWizard_platformAdminPastTheSurveyLimit_createsTheSurvey() {
    val dataHolder = sampleDataHolder()
    runDirect {
      dataHolder.organizationRepository.updateOrganization(Organization.ALL_USERS_ID) { org ->
        val currentLimits = org.quotaLimits
        org.copy(quotaLimits = currentLimits.copy(maxSurveysPerOwner = 1))
      }
    }
    val state = WebAppState(dataHolder = dataHolder)
    state.createSurveyWizard.startWizard(null)
    val wizard = state.createSurveyWizard
    val surveyId = wizard.uiState.value.progress.workingSurveyId
    wizard.updateTitle("Admin Survey Past The Limit")
    wizard.finishWizard()

    assertNull(wizard.uiState.value.progress.importErrorMessage)
    val created =
      state.viewModels.dashboardSurveys.uiState.value.surveys.first { it.id == surveyId }
    assertEquals("Admin Survey Past The Limit", created.title)
  }

  private fun withSyncEngineDataHolder(block: (AppDataHolder) -> Unit) {
    val service = SeedUserDataService()
    val dataHolder =
      AppDataHolder(
        localStore = seededStore(),
        grpcClient = service.client(),
        enableSyncEngine = true,
      )
    try {
      block(dataHolder)
    } finally {
      dataHolder.syncCoordinator?.stop()
    }
  }

  private fun simulateWorkingCopyAutosave(dataHolder: AppDataHolder, surveyId: String) {
    runDirect {
      dataHolder.localStore.transaction {
        val pendingForSurvey =
          outbox().filter { (it.target as? MutationTarget.Survey)?.surveyId == surveyId }
        val folded = RecordFolds.survey(surveyBase(surveyId), surveyId, pendingForSurvey).value!!
        val syncedBase =
          folded.copy(
            saved = folded.saved?.copy(record_version = 1L),
            workingCopy = folded.workingCopy?.copy(record_version = 2L),
          )
        putOutbox(outbox() - pendingForSurvey.toSet())
        Rebaser(this).acceptSurvey(surveyId, syncedBase, replace = true)
      }
    }
  }

  private fun foldSurveyOutbox(dataHolder: AppDataHolder, surveyId: String) = runDirect {
    dataHolder.localStore.transaction {
      val pendingForSurvey =
        outbox().filter { (it.target as? MutationTarget.Survey)?.surveyId == surveyId }
      RecordFolds.survey(surveyBase(surveyId), surveyId, pendingForSurvey).value
    }
  }

  @Test
  fun finishWizard_withSyncEngineAndSyncedWorkingCopy_savesPurposePackFormsAndMapLayers() =
    withSyncEngineDataHolder { dataHolder ->
      val state = WebAppState(dataHolder = dataHolder)
      state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
      val wizard = state.createSurveyWizard
      val surveyId = wizard.uiState.value.progress.workingSurveyId

      // Step 1: Overview -> Step 2: Mode & Purpose (EUDR) -> Step 3 -> Step 4: Map features
      wizard.updateTitle("Synced EUDR Survey")
      wizard.nextStep()
      wizard.togglePurposePack("eudr_due_diligence")
      wizard.nextStep()
      wizard.nextStep()
      assertTrue(state.surveyEditor.uiState.value.survey.draft.forms.isNotEmpty())
      assertTrue(state.surveyEditor.uiState.value.survey.draft.datasets.isNotEmpty())

      // Simulate the 1.5s debounced working-copy autosave completing against the server while the
      // user is still in the wizard.
      simulateWorkingCopyAutosave(dataHolder, surveyId)
      val baseBeforeFinish = runDirect {
        dataHolder.localStore.transaction { surveyBase(surveyId) }
      }
      assertNotNull(baseBeforeFinish?.workingCopy)

      // Finish the wizard and verify both local runtime collections and the outbox mutations that
      // publish the saved survey to the server.
      wizard.finishWizard()

      val savedForms = runDirect { dataHolder.localStore.transaction { forms(surveyId) } }
      val savedLayers = runDirect { dataHolder.localStore.transaction { mapLayers(surveyId) } }
      val savedConfig = runDirect { dataHolder.localStore.transaction { surveyConfig(surveyId) } }
      assertTrue(savedForms.isNotEmpty(), "Expected forms to be saved after finishing wizard")
      assertTrue(savedLayers.isNotEmpty(), "Expected map layers to be saved after finishing wizard")
      assertEquals(listOf("eudr_due_diligence"), savedConfig?.purposeIds)

      val serverAfterPublish = foldSurveyOutbox(dataHolder, surveyId)
      val serverSaved = assertNotNull(serverAfterPublish?.saved)
      assertNull(serverAfterPublish.workingCopy)
      assertTrue(serverSaved.forms.isNotEmpty())
      assertTrue(serverSaved.map_config?.layers.orEmpty().isNotEmpty())
      assertEquals(listOf("eudr_due_diligence"), serverSaved.purpose_ids)
    }

  /** A new app session (as after a page reload) on [holder]'s stored data. */
  private fun reloaded(holder: AppDataHolder) =
    WebAppState(
      dataHolder =
        AppDataHolder(
          localStore = holder.localStore,
          grpcClient = SeedUserDataService().client(),
          deviceStorageClient = { SampleDeviceStorage },
        )
    )

  @Test
  fun reloadingWithUnfinishedWizardSurvey_restoresItsDetailsAndSettings() {
    val holder = sampleDataHolder()
    val state = WebAppState(dataHolder = holder)
    val wizard = state.createSurveyWizard
    wizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val workingId = wizard.uiState.value.progress.workingSurveyId
    wizard.updateTitle("Resumable Survey")
    wizard.updateDescription("Kept across reloads")
    wizard.nextStep() // MODE_AND_PURPOSE
    wizard.togglePurposePack("producer_registration")
    wizard.nextStep() // SURVEY_AREA
    wizard.nextStep() // MAP_FEATURES
    // Sample plots aren't the purpose's default, so this is the organizer's own choice.
    wizard.selectMapFeatureSource(WizardMapFeatureSource.SAMPLE_PLOTS)
    assertTrue(assertNotNull(wizard.uiState.value.mapFeatures.primaryMapLayer).isGenerated)

    val resumed = reloaded(holder)
    val resumedWizard = resumed.createSurveyWizard
    resumedWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    assertTrue(resumedWizard.uiState.value.progress.isPromptingUnsavedDraft)
    assertEquals(workingId, resumedWizard.uiState.value.progress.workingSurveyId)

    resumedWizard.continueUnsavedDraft()
    val ui = resumedWizard.uiState.value
    assertEquals("Resumable Survey", ui.overview.title)
    assertEquals("Kept across reloads", ui.overview.description)
    assertEquals(SampleOrganizationsData.KENYA_FOREST_SERVICE, ui.overview.organizationId)
    assertEquals(listOf("producer_registration"), ui.purpose.purposeIds)
    assertEquals(WizardMapFeatureSource.SAMPLE_PLOTS, ui.mapFeatures.mapFeatureSource)

    // Moving on keeps the organizer's choices instead of re-applying the purpose's defaults.
    resumedWizard.selectStep(CreateSurveyWizardStep.MAP_FEATURES)
    val layer = assertNotNull(resumedWizard.uiState.value.mapFeatures.primaryMapLayer)
    assertTrue(layer.isGenerated)
    assertEquals(1, resumed.surveyEditor.uiState.value.forms.size)
  }

  @Test
  fun returningToWizardWithOnlyAutoFilledSettings_startsFreshWithoutPrompting() {
    val holder = sampleDataHolder()
    val state = WebAppState(dataHolder = holder)
    val wizard = state.createSurveyWizard
    wizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val firstWorkingId = wizard.uiState.value.progress.workingSurveyId
    // As when organizations load after the wizard opened: the default organization (with its
    // survey area and sharing) is applied by the wizard, leaving a working copy behind.
    state.surveyEditor.setOrganization(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    assertNotNull(runDirect { holder.surveyEditorRepository.getWorkingCopyDraft(firstWorkingId) })

    // After a reload, the empty unfinished survey is replaced by a fresh one without asking.
    val resumed = reloaded(holder)
    resumed.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val ui = resumed.createSurveyWizard.uiState.value
    assertFalse(ui.progress.isPromptingUnsavedDraft)
    assertTrue(
      ui.progress.workingSurveyId.isNotBlank() && ui.progress.workingSurveyId != firstWorkingId
    )
    assertFalse(
      resumed.viewModels.dashboardSurveys.uiState.value.surveys.any { it.id == firstWorkingId }
    )
  }

  @Test
  fun returningToWizardWithUnsavedDraft_promptsToContinueOrDiscard() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard
    val firstWorkingId = wizard.uiState.value.progress.workingSurveyId

    wizard.updateTitle("Unsaved Wizard Draft")
    wizard.nextStep()
    assertEquals(CreateSurveyWizardStep.MODE_AND_PURPOSE, wizard.uiState.value.progress.currentStep)

    // Leaving the wizard without canceling (e.g., clicking the logo) and re-opening it prompts
    // whether to continue or discard the unsaved draft.
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    assertTrue(wizard.uiState.value.progress.isPromptingUnsavedDraft)
    assertEquals(firstWorkingId, wizard.uiState.value.progress.workingSurveyId)
    assertEquals("Unsaved Wizard Draft", wizard.uiState.value.overview.title)
    assertEquals(CreateSurveyWizardStep.MODE_AND_PURPOSE, wizard.uiState.value.progress.currentStep)

    // Continuing keeps the previous draft and step.
    wizard.continueUnsavedDraft()
    assertFalse(wizard.uiState.value.progress.isPromptingUnsavedDraft)
    assertEquals(firstWorkingId, wizard.uiState.value.progress.workingSurveyId)
    assertEquals("Unsaved Wizard Draft", wizard.uiState.value.overview.title)

    // Leaving and re-opening again, then discarding deletes the old draft and starts fresh.
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    assertTrue(wizard.uiState.value.progress.isPromptingUnsavedDraft)

    wizard.discardUnsavedDraft()
    assertFalse(wizard.uiState.value.progress.isPromptingUnsavedDraft)
    assertFalse(
      state.viewModels.dashboardSurveys.uiState.value.surveys.any { it.id == firstWorkingId }
    )
    val newWorkingId = wizard.uiState.value.progress.workingSurveyId
    assertTrue(newWorkingId.isNotBlank() && newWorkingId != firstWorkingId)
    assertEquals("", wizard.uiState.value.overview.title)
    assertEquals(CreateSurveyWizardStep.OVERVIEW, wizard.uiState.value.progress.currentStep)
  }

  @Test
  fun sampleDesignPreview_withSyncEngineAndWorkingCopyAutosave_preservesAreaAndEnablesRegenerate() =
    withSyncEngineDataHolder { dataHolder ->
      val state = WebAppState(dataHolder = dataHolder)
      state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
      val wizard = state.createSurveyWizard
      val surveyId = wizard.uiState.value.progress.workingSurveyId

      wizard.updateTitle("Synced Sampling Preview")
      wizard.nextStep() // MODE_AND_PURPOSE
      wizard.togglePurposePack("lulc_training_data")
      wizard.nextStep() // SURVEY_AREA (keep default Kenya survey area)
      assertNotNull(wizard.uiState.value.area.surveyArea)
      wizard.nextStep() // MAP_FEATURES
      wizard.selectMapFeatureSource(WizardMapFeatureSource.SAMPLE_PLOTS)

      val layerKey = assertNotNull(wizard.uiState.value.mapFeatures.primaryMapLayer).key
      val firstOutcome = runDirect { state.surveyEditor.generateSample(layerKey) }
      val firstGenerated = assertIs<SampleGenerationOutcome.Generated>(firstOutcome)
      assertTrue(firstGenerated.plotCount > 0)

      // Simulate debounced working-copy autosave syncing to the server while in Step 4.
      simulateWorkingCopyAutosave(dataHolder, surveyId)

      state.surveyEditor.updateSampleDesign(layerKey) {
        it.copy(method = SampleMethod.SIMPLE_RANDOM, count = 25)
      }

      val updatedDataset = assertNotNull(wizard.uiState.value.mapFeatures.primaryMapLayer)
      val updatedConfig = assertNotNull(updatedDataset.generator)
      assertNotNull(updatedConfig.lastRun)
      assertTrue(state.surveyEditor.isDesignStale(updatedDataset))
      assertNull(state.surveyEditor.datasets.uiState.value.regenerateBlockedReason(updatedDataset))
      assertIs<SamplingAreaResult.Ready>(state.surveyEditor.samplingArea(updatedConfig))

      // Regenerating ("Update preview") succeeds with the new count.
      val secondOutcome = runDirect { state.surveyEditor.generateSample(layerKey) }
      val secondGenerated = assertIs<SampleGenerationOutcome.Generated>(secondOutcome)
      assertEquals(25, secondGenerated.plotCount)

      val regenerated = assertNotNull(wizard.uiState.value.mapFeatures.primaryMapLayer)
      assertEquals(25, regenerated.rows.size)
      assertEquals(SampleMethod.SIMPLE_RANDOM, regenerated.generator?.method)
      assertFalse(state.surveyEditor.isDesignStale(regenerated))
      val editorLayer =
        assertNotNull(state.surveyEditor.uiState.value.datasets.firstOrNull { it.key == layerKey })
      assertEquals(regenerated.rows, editorLayer.rows)
    }

  @Test
  fun formQuestionsStep_andFinishWizard_blockVariantIncompatibleFormsUntilResolved() {
    val state = WebAppState(dataHolder = sampleDataHolder())
    state.createSurveyWizard.startWizard(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    val wizard = state.createSurveyWizard

    wizard.updateTitle("Variant Guardrail Survey")
    wizard.nextStep() // MODE_AND_PURPOSE
    wizard.selectCollectionMode(SurveyCollectionMode.VISUAL_CLASSIFICATION)
    wizard.togglePurposePack("lulc_training_data")
    wizard.nextStep() // SURVEY_AREA
    state.surveyEditor.setSurveyArea(SampleSurveyEditorData.kenyaSurveyArea())
    wizard.nextStep() // MAP_FEATURES
    wizard.nextStep() // FORM_QUESTIONS
    assertEquals(CreateSurveyWizardStep.FORM_QUESTIONS, wizard.uiState.value.progress.currentStep)

    val primaryFormKey = assertNotNull(wizard.uiState.value.formQuestions.primaryForm).key
    val formEditor = state.surveyEditor.formEditor(primaryFormKey)

    // 1. Add a GPS-only location question to the web-enabled form: advancing and saving succeed.
    formEditor.questions.addQuestion(EditorQuestionType.LOCATION)
    val gpsKey = assertNotNull(formEditor.editor.uiState.value.selectedKey)
    formEditor.questions.updateQuestionLabel(gpsKey, "GPS stake")
    formEditor.questions.updateCapture(gpsKey, GeometryCapture.GPS_ONLY)
    formEditor.editor.selectFormSettings()

    assertFalse(wizard.uiState.value.formQuestions.hasFormVariantIncompatibility)
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)

    // 2. Remove the location question, then enable Open in Google Earth with a Photo question:
    // advancing and saving are blocked.
    formEditor.questions.deleteQuestion(gpsKey)

    formEditor.questions.addQuestion(EditorQuestionType.PHOTO)
    val photoKey = assertNotNull(formEditor.editor.uiState.value.selectedKey)
    formEditor.questions.updateQuestionLabel(photoKey, "Plot photo")
    formEditor.editor.updateOpenInGoogleEarth(true)
    formEditor.editor.selectFormSettings()

    assertTrue(wizard.uiState.value.formQuestions.hasFormVariantIncompatibility)
    assertFalse(wizard.uiState.value.canProceedFromCurrentStep)
    wizard.nextStep()
    assertEquals(CreateSurveyWizardStep.FORM_QUESTIONS, wizard.uiState.value.progress.currentStep)
    assertTrue(
      formEditor.editor.uiState.value.selectedKey in
        formEditor.editor.uiState.value.form.googleEarthIncompatibleQuestions().map { it.key }
    )

    // 3. Turn off Open in Google Earth: advancing to SHARING and finishing now succeed.
    formEditor.editor.updateOpenInGoogleEarth(false)
    assertFalse(wizard.uiState.value.formQuestions.hasFormVariantIncompatibility)
    assertTrue(wizard.uiState.value.canProceedFromCurrentStep)

    wizard.nextStep()
    assertEquals(CreateSurveyWizardStep.SHARING, wizard.uiState.value.progress.currentStep)
    wizard.finishWizard()
    assertEquals("", wizard.uiState.value.progress.workingSurveyId)
  }
}
