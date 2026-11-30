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
package org.openforis.collectone.v2.web.ui.surveyeditor

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.v2.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.v2.app.domain.model.editor.SharingSettings
import org.openforis.collectone.v2.app.domain.model.editor.SurveyAccess
import org.openforis.collectone.v2.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.withCollaboratorRole
import org.openforis.collectone.v2.app.domain.model.editor.withoutCollaborator
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.usecase.InviteCollaboratorUseCase
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames
import org.openforis.collectone.v2.web.ui.text.messageRes

/** Screen state of the Survey editor's Sharing pane (access policy, collaborators, invites). */
data class SurveySharingUiState(
  val surveyId: String = "",
  val draft: SurveyEditorDraft = SurveyEditorDraft.blank(surveyId = ""),
  val organizations: List<Organization> = emptyList(),
  val signedInUserEmail: String = "",
  val lifecycleState: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
) {
  val details: SurveyDetails
    get() = draft.details

  val sharing: SharingSettings
    get() = draft.sharing

  val organization: Organization?
    get() = details.organizationId?.let { id -> organizations.firstOrNull { it.id == id } }

  val isReadOnly: Boolean
    get() =
      lifecycleState == SurveyLifecycleState.CLOSED ||
        lifecycleState == SurveyLifecycleState.ARCHIVED

  val sharingIssues: List<DomainMessage>
    get() = SurveyAccess.issues(sharing, details.organizationId)

  fun organization(organizationId: String?): Organization? = organizationId?.let { id ->
    organizations.firstOrNull { it.id == id }
  }
}

/**
 * ViewModel for the Survey editor's Sharing pane: access policy, collaborators, and invites over
 * [draftEditing].
 */
class SurveySharingViewModel(
  private val draftEditing: SurveyDraftEditingRepository,
  organizationRepository: OrganizationRepository,
  authRepository: AuthRepository,
  private val inviteCollaboratorUseCase: InviteCollaboratorUseCase = InviteCollaboratorUseCase(),
  coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), SharingActions {

  val uiState: StateFlow<SurveySharingUiState> =
    combine(
        draftEditing.activeSurvey,
        draftEditing.session.distinctUntilChanged { old, new ->
          old.copy(forms = new.forms) == new
        },
        organizationRepository.observeOrganizations(),
        authRepository.observeSession(),
      ) { active, editing, orgs, auth ->
        SurveySharingUiState(
          surveyId = active.surveyId,
          draft = editing.draft(active),
          organizations = orgs,
          signedInUserEmail = auth.profile.email,
          lifecycleState = active.survey?.state ?: SurveyLifecycleState.PUBLISHED,
        )
      }
      .stateIn(coroutineScope, SharingStarted.Eagerly, SurveySharingUiState())

  override fun updateSharing(transform: (SharingSettings) -> SharingSettings) =
    draftEditing.editWith(EditorDefaultNames.ENGLISH) { sharing = transform(sharing) }

  override fun inviteCollaborator(email: String, role: CollaboratorRole): StringResource? {
    if (draftEditing.isReadOnly) return null
    return when (
      val outcome = inviteCollaboratorUseCase.invite(draftEditing.draft.sharing, email, role)
    ) {
      is InviteCollaboratorUseCase.Outcome.Rejected -> outcome.reason.messageRes
      is InviteCollaboratorUseCase.Outcome.Updated -> {
        updateSharing { outcome.sharing }
        null
      }
    }
  }

  override fun resetInviteLink(email: String) = updateSharing {
    inviteCollaboratorUseCase.resetInviteLink(it, email)
  }

  override fun acceptInvite(
    email: String,
    displayName: String,
    photoUrl: String?,
    cachedOn: String,
  ): StringResource? {
    if (draftEditing.isReadOnly) return null
    return when (
      val outcome =
        inviteCollaboratorUseCase.acceptInvite(
          draftEditing.draft.sharing,
          email,
          displayName,
          photoUrl,
          cachedOn,
        )
    ) {
      is InviteCollaboratorUseCase.Outcome.Rejected -> outcome.reason.messageRes
      is InviteCollaboratorUseCase.Outcome.Updated -> {
        updateSharing { outcome.sharing }
        null
      }
    }
  }

  override fun setCollaboratorRole(email: String, role: CollaboratorRole) = updateSharing {
    it.withCollaboratorRole(email, role)
  }

  override fun removeCollaborator(email: String) = updateSharing { it.withoutCollaborator(email) }
}
