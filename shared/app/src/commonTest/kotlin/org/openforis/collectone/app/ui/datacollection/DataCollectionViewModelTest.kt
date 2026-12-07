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
package org.openforis.collectone.app.ui.datacollection

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import openforis.collectone.v1.forms.DataType
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.domain.model.updatedAtLabel
import org.openforis.collectone.app.domain.usecase.LaunchFormUseCase
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.domain_notice_entity_submitted
import org.openforis.collectone.app.resources.domain_quota_max_submissions_per_entity
import org.openforis.collectone.app.testing.takeReceivedItems
import org.openforis.collectone.app.ui.navigation.MainSurveyViewMode
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.MapDrawingKind
import org.openforis.collectone.core.forms.ui.WorkbenchExampleForm

/**
 * Fixtures are built outside `runNow` on purpose: the view model's `Dispatchers.Unconfined` scope
 * only runs nested coroutines after the current one yields, so a fixture built inside an Unconfined
 * block would not see its own state updates until the block ends.
 */
class DataCollectionViewModelTest {
  @Test
  fun initialState_hasNoSelectionAndNoOpenForm_withSeededContent() {
    val f = DataCollectionFixture()
    assertNull(f.uiState.selection.selectedEntityId)
    assertNull(f.uiState.selection.selectedSubmissionId)
    assertFalse(f.uiState.isDataCollectionFormOpen)
    assertFalse(f.uiState.hasSelectedRecord)
    assertTrue(f.uiState.survey.forms.isNotEmpty())
    assertTrue(f.uiState.survey.entities.isNotEmpty())
    assertTrue(f.uiState.mobileForms.all { it.availability.includesMobile })
    assertTrue(f.uiState.webForms.all { it.availability.includesWeb })
    assertEquals(
      f.uiState.survey.entities.sumOf { it.submissions.size } +
        f.uiState.survey.standaloneSubmissions.size,
      f.uiState.allSubmissions.size,
    )
    assertTrue(f.sharingUiState.canSharePdfFiles)
  }

