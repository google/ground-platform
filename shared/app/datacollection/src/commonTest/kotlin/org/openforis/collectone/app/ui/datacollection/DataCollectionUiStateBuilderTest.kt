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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationMember
import org.openforis.collectone.app.domain.model.OrganizationRole
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.editor.SurveyAccess
import org.openforis.collectone.app.domain.repository.SelectionState

/** The pure functions behind [DataCollectionViewModel]'s screen state and form launches. */
class DataCollectionUiStateBuilderTest {
  private val owner = "owner@example.com"
  private val stranger = "stranger@example.com"

  private fun survey(
    id: String = "survey-1",
    state: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
    policy: SharingPolicy = SharingPolicy.RESTRICTED,
    organizationId: String? = null,
  ) =
    SurveyPreviewItem(
      id = id,
      title = "Survey $id",
      description = "",
      location = "",
      isDownloaded = true,
      entityCount = 0,
      ownerEmail = owner,
      organizationId = organizationId,
      state = state,
      sharingPolicy = policy,
    )

  // --- canCollectData ---

  @Test
  fun canCollectData_isFalseWithoutAnActiveSurvey() {
    assertFalse(SurveyAccess.canCollectData(null, owner, emptyList()))
  }

  @Test
  fun canCollectData_isFalseInClosedAndArchivedSurveys_evenForTheOwner() {
    assertFalse(
      SurveyAccess.canCollectData(survey(state = SurveyLifecycleState.CLOSED), owner, emptyList())
    )
    assertFalse(
      SurveyAccess.canCollectData(survey(state = SurveyLifecycleState.ARCHIVED), owner, emptyList())
    )
  }

  @Test
  fun canCollectData_whileNobodyIsSignedIn_allowsAnyOpenSurvey() {
    assertTrue(SurveyAccess.canCollectData(survey(), email = "", organizations = emptyList()))
  }

  @Test
  fun canCollectData_followsTheSurveysSharing() {
    assertTrue(SurveyAccess.canCollectData(survey(), owner, emptyList()))
    assertFalse(SurveyAccess.canCollectData(survey(), stranger, emptyList()))
  }

  @Test
  fun canCollectData_letsPlatformAdminsCollectInRestrictedSurveys() {
    val platform =
      Organization(
        id = Organization.ALL_USERS_ID,
        name = "All users",
        members = listOf(OrganizationMember(stranger, role = OrganizationRole.MANAGER)),
      )
    val plainMember =
      platform.copy(members = listOf(OrganizationMember(stranger, role = OrganizationRole.MEMBER)))

    assertTrue(SurveyAccess.canCollectData(survey(), stranger, listOf(platform)))
    assertFalse(SurveyAccess.canCollectData(survey(), stranger, listOf(plainMember)))
  }

  // --- buildDataCollectionUiState ---

  @Test
  fun uiState_promptsForConsentOnlyWhileALaunchIsPending() {
    val data = DataCollectionData(surveys = listOf(survey()), activeSurveyId = "survey-1")
    fun build(session: DataCollectionSession) =
      buildDataCollectionUiState(data, session, SelectionState())

    assertNull(build(DataCollectionSession()).survey.pendingCollectorConsent)
    val prompt =
      build(DataCollectionSession(pendingConsentLaunch = PendingFormLaunch.ForEntity("e", "f")))
        .survey
        .pendingCollectorConsent
    assertEquals("survey-1", prompt?.surveyId)
    assertEquals("Survey survey-1", prompt?.surveyTitle)
  }

  @Test
  fun uiState_fallsBackToTheFirstSurvey_whenTheActiveIdIsUnknown() {
    val data = DataCollectionData(surveys = listOf(survey("a"), survey("b")), activeSurveyId = "x")

    val ui = buildDataCollectionUiState(data, DataCollectionSession(), SelectionState())
    val sharing =
      buildRecordSharingUiState(
        data.content.entities,
        RecordSharingSession(),
        canSharePdfFiles = true,
      )

    assertEquals("x", ui.survey.activeSurveyId)
    assertEquals("Survey a", ui.survey.activeSurveyTitle)
    assertTrue(sharing.canSharePdfFiles)
  }
}
