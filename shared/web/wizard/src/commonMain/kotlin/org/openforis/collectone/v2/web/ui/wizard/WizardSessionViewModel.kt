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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.exporter.toEditorDataset
import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.QuotaCheckResult
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.OutboxSyncRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.v2.app.domain.validation.EditorIssue
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator
import org.openforis.collectone.v2.app.domain.validation.SaveToValidator
import org.openforis.collectone.v2.app.ui.text.ErrorMessages
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.data.repository.WizardDraftSeeder
import org.openforis.collectone.v2.web.data.repository.WizardSessionRepository
import org.openforis.collectone.v2.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.v2.web.domain.model.editor.FormEditingState
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.v2.web.domain.usecase.CheckWizardSurveyQuotaUseCase
import org.openforis.collectone.v2.web.domain.usecase.DeleteSurveyUseCase
import org.openforis.collectone.v2.web.domain.usecase.FindUnfinishedWizardSurveyUseCase
import org.openforis.collectone.v2.web.domain.usecase.FinishWizardSurveyUseCase
import org.openforis.collectone.v2.web.domain.usecase.StartWizardSurveyUseCase
import org.openforis.collectone.v2.web.domain.usecase.SurveyDraftSessionUseCase
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_save_failed

/**
 * The wizard as a whole: starting it (on a fresh survey or an unfinished one), moving between
 * steps, and finishing or cancelling it.
 */
