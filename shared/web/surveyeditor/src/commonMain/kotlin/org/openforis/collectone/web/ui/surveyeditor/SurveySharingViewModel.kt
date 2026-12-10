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

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyAccess
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.withCollaboratorRole
import org.openforis.collectone.app.domain.model.editor.withoutCollaborator
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.domain.usecase.InviteCollaboratorUseCase
import org.openforis.collectone.web.ui.text.messageRes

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
  private val surveyEditorRepository: SurveyEditorRepository? = null,
  private val inviteCollaboratorUseCase: InviteCollaboratorUseCase = InviteCollaboratorUseCase(),
  private val coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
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

  override fun updateSharing(transform: (SharingSettings) -> SharingSettings) {
    if (draftEditing.isReadOnly) return
    val current = draftEditing.draft
    val updatedSharing = transform(current.sharing)
    if (updatedSharing == current.sharing) return
    draftEditing.update { session ->
      val baseDraft = session.draft ?: current
      val baseOpened = session.opened ?: current
      session.copy(
        surveyId = session.surveyId ?: draftEditing.surveyId,
        draft = baseDraft.copy(sharing = updatedSharing),
        opened = baseOpened.copy(sharing = updatedSharing),
      )
    }
    val surveyId = draftEditing.surveyId
    if (surveyId.isNotBlank() && surveyEditorRepository != null) {
      coroutineScope.launch { surveyEditorRepository.saveSharing(surveyId, updatedSharing) }
    }
  }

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

  override fun setCollaboratorRole(email: String, role: CollaboratorRole) = updateSharing {
    it.withCollaboratorRole(email, role)
  }

  override fun removeCollaborator(email: String) = updateSharing { it.withoutCollaborator(email) }

  /** Cancels this ViewModel's coroutine scope when used outside a ViewModelStore. */
  fun close() = coroutineScope.cancel()
}
