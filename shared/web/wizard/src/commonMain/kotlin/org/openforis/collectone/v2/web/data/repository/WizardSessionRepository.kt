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
package org.openforis.collectone.v2.web.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.withForm
import org.openforis.collectone.v2.app.domain.model.editor.withOrganization
import org.openforis.collectone.v2.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEdit
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorMutation
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.usecase.EvaluateWizardImpactReadinessUseCase
import org.openforis.collectone.v2.web.ui.wizard.CreateSurveyWizardSession
import org.openforis.collectone.v2.web.ui.wizard.CreateSurveyWizardUiState
import org.openforis.collectone.v2.web.ui.wizard.buildCreateSurveyWizardUiState

/**
 * Session-scoped state of the Survey Creation Wizard shared by its per-step ViewModels: the
 * wizard's own session (what the working draft can't record) and its derived screen state. The
 * working draft itself lives in [draftEditing].
 */
internal class WizardSessionRepository(
  val scope: CoroutineScope,
  private val surveyRepository: SurveyRepository,
  organizationRepository: OrganizationRepository,
  authRepository: AuthRepository,
  libraryRepository: LibraryRepository,
  val draftEditing: SurveyDraftEditingRepository,
  private val resolveLibraryUseCase: ResolveLibraryUseCase,
  private val evaluateImpactReadiness: EvaluateWizardImpactReadinessUseCase,
) {
  private val mutableSession = MutableStateFlow(CreateSurveyWizardSession())

  /** The session state, which only [update] replaces. */
  val session: StateFlow<CreateSurveyWizardSession> = mutableSession.asStateFlow()

  /** Applies the default organization once organizations load; cancelled when one is chosen. */
  private var defaultOrganizationJob: Job? = null

  /** Stops waiting to apply the default organization. */
  fun cancelDefaultOrganizationJob() {
    defaultOrganizationJob?.cancel()
  }

  /** Remembers [job], which applies the default organization, so that a choice can cancel it. */
  fun trackDefaultOrganizationJob(job: Job) {
    defaultOrganizationJob = job
  }

  /** Replaces the session state with [transform] of it. */
  fun update(transform: (CreateSurveyWizardSession) -> CreateSurveyWizardSession) =
    mutableSession.update(transform)

  val organizations: StateFlow<List<Organization>> =
    organizationRepository
      .observeOrganizations()
      .stateIn(scope, SharingStarted.Eagerly, emptyList())

  val signedInUserEmail: StateFlow<String> =
    authRepository
      .observeSession()
      .map { it.profile.email }
      .stateIn(scope, SharingStarted.Eagerly, "")

  val draft: SurveyEditorDraft
    get() = draftEditing.draft

  fun editDraft(transform: (SurveyEditorDraft) -> SurveyEditorDraft) {
    draftEditing.edit { before -> before.copy(draft = transform(before.draft)) }
  }

  fun editDraftWithSection(transform: (SurveyDraftEdit) -> SurveyDraftEdit) =
    draftEditing.edit(transform)

  fun replaceWorkingDraft(
    transform: (SurveyEditorDraft) -> SurveyEditorDraft,
    section: SurveyEditorSection? = null,
  ) = draftEditing.replaceDraft(transform, section)

  fun selectSection(section: SurveyEditorSection) {
    draftEditing.update { it.copy(section = section) }
  }

  fun updateForm(formKey: String, transform: (EditorForm) -> EditorForm) {
    val before = draftEditing.draft
    editDraft { it.withForm(formKey, transform) }
    val after = draftEditing.draft
    val mutation = SurveyEditorMutation.between(before, after, formKey) ?: return
    draftEditing.update { s ->
      val current = s.forms[formKey] ?: return@update s
      s.copy(
        forms = s.forms + (formKey to current.copy(undoRedo = current.undoRedo.record(mutation)))
      )
    }
  }

  /**
   * Sets the working survey's organization to [organizationId] ([known] when the editor's list may
   * not have it yet), moving its survey area along if it was the previous organization's default.
   */
  fun applyOrganization(organizationId: String?, known: Organization? = null) {
    val orgs = organizations.value
    val previousOrgId = draft.details.organizationId
    val previousOrg = previousOrgId?.let { id -> orgs.firstOrNull { it.id == id } }
    editDraftWithSection { before ->
      val updated = before.draft.withOrganization(organizationId)
      val fellBack = updated.sharing.policy != before.draft.sharing.policy
      val nextNotice =
        if (fellBack) SurveyDraftNotice.AccessRestrictedWithoutOrganization else before.notice
      before.copy(draft = updated, notice = nextNotice)
    }
    val org =
      known?.takeIf { it.id == organizationId }
        ?: organizationId?.let { id -> orgs.firstOrNull { it.id == id } }
    val currentArea = draft.details.surveyArea
    if (WizardDraftEdits.followsOrganizationArea(currentArea, previousOrg)) {
      editDraft { it.copy(details = it.details.copy(surveyArea = org?.defaultSurveyArea())) }
    }
    if (org != null) {
      editDraft {
        it.copy(sharing = WizardDraftEdits.organizationSharing(it.sharing, org.organizationType))
      }
    }
  }

  private val draftInputs =
    combine(
      draftEditing.activeSurvey,
      draftEditing.session.distinctUntilChanged { a, b ->
        a.draft == b.draft && a.surveyId == b.surveyId
      },
      signedInUserEmail,
    ) { active, editing, email ->
      editing.draft(active) to email
    }

  private val catalogInputs =
    combine(
      surveyRepository.observeSurveys(),
      organizations,
      libraryRepository.observeLibraries(),
    ) { surveys, orgs, libraries ->
      CatalogInputs(surveys, orgs, libraries)
    }

  val uiState: StateFlow<CreateSurveyWizardUiState> =
    combine(session, draftInputs, catalogInputs) { s, (currentDraft, email), catalog ->
        buildCreateSurveyWizardUiState(
          s = s,
          draft = currentDraft,
          signedInUserEmail = email,
          surveys = catalog.surveys,
          organizations = catalog.organizations,
          libraries = catalog.libraries,
          resolveLibraryUseCase = resolveLibraryUseCase,
          evaluateImpactReadiness = evaluateImpactReadiness,
        )
      }
      .stateIn(scope, SharingStarted.Eagerly, CreateSurveyWizardUiState())

  private class CatalogInputs(
    val surveys: List<SurveyPreviewItem>,
    val organizations: List<Organization>,
    val libraries: Map<String, OrganizationLibrary>,
  )
}
