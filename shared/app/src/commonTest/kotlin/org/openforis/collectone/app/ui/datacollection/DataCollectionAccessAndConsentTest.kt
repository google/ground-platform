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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.app.domain.model.editor.SharingPolicy

class DataCollectionAccessAndConsentTest {
  @Test
  fun publicDataSurvey_requiresConsentOncePerSurvey_beforeLaunchingForm() {
    val f = DataCollectionFixture()
    // Seeded "00000036-1a1c-5c51-997f-28b67d813aa3" is PUBLIC with PeerDataVisibility.ALL (Public
    // data).
    runNow { f.surveyRepository.setActiveSurveyId("00000036-1a1c-5c51-997f-28b67d813aa3") }
    f.viewModel.onSurveyActivated()
    assertTrue(f.uiState.survey.isActiveSurveyPublicData)
    assertFalse(f.uiState.survey.isActiveSurveyPrivateSubmissions)

    val formId = f.uiState.survey.forms.first().id
    f.viewModel.launchFormFromFab(formId)

    // Form does not open yet; informed consent prompt is presented.
    assertFalse(f.uiState.isDataCollectionFormOpen)
    val prompt = assertNotNull(f.uiState.survey.pendingCollectorConsent)
    assertEquals("00000036-1a1c-5c51-997f-28b67d813aa3", prompt.surveyId)
    assertTrue(prompt.isPublicData)

    // Dismissing cancels the launch without opening the form.
    f.viewModel.dismissCollectorConsent()
    assertNull(f.uiState.survey.pendingCollectorConsent)
    assertFalse(f.uiState.isDataCollectionFormOpen)

    // Launching again and accepting opens the form and remembers consent for this survey.
    f.viewModel.launchFormFromFab(formId)
    assertNotNull(f.uiState.survey.pendingCollectorConsent)
    f.viewModel.acceptCollectorConsent()
    assertNull(f.uiState.survey.pendingCollectorConsent)
    assertTrue(f.uiState.isDataCollectionFormOpen)

    // Subsequent launches in the same survey open immediately without re-prompting.
    f.viewModel.closeActiveFormRunner()
    f.viewModel.launchFormFromFab(formId)
    assertNull(f.uiState.survey.pendingCollectorConsent)
    assertTrue(f.uiState.isDataCollectionFormOpen)
  }

  @Test
  fun privateSubmissionsSurvey_opensFormDirectlyWithoutConsentPrompt() {
    val f = DataCollectionFixture()
    // Seeded "00000031-ffc6-5c8e-934c-d14ec07533ad" is ANYONE_WITH_LINK + OWN_ONLY (Private
    // submissions).
    runNow { f.surveyRepository.setActiveSurveyId("00000031-ffc6-5c8e-934c-d14ec07533ad") }
    f.viewModel.onSurveyActivated()
    assertFalse(f.uiState.survey.isActiveSurveyPublicData)
    assertTrue(f.uiState.survey.isActiveSurveyPrivateSubmissions)

    val formId = f.uiState.survey.forms.first().id
    f.viewModel.launchFormFromFab(formId)
    assertNull(f.uiState.survey.pendingCollectorConsent)
    assertTrue(f.uiState.isDataCollectionFormOpen)
  }

  @Test
  fun customOrganizerConsent_promptsEvenWhenSubmissionsArePrivate() {
    val f = DataCollectionFixture()
    val surveyId = f.uiState.survey.activeSurveyId
    runNow {
      f.surveyRepository.updateSurvey(surveyId) {
        it.copy(
          sharingPolicy = SharingPolicy.RESTRICTED,
          peerDataVisibility = PeerDataVisibility.OWN_ONLY,
          collectorConsentRequired = true,
          collectorConsentText = "Custom FPIC community agreement.",
        )
      }
    }

    val entity = f.uiState.survey.entities.first { it.id == "00000009-1699-51bb-b7a3-f90a60bedd4d" }
    f.viewModel.launchFormForEntity(entity.id, "form-eudr-baseline")
    assertFalse(f.uiState.isDataCollectionFormOpen)
    val prompt = assertNotNull(f.uiState.survey.pendingCollectorConsent)
    assertFalse(prompt.isPublicData)
    assertEquals("Custom FPIC community agreement.", prompt.customConsentText)

    f.viewModel.acceptCollectorConsent()
    assertNull(f.uiState.survey.pendingCollectorConsent)
    assertTrue(f.uiState.isDataCollectionFormOpen)
    assertEquals(entity.id, f.uiState.openForm.activeDataCollectionEntityId)
  }

  @Test
  fun viewerRole_disablesDataCollection_andPreventsFormLaunch() {
    val f = DataCollectionFixture()
    f.authClient.signInAs(displayName = "Viewer", email = "viewer@example.org")
    val surveyId = f.uiState.survey.activeSurveyId
    runNow {
      f.surveyRepository.updateSurvey(surveyId) {
        it.copy(
          ownerEmail = "other_owner@example.org",
          sharingPolicy = SharingPolicy.PUBLIC,
          defaultRole = CollaboratorRole.VIEWER,
        )
      }
    }
    f.viewModel.onSurveyActivated()

    val form = f.uiState.survey.forms.first()
    val entity = f.uiState.survey.entities.first()
    assertFalse(f.uiState.survey.canCollectData)
    assertFalse(f.uiState.isFormButtonEnabled(entity, form))

    f.viewModel.openAvailableFormsSheet()
    assertFalse(f.uiState.openForm.isAvailableFormsSheetOpen)

    f.viewModel.launchFormFromFab(form.id)
    assertFalse(f.uiState.isDataCollectionFormOpen)

    f.viewModel.launchFormForEntity(entity.id, form.id)
    assertFalse(f.uiState.isDataCollectionFormOpen)
  }
}