  @Test
  fun launchFormFromFab_opensEntityRefStepForEntityForms() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.events.test {
      f.viewModel.openAvailableFormsSheet()
      assertTrue(f.uiState.openForm.isAvailableFormsSheetOpen)
      assertTrue(takeReceivedItems().contains(DataCollectionEvent.FormsSheetOpened))

      f.viewModel.launchFormFromFab("form-eudr-baseline", pickerMode = MainSurveyViewMode.LIST)

      assertFalse(f.uiState.openForm.isAvailableFormsSheetOpen)
      assertTrue(f.uiState.isDataCollectionFormOpen)
      assertTrue(f.uiState.openForm.wasFormLaunchedWithoutEntity)
      assertNull(f.uiState.openForm.activeDataCollectionEntityId)
      assertEquals("form-eudr-baseline", f.uiState.openForm.activeDataCollectionFormId)
      assertEquals(MainSurveyViewMode.LIST, f.uiState.openForm.entityRefSelectorViewMode)
      assertTrue(f.uiState.isCurrentFormStepEntityRef)
      assertEquals(
        listOf(
          "00000007-640e-5ed7-9874-4d6b6717f21d",
          "00000008-15d0-51f2-84eb-a72dfea5a747",
          "00000009-1699-51bb-b7a3-f90a60bedd4d",
        ),
        f.uiState.eligibleEntitiesForActiveForm.map { it.id },
      )
      val events = takeReceivedItems()
      assertTrue(events.contains(DataCollectionEvent.FormOpened))
      assertTrue(events.contains(DataCollectionEvent.LayersSheetClosed))
    }
  }

  @Test
  fun entityRefSearch_filtersCandidates_andClearResets() {
    val f = DataCollectionFixture()
    f.viewModel.launchFormFromFab("form-eudr-baseline")
    assertEquals(3, f.uiState.filteredEntityRefCandidates.size)

    f.viewModel.updateEntityRefSearchQuery("108")
    assertEquals(
      listOf("00000008-15d0-51f2-84eb-a72dfea5a747"),
      f.uiState.filteredEntityRefCandidates.map { it.id },
    )

    f.viewModel.clearEntityRefSearchQuery()
    assertEquals("", f.uiState.openForm.entityRefSearchQuery)
    assertEquals(3, f.uiState.filteredEntityRefCandidates.size)
  }

  @Test
  fun selectEntityRefForActiveForm_fillsForm_selectsAndFramesFeature() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.launchFormFromFab("form-eudr-baseline")
    val controller = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)
    assertFalse(controller.nextStep())
    val epochBefore = f.uiState.openForm.entityRefFramingEpoch
    f.viewModel.events.test {
      f.viewModel.selectEntityRefForActiveForm("00000008-15d0-51f2-84eb-a72dfea5a747")

      assertEquals(
        "00000008-15d0-51f2-84eb-a72dfea5a747",
        f.uiState.openForm.activeDataCollectionEntityId,
      )
      assertEquals("00000008-15d0-51f2-84eb-a72dfea5a747", f.uiState.selection.selectedEntityId)
      assertEquals(epochBefore + 1, f.uiState.openForm.entityRefFramingEpoch)
      assertEquals(
        "00000008-15d0-51f2-84eb-a72dfea5a747",
        controller.stringAt(LaunchFormUseCase.ENTITY_REF_FIELD_PATH),
      )
      val events = takeReceivedItems()
      val recentered = assertIs<DataCollectionEvent.MapRecenteredOnEntity>(events.single())
      assertEquals("00000008-15d0-51f2-84eb-a72dfea5a747", recentered.entity.id)
      assertTrue(controller.nextStep())
      assertFalse(f.uiState.isCurrentFormStepEntityRef)

      // A map feature from another data table is rejected.
      val form = assertNotNull(f.uiState.activeDataCollectionForm)
      val other = f.uiState.survey.entities.first { it.datasetId != form.targetDatasetId }
      takeReceivedItems() // Drops the events so far, to assert on the next action alone.
      f.viewModel.selectEntityRefForActiveForm(other.id)
      assertEquals(
        "00000008-15d0-51f2-84eb-a72dfea5a747",
        f.uiState.openForm.activeDataCollectionEntityId,
      )
      assertEquals(epochBefore + 1, f.uiState.openForm.entityRefFramingEpoch)
      expectNoEvents()
    }
  }

  @Test
  fun entityRefTargetFromSelection_isTheFeatureSelectedBeforeTheFormOpened() {
    val f = DataCollectionFixture()
    f.viewModel.onEntitySelected("00000008-15d0-51f2-84eb-a72dfea5a747")

    f.viewModel.launchFormFromFab("form-eudr-baseline")

    assertNull(f.uiState.openForm.activeDataCollectionEntityId)
    val target = assertNotNull(f.uiState.entityRefTargetFromSelection)
    assertEquals("00000008-15d0-51f2-84eb-a72dfea5a747", target.id)

    f.viewModel.selectEntityRefForActiveForm(target.id)

    assertEquals(
      "00000008-15d0-51f2-84eb-a72dfea5a747",
      f.uiState.openForm.activeDataCollectionEntityId,
    )
    assertNull(f.uiState.entityRefTargetFromSelection)
  }

  @Test
  fun entityRefTargetFromSelection_followsASelectionMadeAfterTheFormOpened() {
    val f = DataCollectionFixture()
    f.viewModel.launchFormFromFab("form-eudr-baseline")
    assertNull(f.uiState.entityRefTargetFromSelection)

    f.viewModel.onEntitySelected("00000009-1699-51bb-b7a3-f90a60bedd4d")

    assertEquals(
      "00000009-1699-51bb-b7a3-f90a60bedd4d",
      f.uiState.entityRefTargetFromSelection?.id,
    )
  }

  @Test
  fun entityRefTargetFromSelection_ignoresFeaturesOfOtherDataTables() {
    val f = DataCollectionFixture()
    f.viewModel.launchFormFromFab("form-eudr-baseline")
    val form = assertNotNull(f.uiState.activeDataCollectionForm)
    val other = f.uiState.survey.entities.first { it.datasetId != form.targetDatasetId }

    f.viewModel.onEntitySelected(other.id)

    assertNull(f.uiState.entityRefTargetFromSelection)
  }

  @Test
  fun launchFormForEntity_prepopulatesReference_selectsEntity_andOpensForm() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.events.test {
      f.viewModel.launchFormForEntity("00000009-1699-51bb-b7a3-f90a60bedd4d", "form-eudr-baseline")

      assertTrue(f.uiState.isDataCollectionFormOpen)
      assertFalse(f.uiState.openForm.wasFormLaunchedWithoutEntity)
      assertEquals(
        "00000009-1699-51bb-b7a3-f90a60bedd4d",
        f.uiState.openForm.activeDataCollectionEntityId,
      )
      assertEquals("00000009-1699-51bb-b7a3-f90a60bedd4d", f.uiState.selection.selectedEntityId)
      assertEquals("form-eudr-baseline", f.uiState.openForm.activeDataCollectionFormId)
      assertFalse(f.uiState.isCurrentFormStepEntityRef)
      val controller = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)
      if (LaunchFormUseCase.ENTITY_REF_FIELD_PATH in controller.formState.fieldStates) {
        assertEquals(
          "00000009-1699-51bb-b7a3-f90a60bedd4d",
          controller.stringAt(LaunchFormUseCase.ENTITY_REF_FIELD_PATH),
        )
      }
      assertEquals(
        listOf(
          DataCollectionEvent.LayersSheetClosed,
          DataCollectionEvent.FormOpened,
        ),
        takeReceivedItems(),
      )
    }
  }

  @Test
  fun formsForEntity_onWebOnlyReturnsFormsWithEntitySelectQuestion() {
    val f = DataCollectionFixture()
    val entity = f.uiState.survey.entities.first { it.id == "00000009-1699-51bb-b7a3-f90a60bedd4d" }
    val withEntitySelect =
      FormPreviewItem(
        id = "form-with-select",
        title = "Form With Select",
        description = "",
        version = "1",
        targetDatasetId = entity.datasetId,
        targetDatasetName = entity.datasetName,
        questionCount = 3,
        ctaLabel = "Collect",
        availability = org.openforis.collectone.app.domain.model.FormAvailability.BOTH,
        hasEntitySelectQuestion = true,
      )
    val withoutEntitySelect =
      FormPreviewItem(
        id = "form-without-select",
        title = "Form Without Select",
        description = "",
        version = "1",
        targetDatasetId = entity.datasetId,
        targetDatasetName = entity.datasetName,
        questionCount = 3,
        ctaLabel = "Collect",
        availability = org.openforis.collectone.app.domain.model.FormAvailability.BOTH,
        hasEntitySelectQuestion = false,
      )
    val state =
      f.uiState.let {
        it.copy(survey = it.survey.copy(forms = listOf(withEntitySelect, withoutEntitySelect)))
      }

    val webForms = state.formsForEntity(entity, onWeb = true)
    assertEquals(listOf(withEntitySelect), webForms)

    val mobileForms = state.formsForEntity(entity, onWeb = false)
    assertEquals(listOf(withEntitySelect, withoutEntitySelect), mobileForms)
  }

  @Test
  fun launchFormForEntity_ignoresFormsOfAnotherDataset() = runTest {
    val f = DataCollectionFixture()
    val entity = f.uiState.survey.entities.first { it.id == "00000009-1699-51bb-b7a3-f90a60bedd4d" }
    val foreignForm =
      f.uiState.survey.forms.first { it.requiresEntity && it.targetDatasetId != entity.datasetId }
    f.viewModel.events.test {
      f.viewModel.launchFormForEntity(entity.id, foreignForm.id)
      assertFalse(f.uiState.isDataCollectionFormOpen)
      expectNoEvents()
    }
  }

  @Test
  fun closeActiveFormRunner_clearsFormState_butKeepsSelection() {
    val f = DataCollectionFixture()
    f.viewModel.launchFormForEntity("00000009-1699-51bb-b7a3-f90a60bedd4d", "form-eudr-baseline")
    f.viewModel.closeActiveFormRunner()
    assertFalse(f.uiState.isDataCollectionFormOpen)
    assertNull(f.uiState.openForm.activeDataCollectionEntityId)
    assertNull(f.uiState.openForm.activeDataCollectionFormId)
    assertFalse(f.uiState.openForm.wasFormLaunchedWithoutEntity)
    assertEquals("00000009-1699-51bb-b7a3-f90a60bedd4d", f.uiState.selection.selectedEntityId)
  }

  @Test
  fun completeActiveFormSubmission_recordsSubmission_closesForm_andNotifies() = runTest {
    val f = DataCollectionFixture()
    val before =
      f.uiState.survey.entities
        .first { it.id == "00000008-15d0-51f2-84eb-a72dfea5a747" }
        .submissions
        .size
    f.viewModel.launchFormFromFab("form-eudr-baseline")
    f.viewModel.selectEntityRefForActiveForm("00000008-15d0-51f2-84eb-a72dfea5a747")
    val controller = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)
    f.viewModel.events.test {
      f.viewModel.completeActiveFormSubmission(controller.formState.recordInstance)

      assertFalse(f.uiState.isDataCollectionFormOpen)
      assertFalse(f.uiState.openForm.wasFormLaunchedWithoutEntity)
      assertEquals("00000008-15d0-51f2-84eb-a72dfea5a747", f.uiState.selection.selectedEntityId)
      val after =
        f.uiState.survey.entities.first { it.id == "00000008-15d0-51f2-84eb-a72dfea5a747" }
      assertEquals(before + 1, after.submissions.size)
      assertEquals(SyncStatus.UPLOADING, after.submissions.first().syncStatus)
      val events = takeReceivedItems()
      val notice = assertIs<DataCollectionEvent.Notice>(events.first())
      assertEquals(
        Res.string.domain_notice_entity_submitted,
        assertIs<UiText.Resource>(notice.message).resource,
      )
    }
  }

  @Test
  fun completeActiveFormSubmission_recordsTheDeviceClockAsClientUpdatedAt() = runTest {
    val f = DataCollectionFixture()
    f.submissionClock.current = Instant.parse("2026-10-01T09:30:00Z")
    f.viewModel.launchFormFromFab("form-eudr-baseline")
    f.viewModel.selectEntityRefForActiveForm("00000008-15d0-51f2-84eb-a72dfea5a747")
    val controller = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)

    f.viewModel.completeActiveFormSubmission(controller.formState.recordInstance)

    val saved =
      f.uiState.survey.entities
        .first { it.id == "00000008-15d0-51f2-84eb-a72dfea5a747" }
        .submissions
        .first()
    assertEquals(Instant.parse("2026-10-01T09:30:00Z"), saved.clientUpdatedAt)
    assertNull(saved.serverUpdatedAt)
    assertEquals("2026-10-01 09:30 UTC", saved.updatedAtLabel)
  }

  @Test
  fun completeActiveFormSubmission_whenQuotaExceeded_emitsNoticeAndDoesNotSave() = runTest {
    val f = DataCollectionFixture()
    val activeId = runNow { f.surveyRepository.getActiveSurveyId() }
    runNow {
      f.surveyRepository.updateSurvey(activeId) { survey ->
        survey.copy(quotaLimits = survey.quotaLimits.copy(maxSubmissionsPerEntityPerUser = 1))
      }
    }
    f.viewModel.launchFormFromFab("form-eudr-baseline")
    f.viewModel.selectEntityRefForActiveForm("00000008-15d0-51f2-84eb-a72dfea5a747")
    val controller = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)
    f.viewModel.completeActiveFormSubmission(controller.formState.recordInstance)
    assertFalse(f.uiState.isDataCollectionFormOpen)

    f.viewModel.launchFormFromFab("form-eudr-baseline")
    f.viewModel.selectEntityRefForActiveForm("00000008-15d0-51f2-84eb-a72dfea5a747")
    val controller2 = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)
    f.viewModel.events.test {
      f.viewModel.completeActiveFormSubmission(controller2.formState.recordInstance)
      val notice = takeReceivedItems().filterIsInstance<DataCollectionEvent.Notice>().firstOrNull()
      assertNotNull(notice)
      assertEquals(
        Res.plurals.domain_quota_max_submissions_per_entity,
        assertIs<UiText.Plural>(notice.message).resource,
      )
    }
  }

  @Test
  fun completeActiveFormSubmission_newFeatureHasOnlyItsSaveToProperties() {
    val f = DataCollectionFixture()
    runNow { f.surveyRepository.setActiveSurveyId("00000036-1a1c-5c51-997f-28b67d813aa3") }
    f.viewModel.onSurveyActivated()
    val before = f.uiState.survey.entities.map { it.id }.toSet()
    f.viewModel.launchFormFromFab("form-single-point-land-use")
    f.viewModel.acceptCollectorConsent()
    val controller = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)
    controller.updateGeoPoint("/data/sample_point", -1.292066, 36.821946, accuracyMeters = 4.0)
    controller.updateString("/data/land_use", "primary_forest")
    controller.updateString("/data/observer_note", "Closed canopy.")

    f.viewModel.completeActiveFormSubmission(controller.formState.recordInstance)

    val created = f.uiState.survey.entities.single { it.id !in before }
    // `sample_point` is saved to `geometry`, so it isn't stored again under its question name.
    assertEquals(setOf("geometry", "land_use", "observer_note"), created.properties.keys)
    assertEquals("primary_forest", created.properties["land_use"])
  }

  @Test
  fun completeStandaloneSubmission_selectsTheNewSubmission() {
    val f = DataCollectionFixture()
    val before = f.uiState.survey.standaloneSubmissions.size
    f.viewModel.launchFormFromFab("form-pest-disease-sighting")
    assertTrue(f.uiState.isDataCollectionFormOpen)
    assertFalse(f.uiState.isCurrentFormStepEntityRef)

    f.viewModel.completeActiveFormSubmission()

    assertFalse(f.uiState.isDataCollectionFormOpen)
    assertEquals(before + 1, f.uiState.survey.standaloneSubmissions.size)
    assertNull(f.uiState.selection.selectedEntityId)
    assertEquals(
      f.uiState.survey.standaloneSubmissions.first().id,
      f.uiState.selection.selectedSubmissionId,
    )
    assertNotNull(f.uiState.selectedSubmission)
  }

  @Test
  fun onSurveyActivated_dropsSelectionFormAndSheet() = runTest {
    val f = DataCollectionFixture()
    f.viewModel.launchFormForEntity("00000009-1699-51bb-b7a3-f90a60bedd4d", "form-eudr-baseline")
    f.viewModel.openAvailableFormsSheet()
    f.viewModel.events.test {
      f.viewModel.onSurveyActivated()

      assertNull(f.uiState.selection.selectedEntityId)
      assertNull(f.uiState.selection.selectedSubmissionId)
      assertFalse(f.uiState.isDataCollectionFormOpen)
      assertFalse(f.uiState.openForm.isAvailableFormsSheetOpen)
      assertEquals(
        listOf(DataCollectionEvent.EntityBottomSheetExpanded(false)),
        takeReceivedItems(),
      )
    }
  }

  @Test
  fun reset_keepsCustomFormDef() {
    val f = DataCollectionFixture()
    val formDef =
      XFormsXmlSerializer.deserializeFormDef(WorkbenchExampleForm.ALL_FIELD_TYPES.xformsXml)
    f.viewModel.updateCustomFormDef(formDef, isPreset = true)
    f.viewModel.launchFormForEntity("00000009-1699-51bb-b7a3-f90a60bedd4d", "form-eudr-baseline")
    f.sharing.openEntityQrCode("00000009-1699-51bb-b7a3-f90a60bedd4d")
    f.viewModel.reset()
    f.sharing.reset()
    assertFalse(f.uiState.isDataCollectionFormOpen)
    assertNull(f.sharingUiState.activeQrCodeEntityId)
    assertNull(f.uiState.selection.selectedEntityId)
    assertEquals(formDef, f.uiState.openForm.customFormDef)
  }

  @Test
  fun updateCustomFormDef_relaunchesOpenForm_keepingPickedFeature() {
    val f = DataCollectionFixture()
    f.viewModel.launchFormFromFab("form-eudr-baseline")
    f.viewModel.selectEntityRefForActiveForm("00000008-15d0-51f2-84eb-a72dfea5a747")
    val before = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)

    f.viewModel.updateCustomFormDef(null, isPreset = false)

    val after = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)
    assertTrue(before !== after)
    assertNull(f.uiState.openForm.customFormDef)
    assertEquals(
      "00000008-15d0-51f2-84eb-a72dfea5a747",
      f.uiState.openForm.activeDataCollectionEntityId,
    )
    assertTrue(f.uiState.isCurrentFormStepEntityRef)

    // While the workbench XML is invalid the open form is left alone.
    f.viewModel.updateCustomFormDef(null, isPreset = false, relaunchOpenForm = false)
    assertTrue(after === f.uiState.openForm.activeFormRunnerViewModel)
  }

  @Test
  fun webFormFocusAndFraming_carryFreshTokens() {
    val f = DataCollectionFixture()
    f.viewModel.focusWebFormQuestion("/data/a")
    val first = assertNotNull(f.uiState.webMap.webFormFocusRequest)
    f.viewModel.focusWebFormQuestion("/data/a")
    val second = assertNotNull(f.uiState.webMap.webFormFocusRequest)
    assertEquals("/data/a", second.path)
    assertTrue(second.token > first.token)
    f.viewModel.consumeWebFormFocusRequest()
    assertNull(f.uiState.webMap.webFormFocusRequest)

    val bounds = org.openforis.collectone.map.LngLatBounds(36.0, -1.0, 37.0, 0.0)
    f.viewModel.requestWebMapFraming(bounds, 14.0)
    val framing = assertNotNull(f.uiState.webMap.webMapFramingRequest)
    assertEquals(bounds, framing.bounds)
    assertEquals(14.0, framing.maxZoom)
    f.viewModel.requestWebMapFraming(bounds, 14.0)
    assertTrue(assertNotNull(f.uiState.webMap.webMapFramingRequest).token > framing.token)
  }

  @Test
  fun closingTheForm_stopsWebMapDrawing_andDropsFocusRequest() {
    val f = DataCollectionFixture()
    f.viewModel.launchFormFromFab("form-pest-disease-sighting")
    val controller = assertNotNull(f.uiState.openForm.activeFormRunnerViewModel)
    val geometryField =
      controller.formState.fieldStates.values.firstOrNull { field ->
        field.dataType == DataType.TYPE_GEOPOINT ||
          field.dataType == DataType.TYPE_GEOSHAPE ||
          field.dataType == DataType.TYPE_GEOTRACE
      }
    if (geometryField != null) {
      f.viewModel.webMapDrawing.startDrawing(
        geometryField.canonicalPath,
        kind =
          when (geometryField.dataType) {
            DataType.TYPE_GEOPOINT -> MapDrawingKind.POINT
            DataType.TYPE_GEOTRACE -> MapDrawingKind.LINE
            else -> MapDrawingKind.POLYGON
          },
      )
      assertTrue(f.uiState.isWebMapDrawing)
    }
    f.viewModel.focusWebFormQuestion("/data/x")

    f.viewModel.closeActiveFormRunner()

    assertFalse(f.uiState.isWebMapDrawing)
    assertNull(f.uiState.webMap.webFormFocusRequest)
    assertTrue(f.uiState.webFormGeometries.isEmpty())
  }
}

/** The string answer at [path], or `null` when the Form lacks the question or it is empty. */
private fun FormRunnerViewModel.stringAt(path: String): String? =
  formState.fieldStates[path]?.value?.scalar_value?.string_value
