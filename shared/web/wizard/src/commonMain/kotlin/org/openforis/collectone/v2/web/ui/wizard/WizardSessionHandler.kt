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
package org.openforis.collectone.v2.web.ui.wizard

import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.error.DomainError
import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.QuotaCheckResult
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.OutboxSyncRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.v2.app.domain.validation.EditorIssue
import org.openforis.collectone.v2.app.ui.text.ErrorMessages
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.v2.web.domain.usecase.CheckWizardSurveyQuotaUseCase
import org.openforis.collectone.v2.web.domain.usecase.FindUnfinishedWizardSurveyUseCase
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_save_failed
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorSection
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModel

/**
 * The wizard as a whole: starting it (on a fresh survey or an unfinished one), moving between
 * steps, and finishing or cancelling it.
 */
internal class WizardSessionHandler(
  private val core: CreateSurveyWizardStore,
  private val overviewHandler: WizardOverviewHandler,
  private val seederHandler: WizardDraftSeeder,
  private val sharingHandler: WizardSharingStepHandler,
  private val surveyRepository: SurveyRepository,
  private val surveyEditorRepository: SurveyEditorRepository,
  private val organizationRepository: OrganizationRepository,
  private val authRepository: AuthRepository,
  private val createSurveyUseCase: CreateSurveyUseCase,
  private val surveyEditor: SurveyEditorViewModel,
  private val findUnfinishedWizardSurvey: FindUnfinishedWizardSurveyUseCase,
  private val checkWizardSurveyQuota: CheckWizardSurveyQuotaUseCase,
  private val outboxSyncRepository: OutboxSyncRepository?,
) : WizardSessionActions {
  private var defaultOrganizationJob
    get() = overviewHandler.defaultOrganizationJob
    set(value) {
      overviewHandler.defaultOrganizationJob = value
    }

  private val session
    get() = core.session

  private val uiState
    get() = core.uiState

  private val viewModelScope
    get() = core.scope

  private fun applyOrganization(organizationId: String?, known: Organization? = null) =
    overviewHandler.applyOrganization(organizationId, known)

  private fun applyOverviewStartMethodIfNeeded() = seederHandler.applyOverviewStartMethodIfNeeded()

  private fun ensurePrimaryLayerAndForm() = seederHandler.ensurePrimaryLayerAndForm()

  private fun maybeApplyCareDefaultsOnSharingStep() =
    sharingHandler.maybeApplyCareDefaultsOnSharingStep()

  private val _events =
    MutableSharedFlow<CreateSurveyWizardEvent>(
      extraBufferCapacity = 16,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  val events: Flow<CreateSurveyWizardEvent> = _events.asSharedFlow()

  override fun startWizard(defaultOrganizationId: String?) {
    viewModelScope.launch {
      val previousActiveId = surveyRepository.getActiveSurveyId()
      val existingSurveys = surveyRepository.getSurveys()
      val auth = authRepository.observeSession().first()
      val ownerEmail = auth.profile.email

      val currentSession = session.value
      val currentWorkingId = currentSession.workingSurveyId
      var discardedId = currentWorkingId
      if (currentWorkingId.isNotBlank() && existingSurveys.any { it.id == currentWorkingId }) {
        // Only what the organizer entered counts: a fresh session fills in the organization, its
        // survey area, and sharing by itself (possibly once organizations load, which leaves a
        // working copy behind), and that alone is no draft worth asking about.
        val editorDraft =
          surveyEditor.uiState.value.takeIf { it.surveyId == currentWorkingId }?.draft
        val hasInMemoryEdits =
          currentSession.title.isNotBlank() ||
            currentSession.step != CreateSurveyWizardStep.OVERVIEW ||
            currentSession.startMethod != WizardStartMethod.FROM_SCRATCH ||
            currentSession.importedXForms != null ||
            editorDraft?.let(WizardDraftEdits::hasOrganizerInput) == true ||
            surveyEditorRepository
              .getWorkingCopyDraft(currentWorkingId)
              ?.let(WizardDraftEdits::hasOrganizerInput) == true
        if (hasInMemoryEdits) {
          if (surveyRepository.getActiveSurveyId() != currentWorkingId) {
            surveyRepository.setActiveSurveyId(currentWorkingId)
          }
          surveyEditor.continueWorkingCopy()
          core.update {
            it.copy(
              isPromptingUnsavedDraft = true,
              pendingOrganizationId = defaultOrganizationId,
            )
          }
          return@launch
        } else {
          // Clean up the untouched blank survey before creating a fresh one.
          surveyEditor.discardChanges()
          surveyEditorRepository.discardWorkingCopy(currentWorkingId)
          surveyRepository.deleteSurvey(currentWorkingId)
        }
      } else {
        val unfinished = findUnfinishedWizardSurvey(existingSurveys, ownerEmail)
        if (unfinished != null) {
          val unfinishedId = unfinished.survey.id
          if (!WizardDraftEdits.hasOrganizerInput(unfinished.workingCopy)) {
            // Left before entering anything: start over rather than ask about an empty draft.
            surveyEditorRepository.discardWorkingCopy(unfinishedId)
            surveyRepository.deleteSurvey(unfinishedId)
            discardedId = unfinishedId
          } else {
            surveyRepository.setActiveSurveyId(unfinishedId)
            // Open the working copy right away (over the saved draft it started from) so the
            // wizard shows it, not the previously active survey, while the store catches up.
            surveyEditor.openSurveyDraft(
              unfinishedId,
              unfinished.workingCopy,
              opened = unfinished.saved,
            )
            core.update {
              resumedWizardSession(
                workingSurveyId = unfinishedId,
                workingCopy = unfinished.workingCopy,
                previousActiveSurveyId = previousActiveId.takeIf { it != unfinishedId }.orEmpty(),
                copySourceSurveyId = existingSurveys.firstOrNull { it.id != unfinishedId }?.id,
                pendingOrganizationId = defaultOrganizationId,
              )
            }
            return@launch
          }
        }
      }

      createFreshWizardSession(
        defaultOrganizationId = defaultOrganizationId,
        previousActiveId = previousActiveId.takeIf { it != discardedId }.orEmpty(),
      )
    }
  }

  override fun continueUnsavedDraft() {
    surveyEditor.continueWorkingCopy()
    core.update { it.copy(isPromptingUnsavedDraft = false, pendingOrganizationId = null) }
  }

  override fun discardUnsavedDraft() {
    viewModelScope.launch {
      val currentSession = session.value
      val workingId = currentSession.workingSurveyId
      val previousId = currentSession.previousActiveSurveyId
      val pendingOrgId = currentSession.pendingOrganizationId
      surveyEditor.discardChanges()
      if (workingId.isNotBlank()) {
        surveyEditorRepository.discardWorkingCopy(workingId)
        surveyRepository.deleteSurvey(workingId)
      }
      createFreshWizardSession(
        defaultOrganizationId = pendingOrgId,
        previousActiveId = previousId,
      )
    }
  }

  /**
   * Creates a blank draft survey in [defaultOrganizationId] (or the user's first organization),
   * opens it immediately in [surveyEditor] so subsequent step edits apply without waiting on store
   * emissions, and records [previousActiveId] so canceling restores the prior active survey.
   */
  private suspend fun createFreshWizardSession(
    defaultOrganizationId: String?,
    previousActiveId: String,
  ) {
    val existingSurveys = surveyRepository.getSurveys()
    val organizations = organizationRepository.observeOrganizations().first()
    val auth = authRepository.observeSession().first()
    val ownerEmail = auth.profile.email
    val ownerName = auth.profile.displayName.ifBlank { ownerEmail }

    val org = defaultOrganization(defaultOrganizationId, organizations, ownerEmail)

    val newSurvey =
      createSurveyUseCase.newSurvey(
        title = "",
        existingSurveys = existingSurveys,
        organization = org,
        ownerEmail = ownerEmail,
      )
    val initialDraft =
      createSurveyUseCase(
        survey = newSurvey,
        ownerName = ownerName,
        purposeIds = emptyList(),
        programIds = emptyList(),
      ) { createdDraft ->
        WizardDraftEdits.initialDraft(createdDraft, org)
      }
    // Open the draft right away so later data emissions can't race with the wizard's first edits.
    surveyEditor.openSurveyDraft(newSurvey.id, initialDraft)
    core.update {
      CreateSurveyWizardSession(
        step = CreateSurveyWizardStep.OVERVIEW,
        workingSurveyId = newSurvey.id,
        previousActiveSurveyId = previousActiveId,
        copySourceSurveyId = existingSurveys.firstOrNull()?.id,
      )
    }
    if (org == null) applyDefaultOrganizationWhenLoaded(newSurvey.id, defaultOrganizationId)
  }

  /**
   * The organization a new survey starts in: [defaultOrganizationId] (the one being browsed) if it
   * is a real organization, else the first one [ownerEmail] is a member of.
   */
  private fun defaultOrganization(
    defaultOrganizationId: String?,
    organizations: List<Organization>,
    ownerEmail: String,
  ): Organization? =
    defaultOrganizationId
      ?.takeIf { it.isNotBlank() && it != Organization.ALL_USERS_ID }
      ?.let { id -> organizations.firstOrNull { it.id == id && !it.isSynthetic } }
      ?: organizations.firstOrNull { !it.isSynthetic && it.isMember(ownerEmail) }

  /**
   * Right after sign-in or a page load, organizations (or the signed-in profile) may not have
   * loaded yet when the wizard starts. Once they do, selects the default organization for survey
   * [surveyId], with its survey area and sharing defaults, unless the organizer has already chosen
   * one or moved on to another survey.
   */
  private fun applyDefaultOrganizationWhenLoaded(surveyId: String, defaultOrganizationId: String?) {
    defaultOrganizationJob?.cancel()
    defaultOrganizationJob = viewModelScope.launch {
      val org =
        combine(
            organizationRepository.observeOrganizations(),
            authRepository.observeSession(),
          ) { organizations, auth ->
            defaultOrganization(defaultOrganizationId, organizations, auth.profile.email)
          }
          .filterNotNull()
          .first()
      val current = session.value
      if (
        current.workingSurveyId == surveyId &&
          !current.isOrganizationChosen &&
          surveyEditor.uiState.value.surveyId == surveyId &&
          surveyEditor.uiState.value.draft.details.organizationId == null
      ) {
        applyOrganization(org.id, org)
      }
    }
  }

  override fun selectStep(step: CreateSurveyWizardStep) {
    val current = session.value.step
    if (step == current) return
    if (step.ordinal > current.ordinal && !uiState.value.canProceedFromCurrentStep) {
      flagCurrentStepValidationErrors(current)
      return
    }
    transitionToStep(step)
  }

  override fun nextStep() {
    val current = session.value.step
    if (!uiState.value.canProceedFromCurrentStep) {
      flagCurrentStepValidationErrors(current)
      return
    }
    val nextIndex = current.ordinal + 1
    val next = CreateSurveyWizardStep.entries.getOrNull(nextIndex) ?: return
    transitionToStep(next)
  }

  /**
   * Reveals inline validation messages for [current] and increments
   * [CreateSurveyWizardSession.validationAttemptCount] so the step UI can re-trigger focus or shake
   * feedback on repeated blocked Next attempts.
   */
  private fun flagCurrentStepValidationErrors(current: CreateSurveyWizardStep) {
    when (current) {
      CreateSurveyWizardStep.OVERVIEW ->
        core.update {
          it.copy(
            showOverviewValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      CreateSurveyWizardStep.MODE_AND_PURPOSE ->
        core.update {
          it.copy(
            showPurposeValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      CreateSurveyWizardStep.SURVEY_AREA ->
        core.update {
          it.copy(
            showSurveyAreaValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      CreateSurveyWizardStep.FORM_QUESTIONS -> {
        selectFirstFormVariantIssueQuestion()
        core.update {
          it.copy(
            showFormQuestionsValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      }
      else -> {}
    }
  }

  /**
   * Selects the first Form and question with a Form variant compatibility issue (`Web` or `Google
   * Earth`) so the organizer immediately sees the offending question when Step 5 or survey saving
   * is blocked.
   */
  private fun selectFirstFormVariantIssueQuestion() {
    val editorUi = surveyEditor.uiState.value
    for (formEntry in editorUi.forms) {
      val issue = editorUi.formIssues(formEntry).firstOrNull { it.isVariantCompatibilityIssue() }
      if (issue != null) {
        surveyEditor.select(SurveyEditorSection.Form(formEntry.key))
        val formEditor = surveyEditor.formEditor(formEntry.key)
        formEditor.selectPreviewTarget(FormPreviewTarget.WEB)
        if (issue.questionKey != null) {
          formEditor.select(issue.questionKey)
        } else {
          formEditor.selectFormSettings()
        }
        return
      }
    }
  }

  private fun EditorIssue.isVariantCompatibilityIssue(): Boolean {
    val key = (message as? DomainMessage.Text)?.key
    return key == EditorIssueMessage.GOOGLE_EARTH_INCOMPATIBLE_QUESTION
  }

  override fun previousStep() {
    val current = session.value.step
    val prevIndex = current.ordinal - 1
    val prev = CreateSurveyWizardStep.entries.getOrNull(prevIndex) ?: return
    core.update { it.copy(step = prev) }
  }

  override fun skipStep() {
    if (!uiState.value.canSkipCurrentStep) return
    nextStep()
  }

  /**
   * Advances or jumps to [target], applying deferred side effects for any steps crossed: copying or
   * importing the Overview start source when leaving Step 1, seeding the primary map layer and
   * Forms when reaching Step 4 (`MAP_FEATURES`) or beyond, selecting the primary Form's preview
   * target on Step 5 (`FORM_QUESTIONS`), and applying IPLC/CARE sharing defaults on Step 6
   * (`SHARING`).
   */
  private fun transitionToStep(target: CreateSurveyWizardStep) {
    val current = session.value.step
    if (current == CreateSurveyWizardStep.OVERVIEW && target.ordinal > current.ordinal) {
      applyOverviewStartMethodIfNeeded()
    }
    if (target.ordinal >= CreateSurveyWizardStep.MAP_FEATURES.ordinal) {
      ensurePrimaryLayerAndForm()
    }
    if (target == CreateSurveyWizardStep.FORM_QUESTIONS) {
      val primaryForm = surveyEditor.uiState.value.draft.forms.firstOrNull()
      if (primaryForm != null) {
        val availability = primaryForm.form.availability
        val previewTarget =
          if (!availability.includesMobile && availability.includesWeb) {
            FormPreviewTarget.WEB
          } else {
            session.value.collectionMode.defaultPreviewTarget
          }
        surveyEditor.select(SurveyEditorSection.Form(primaryForm.key))
        surveyEditor.formEditor(primaryForm.key).selectPreviewTarget(previewTarget)
      }
    }
    if (target == CreateSurveyWizardStep.SHARING) {
      maybeApplyCareDefaultsOnSharingStep()
    }
    core.update { it.copy(step = target) }
  }

  override fun openInSurveyEditor() {
    commitAndOpenEditor(openDashboard = false)
  }

  override fun finishWizard() {
    commitAndOpenEditor(openDashboard = true)
  }

  /**
   * Finalizes the working survey: materializes any pending Step 1 source or primary layer/Form,
   * enforces organization/global creation and design quotas, saves the draft (generating deferred
   * sample plots if needed), waits until the server has accepted every change to the survey (its
   * definition, map features, and sample plots), updates the survey preview item, and only then
   * navigates either to the Survey dashboard ([openDashboard] = `true`) or to the full Survey
   * editor (`false`).
   *
   * If saving fails, the wizard stays where it is and shows why ([CreateSurveyWizardUiState
   * .importErrorMessage]); the edits are kept locally, and finishing again resends them.
   */
  private fun commitAndOpenEditor(openDashboard: Boolean) {
    if (session.value.isFinishing) return
    core.update { it.copy(isFinishing = true, importErrorMessage = null) }
    viewModelScope.launch {
      try {
        commitAndOpenEditorNow(openDashboard)
      } finally {
        core.update { it.copy(isFinishing = false) }
      }
    }
  }

  private suspend fun commitAndOpenEditorNow(openDashboard: Boolean) {
    applyOverviewStartMethodIfNeeded()
    ensurePrimaryLayerAndForm()
    val draft = surveyEditor.uiState.value.draft
    val editorUi = surveyEditor.uiState.value
    val firstVariantIssue =
      editorUi.forms.firstNotNullOfOrNull { formEntry ->
        editorUi.formIssues(formEntry).firstOrNull { it.isVariantCompatibilityIssue() }
      }
    if (firstVariantIssue != null) {
      selectFirstFormVariantIssueQuestion()
      core.update {
        it.copy(
          showFormQuestionsValidationErrors = true,
          validationAttemptCount = it.validationAttemptCount + 1,
          importErrorMessage = firstVariantIssue.message.toUiText(),
        )
      }
      return
    }
    val quotaCheck =
      checkWizardSurveyQuota(
        draft = draft,
        organizations = editorUi.organizations,
        existingSurveys = surveyRepository.observeSurveys().first(),
        signedInUserEmail = editorUi.signedInUserEmail,
        workingSurveyId = session.value.workingSurveyId,
      )
    if (quotaCheck is QuotaCheckResult.Exceeded) {
      core.update { it.copy(importErrorMessage = quotaCheck.message.toUiText()) }
      return
    }

    val finalOrgId = draft.details.organizationId
    val finalOrg = finalOrgId?.let { id -> editorUi.organizations.firstOrNull { it.id == id } }
    val finalTitle = draft.details.title.trim().ifBlank { CreateSurveyUseCase.DEFAULT_TITLE }
    val finalDesc = draft.details.description.trim()

    surveyEditor.updateDetails { d -> d.copy(title = finalTitle) }
    val surveyId = session.value.workingSurveyId.ifBlank { surveyRepository.getActiveSurveyId() }
    val saveError = runCatching {
      // Changes the server rejected on an earlier attempt are sent again with this one.
      outboxSyncRepository?.retryRejected(surveyId)
      val savedDraft = surveyEditor.saveWorkingDraftNow() ?: surveyEditor.uiState.value.draft
      surveyRepository.updateSurvey(surveyId) { preview ->
        WizardDraftEdits.finishedSurveyPreview(
          preview = preview,
          surveyId = surveyId,
          title = finalTitle,
          description = finalDesc,
          organizationId = finalOrgId,
          organization = finalOrg,
          savedDraft = savedDraft,
        )
      }
      outboxSyncRepository?.awaitSurveySaved(surveyId)
    }
      .fold(
        onSuccess = { it },
        onFailure = { e ->
          if (e is CancellationException) throw e
          DomainError.Unknown(e)
        },
      )
    if (saveError != null) {
      core.update {
        it.copy(
          importErrorMessage =
            Res.string.wizard_save_failed.toUiText(ErrorMessages.reason(saveError))
        )
      }
      return
    }
    surveyRepository.setActiveSurveyId(surveyId)
    core.update { CreateSurveyWizardSession() }
    _events.tryEmit(CreateSurveyWizardEvent.OpenSurveyEditor(surveyId))
    if (openDashboard) {
      surveyEditor.close()
    }
  }

  override fun cancelWizard() {
    viewModelScope.launch {
      val workingId = session.value.workingSurveyId
      val previousId = session.value.previousActiveSurveyId
      core.update { CreateSurveyWizardSession() }
      surveyEditor.discardChanges()
      if (workingId.isNotBlank()) {
        surveyEditorRepository.discardWorkingCopy(workingId)
        surveyRepository.deleteSurvey(workingId)
      }
      if (workingId.isNotBlank() && previousId.isNotBlank() && workingId != previousId) {
        surveyRepository.setActiveSurveyId(previousId)
      }
      _events.tryEmit(CreateSurveyWizardEvent.Cancelled)
    }
  }
}
