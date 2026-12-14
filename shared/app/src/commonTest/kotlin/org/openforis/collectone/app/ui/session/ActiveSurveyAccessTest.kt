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
package org.openforis.collectone.app.ui.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.di.AppData
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft

class ActiveSurveyAccessTest {
  @Test
  fun activeSurvey_withNoSurveys_isABlankPlaceholder() {
    // A new store holds no surveys until the first sync or download.
    val access = ActiveSurveyAccess(AppData(), email = "", isSignedIn = false)

    val active = access.activeSurvey

    assertEquals("", active.id)
    assertEquals("", active.title)
  }

  @Test
  fun activeSurvey_whenTheActiveIdIsUnknown_isTheFirstSurvey() {
    val data = AppData(surveys = listOf(survey("a"), survey("b")), activeSurveyId = "gone")

    assertEquals("a", ActiveSurveyAccess(data, OWNER, isSignedIn = true).activeSurvey.id)
  }

  @Test
  fun canCollectData_neverOnceTheSurveyIsClosed() {
    val open = data(survey("s"))
    val closed = data(survey("s", state = SurveyLifecycleState.CLOSED))

    assertTrue(ActiveSurveyAccess(open, OWNER, isSignedIn = true).canCollectData)
    assertFalse(ActiveSurveyAccess(closed, OWNER, isSignedIn = true).canCollectData)
  }

  @Test
  fun canManageSurvey_requiresSigningIn() {
    val data = data(survey("s"))

    assertTrue(ActiveSurveyAccess(data, OWNER, isSignedIn = true).canManageSurvey(false))
    assertFalse(ActiveSurveyAccess(data, OWNER, isSignedIn = false).canManageSurvey(false))
    assertFalse(
      ActiveSurveyAccess(data, "stranger@example.org", isSignedIn = true).canManageSurvey(false)
    )
  }

  @Test
  fun submissionViewer_isAnOrganizerForWhoeverMayManageTheSurvey() {
    val data = data(survey("s"))

    assertTrue(ActiveSurveyAccess(data, OWNER, true).submissionViewer.isOrganizer)
    assertFalse(ActiveSurveyAccess(data, "stranger@example.org", true).submissionViewer.isOrganizer)
  }

  private fun survey(
    id: String,
    state: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
  ) =
    SurveyPreviewItem(
      id = id,
      title = id,
      description = "",
      location = "",
      isDownloaded = true,
      entityCount = 0,
      ownerEmail = OWNER,
      state = state,
    )

  /** [survey] as the active survey, owned by [OWNER] in the Survey editor's sharing settings. */
  private fun data(survey: SurveyPreviewItem) =
    AppData(
      surveys = listOf(survey),
      activeSurveyId = survey.id,
      editorDraft =
        SurveyEditorDraft.blank(surveyId = survey.id)
          .copy(sharing = SharingSettings(ownerEmail = OWNER)),
    )

  private companion object {
    const val OWNER = "owner@example.org"
  }
}
