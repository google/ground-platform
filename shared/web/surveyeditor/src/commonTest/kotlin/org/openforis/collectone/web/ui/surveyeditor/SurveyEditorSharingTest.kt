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
package org.openforis.collectone.web.ui.surveyeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.app.domain.model.editor.SharingPolicy

/** Sharing intents of the Survey editor: collaborators, roles, and the access policy. */
class SurveyEditorSharingTest {

  @Test
  fun removeCollaborator_dropsOnlyThatPerson() {
    val viewModel = surveyEditorViewModel()
    viewModel.inviteCollaborator("first@example.org", CollaboratorRole.VIEWER)
    viewModel.inviteCollaborator("second@example.org", CollaboratorRole.VIEWER)

    viewModel.removeCollaborator("first@example.org")

    val emails = viewModel.ui.sharing.collaborators.map { it.email }
    assertFalse("first@example.org" in emails)
    assertTrue("second@example.org" in emails)
  }

  @Test
  fun removeCollaborator_ofSomeoneNotOnTheSurvey_leavesTheEditorUntouched() {
    val viewModel = surveyEditorViewModel()

    viewModel.removeCollaborator("stranger@example.org")

    assertFalse(viewModel.ui.session.isDirty)
  }

  @Test
  fun setCollaboratorRole_changesOnlyThatPerson() {
    val viewModel = surveyEditorViewModel()
    viewModel.inviteCollaborator("first@example.org", CollaboratorRole.VIEWER)
    viewModel.inviteCollaborator("second@example.org", CollaboratorRole.VIEWER)

    viewModel.setCollaboratorRole("first@example.org", CollaboratorRole.DATA_COLLECTOR)

    val roles = viewModel.ui.sharing.collaborators.associate { it.email to it.role }
    assertEquals(CollaboratorRole.DATA_COLLECTOR, roles["first@example.org"])
    assertEquals(CollaboratorRole.VIEWER, roles["second@example.org"])
  }

  @Test
  fun updateSharing_changesThePolicy_andPersistsImmediately() {
    val draft = SurveyEditorSamples.draft()
    val editorRepo = FakeSurveyEditorRepository(draft)
    val surveyRepo = SurveyRepositoryImpl(InMemoryLocalStore())
    runNow { surveyRepo.setActiveSurveyId("survey-1") }
    val viewModel =
      surveyEditorViewModel(
        draft = draft,
        editorRepository = editorRepo,
        surveyRepository = surveyRepo,
      )
    try {
      viewModel.updateSharing { it.copy(policy = SharingPolicy.ANYONE_WITH_LINK) }

      assertEquals(SharingPolicy.ANYONE_WITH_LINK, viewModel.ui.sharing.policy)
      val persisted = runNow {
        editorRepo.drafts.first { it.sharing.policy == SharingPolicy.ANYONE_WITH_LINK }
      }
      assertEquals(SharingPolicy.ANYONE_WITH_LINK, persisted.sharing.policy)
      assertFalse(viewModel.ui.hasUnpublishedChanges)
    } finally {
      viewModel.dispose()
    }
  }

  @Test
  fun inviteCollaborator_returnsNoError_addsThemAsPending_andPersistsImmediately() {
    val draft = SurveyEditorSamples.draft()
    val editorRepo = FakeSurveyEditorRepository(draft)
    val surveyRepo = SurveyRepositoryImpl(InMemoryLocalStore())
    runNow { surveyRepo.setActiveSurveyId("survey-1") }
    val viewModel =
      surveyEditorViewModel(
        draft = draft,
        editorRepository = editorRepo,
        surveyRepository = surveyRepo,
      )
    try {
      val error = viewModel.inviteCollaborator("new@example.org", CollaboratorRole.DATA_COLLECTOR)

      assertNull(error)
      val invited = viewModel.ui.sharing.collaborators.single { it.email == "new@example.org" }
      assertEquals(CollaboratorRole.DATA_COLLECTOR, invited.role)
      val persisted = runNow {
        editorRepo.drafts.first { d ->
          d.sharing.collaborators.any { it.email == "new@example.org" }
        }
      }
      assertTrue(persisted.sharing.collaborators.any { it.email == "new@example.org" })
      assertFalse(viewModel.ui.hasUnpublishedChanges)
    } finally {
      viewModel.dispose()
    }
  }

  @Test
  fun leavingAnOrganization_turnsOrganizationAccessIntoRestricted_withANotice() {
    val viewModel = surveyEditorViewModel()
    viewModel.updateSharing { it.copy(policy = SharingPolicy.ORGANIZATION) }

    viewModel.setOrganization(null)

    assertEquals(SharingPolicy.RESTRICTED, viewModel.ui.sharing.policy)
    assertNotNull(viewModel.ui.session.organizationNotice)
  }
}