class WizardSessionViewModel
internal constructor(
  private val wizardSession: WizardSessionRepository,
  private val seeder: WizardDraftSeeder,
  private val surveyRepository: SurveyRepository,
  private val surveyEditorRepository: SurveyEditorRepository,
  private val organizationRepository: OrganizationRepository,
  private val authRepository: AuthRepository,
  private val createSurveyUseCase: CreateSurveyUseCase,
  private val draftSession: SurveyDraftSessionUseCase,
  private val findUnfinishedWizardSurvey: FindUnfinishedWizardSurveyUseCase =
    FindUnfinishedWizardSurveyUseCase(surveyEditorRepository),
  private val checkWizardSurveyQuota: CheckWizardSurveyQuotaUseCase =
    CheckWizardSurveyQuotaUseCase(),
  private val outboxSyncRepository: OutboxSyncRepository? = null,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), WizardSessionActions {
  private val session
    get() = wizardSession.session

  /** Creates the blank survey a fresh session works on. */
  private val startWizardSurvey =
    StartWizardSurveyUseCase(
      surveyRepository,
      organizationRepository,
      authRepository,
      createSurveyUseCase,
    )

  /** Saves the working survey when the wizard finishes. */
  private val finishWizardSurvey = FinishWizardSurveyUseCase(surveyRepository, outboxSyncRepository)

  /** Deletes working surveys the organizer abandons. */
  private val deleteSurvey = DeleteSurveyUseCase(surveyRepository, surveyEditorRepository)

  private fun applyOrganization(organizationId: String?, known: Organization? = null) =
    wizardSession.applyOrganization(organizationId, known)

  private suspend fun applyOverviewStartMethodIfNeeded() = seeder.applyOverviewStartMethodIfNeeded()

  private fun ensurePrimaryLayerAndForm() = seeder.ensurePrimaryLayerAndForm()

  private val _events =
    MutableSharedFlow<CreateSurveyWizardEvent>(
      extraBufferCapacity = 16,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  val events: Flow<CreateSurveyWizardEvent> = _events.asSharedFlow()

  val uiState = wizardSession.uiState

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
          wizardSession.draft.takeIf { wizardSession.draftEditing.surveyId == currentWorkingId }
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
          wizardSession.draftEditing.update { it.copy(isPromptingWorkingCopy = false) }
          wizardSession.update {
            it.copy(
              isPromptingUnsavedDraft = true,
              pendingOrganizationId = defaultOrganizationId,
            )
          }
          return@launch
        } else {
          // Clean up the untouched blank survey before creating a fresh one.
          discardDraftAndWorkingCopy()
          deleteSurvey.deleteUnfinished(currentWorkingId)
        }
      } else {
        val unfinished = findUnfinishedWizardSurvey(existingSurveys, ownerEmail)
        if (unfinished != null) {
          val unfinishedId = unfinished.survey.id
          if (!WizardDraftEdits.hasOrganizerInput(unfinished.workingCopy)) {
            // Left before entering anything: start over rather than ask about an empty draft.
            deleteSurvey.deleteUnfinished(unfinishedId)
            discardedId = unfinishedId
          } else {
            surveyRepository.setActiveSurveyId(unfinishedId)
            // Open the working copy right away (over the saved draft it started from) so the
            // wizard shows it, not the previously active survey, while the store catches up.
            draftSession.open(
              unfinishedId,
              unfinished.workingCopy,
              opened = unfinished.saved,
            )
            wizardSession.update {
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
    wizardSession.draftEditing.update { it.copy(isPromptingWorkingCopy = false) }
    wizardSession.update { it.copy(isPromptingUnsavedDraft = false, pendingOrganizationId = null) }
  }

  override fun discardUnsavedDraft() {
    viewModelScope.launch {
      val currentSession = session.value
      val workingId = currentSession.workingSurveyId
      val previousId = currentSession.previousActiveSurveyId
      val pendingOrgId = currentSession.pendingOrganizationId
      discardDraftAndWorkingCopy()
      if (workingId.isNotBlank()) {
        deleteSurvey.deleteUnfinished(workingId)
      }
      createFreshWizardSession(
        defaultOrganizationId = pendingOrgId,
        previousActiveId = previousId,
      )
    }
  }

  private suspend fun createFreshWizardSession(
    defaultOrganizationId: String?,
    previousActiveId: String,
  ) {
    val blank = startWizardSurvey.createBlankSurvey(defaultOrganizationId)
    val surveyId = blank.survey.id
    // Open the draft right away so later data emissions can't race with the wizard's first edits.
    draftSession.open(surveyId, blank.draft)
    wizardSession.update {
      CreateSurveyWizardSession(
        step = CreateSurveyWizardStep.OVERVIEW,
        workingSurveyId = surveyId,
        previousActiveSurveyId = previousActiveId,
        copySourceSurveyId = blank.existingSurveys.firstOrNull()?.id,
      )
    }
    if (blank.organization == null) {
      applyDefaultOrganizationWhenLoaded(surveyId, defaultOrganizationId)
    }
  }

  /**
   * Right after sign-in or a page load, organizations (or the signed-in profile) may not have
   * loaded yet when the wizard starts. Once they do, selects the default organization for survey
   * [surveyId], with its survey area and sharing defaults, unless the organizer has already chosen
   * one or moved on to another survey.
   */
  private fun applyDefaultOrganizationWhenLoaded(surveyId: String, defaultOrganizationId: String?) {
    wizardSession.cancelDefaultOrganizationJob()
    val job = viewModelScope.launch {
      val org =
        combine(
            organizationRepository.observeOrganizations(),
            authRepository.observeSession(),
          ) { organizations, auth ->
            SurveyWizardRules.defaultOrganization(
              defaultOrganizationId,
              organizations,
              auth.profile.email,
            )
          }
          .filterNotNull()
          .first()
      val current = session.value
      val isUntouchedWizardSession =
        current.workingSurveyId == surveyId && !current.isOrganizationChosen
      if (
        isUntouchedWizardSession &&
          wizardSession.draftEditing.surveyId == surveyId &&
          wizardSession.draft.details.organizationId == null
      ) {
        applyOrganization(org.id, org)
      }
    }
    wizardSession.trackDefaultOrganizationJob(job)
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
        wizardSession.update {
          it.copy(
            showOverviewValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      CreateSurveyWizardStep.MODE_AND_PURPOSE ->
        wizardSession.update {
          it.copy(
            showPurposeValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      CreateSurveyWizardStep.SURVEY_AREA ->
        wizardSession.update {
          it.copy(
            showSurveyAreaValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      CreateSurveyWizardStep.FORM_QUESTIONS -> {
        selectFirstFormVariantIssueQuestion()
        wizardSession.update {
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
    val draft = wizardSession.draft
    for (formEntry in draft.forms) {
      val issue = formIssues(draft, formEntry).firstOrNull { it.isVariantCompatibilityIssue() }
      if (issue != null) {
        wizardSession.selectSection(SurveyEditorSection.Form(formEntry.key))
        val selectedKey = issue.questionKey?.takeIf { k -> formEntry.form.indexOf(k) >= 0 }
        wizardSession.draftEditing.update { s ->
          val current = s.forms[formEntry.key] ?: FormEditingState()
          val updated =
            current.copy(
              previewTarget = FormPreviewTarget.WEB,
              selectedKey = selectedKey,
              selectedSectionId = null,
            )
          s.copy(forms = s.forms + (formEntry.key to updated))
        }
        return
      }
    }
  }

  private fun formIssues(draft: SurveyEditorDraft, entry: SurveyEditorForm): List<EditorIssue> {
    val catalog = draft.datasets.map { it.toEditorDataset(entry.key, draft.forms) }
    return FormEditorValidator.validate(entry.form, catalog) +
      SaveToValidator.validate(entry.form, catalog)
  }

  private fun EditorIssue.isVariantCompatibilityIssue(): Boolean {
    val key = (message as? DomainMessage.Text)?.key
    return key == EditorIssueMessage.GOOGLE_EARTH_INCOMPATIBLE_QUESTION
  }

  override fun previousStep() {
    val current = session.value.step
    val prevIndex = current.ordinal - 1
    val prev = CreateSurveyWizardStep.entries.getOrNull(prevIndex) ?: return
    wizardSession.update { it.copy(step = prev) }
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
    viewModelScope.launch {
      if (current == CreateSurveyWizardStep.OVERVIEW && target.ordinal > current.ordinal) {
        applyOverviewStartMethodIfNeeded()
      }
      if (target.ordinal >= CreateSurveyWizardStep.MAP_FEATURES.ordinal) {
        ensurePrimaryLayerAndForm()
      }
      if (target == CreateSurveyWizardStep.FORM_QUESTIONS) {
        val primaryForm = wizardSession.draft.forms.firstOrNull()
        if (primaryForm != null) {
          val previewTarget =
            SurveyWizardRules.previewTarget(
              primaryForm.form.availability,
              session.value.collectionMode,
            )
          wizardSession.selectSection(SurveyEditorSection.Form(primaryForm.key))
          wizardSession.draftEditing.update { s ->
            val currentState = s.forms[primaryForm.key] ?: FormEditingState()
            s.copy(
              forms =
                s.forms + (primaryForm.key to currentState.copy(previewTarget = previewTarget))
            )
          }
        }
      }
      wizardSession.update { it.copy(step = target) }
    }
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
    wizardSession.update { it.copy(isFinishing = true, importErrorMessage = null) }
    viewModelScope.launch {
      try {
        commitAndOpenEditorNow(openDashboard)
      } finally {
        wizardSession.update { it.copy(isFinishing = false) }
      }
    }
  }

  private suspend fun commitAndOpenEditorNow(openDashboard: Boolean) {
    applyOverviewStartMethodIfNeeded()
    ensurePrimaryLayerAndForm()
    val draft = wizardSession.draft
    val organizations = wizardSession.organizations.value
    val email = wizardSession.signedInUserEmail.value
    val firstVariantIssue =
      draft.forms.firstNotNullOfOrNull { formEntry ->
        formIssues(draft, formEntry).firstOrNull { it.isVariantCompatibilityIssue() }
      }
    if (firstVariantIssue != null) {
      selectFirstFormVariantIssueQuestion()
      wizardSession.update {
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
        organizations = organizations,
        existingSurveys = surveyRepository.observeSurveys().first(),
        signedInUserEmail = email,
        workingSurveyId = session.value.workingSurveyId,
      )
    if (quotaCheck is QuotaCheckResult.Exceeded) {
      wizardSession.update { it.copy(importErrorMessage = quotaCheck.message.toUiText()) }
      return
    }

    val finalOrgId = draft.details.organizationId
    val finalOrg = finalOrgId?.let { id -> organizations.firstOrNull { it.id == id } }
    val finalTitle = finishWizardSurvey.finalTitle(draft)

    wizardSession.editDraft { it.copy(details = it.details.copy(title = finalTitle)) }
    val surveyId = session.value.workingSurveyId.ifBlank { surveyRepository.getActiveSurveyId() }
    val saveError =
      finishWizardSurvey(surveyId, finalTitle, draft, finalOrg) {
        draftSession.saveNow() ?: wizardSession.draft
      }
    if (saveError != null) {
      wizardSession.update {
        it.copy(
          importErrorMessage =
            Res.string.wizard_save_failed.toUiText(ErrorMessages.reason(saveError))
        )
      }
      return
    }
    surveyRepository.setActiveSurveyId(surveyId)
    wizardSession.update { CreateSurveyWizardSession() }
    if (openDashboard) {
      discardDraftAndWorkingCopy()
      _events.tryEmit(CreateSurveyWizardEvent.OpenSurveyDashboard(surveyId))
    } else {
      _events.tryEmit(CreateSurveyWizardEvent.OpenSurveyEditor(surveyId))
    }
  }

  override fun cancelWizard() {
    viewModelScope.launch {
      val workingId = session.value.workingSurveyId
      val previousId = session.value.previousActiveSurveyId
      wizardSession.update { CreateSurveyWizardSession() }
      discardDraftAndWorkingCopy()
      if (workingId.isNotBlank()) {
        deleteSurvey.deleteUnfinished(workingId)
      }
      if (workingId.isNotBlank() && previousId.isNotBlank() && workingId != previousId) {
        surveyRepository.setActiveSurveyId(previousId)
      }
      _events.tryEmit(CreateSurveyWizardEvent.Cancelled)
    }
  }

  private fun discardDraftAndWorkingCopy() {
    val discardedId = draftSession.dropEdits()
    if (discardedId != null) {
      viewModelScope.launch { surveyEditorRepository.discardWorkingCopy(discardedId) }
    }
  }
}
