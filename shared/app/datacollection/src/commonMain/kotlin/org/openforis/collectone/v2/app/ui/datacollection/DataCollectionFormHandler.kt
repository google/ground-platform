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
package org.openforis.collectone.v2.app.ui.datacollection

import androidx.lifecycle.viewModelScope
import kotlin.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.RecordInstance
import org.openforis.collectone.v2.app.domain.model.QuotaCheckResult
import org.openforis.collectone.v2.app.domain.model.deviceFormEnvironment
import org.openforis.collectone.v2.app.domain.repository.LocationRepository
import org.openforis.collectone.v2.app.domain.usecase.CompleteFormSubmissionUseCase
import org.openforis.collectone.v2.app.domain.usecase.LaunchFormUseCase
import org.openforis.collectone.v2.app.ui.navigation.MainSurveyViewMode
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.core.forms.model.EntityState
import org.openforis.collectone.v2.core.forms.ui.FormWizardController

/** Opening, filling in, and completing forms, including the collector's consent. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DataCollectionFormHandler(
  private val core: DataCollectionStore,
  private val locationRepository: LocationRepository,
  private val completeFormSubmission: CompleteFormSubmissionUseCase,
  private val launchForm: LaunchFormUseCase,
  private val clock: Clock,
) : DataCollectionFormActions {
  private val data
    get() = core.data

  private fun emit(event: DataCollectionEvent) = core.emit(event)

  private val pdfExports
    get() = core.pdfExports

  private val session
    get() = core.session

  private fun setController(controller: FormWizardController?) = core.setController(controller)

  private val ui
    get() = core.ui

  private val viewModelScope
    get() = core.scope

  /** Returns session state to its defaults (used by the workbench's Reset). */
  fun reset() {
    setController(null)
    core.update {
      DataCollectionSession(
        customFormDef = it.customFormDef,
        webMapFramingToken = it.webMapFramingToken,
        webFormFocusToken = it.webFormFocusToken,
      )
    }
    pdfExports.reset()
  }

  // --- Opening forms ---

  override fun openAvailableFormsSheet() {
    if (!ui.survey.canCollectData) return
    core.update { it.copy(isAvailableFormsSheetOpen = true) }
    emit(DataCollectionEvent.LayersSheetClosed)
    emit(DataCollectionEvent.FormsSheetOpened)
  }

  override fun closeAvailableFormsSheet() {
    core.update { it.copy(isAvailableFormsSheetOpen = false) }
  }

  override fun toggleAvailableFormsSheet() {
    if (ui.openForm.isAvailableFormsSheetOpen) closeAvailableFormsSheet()
    else openAvailableFormsSheet()
  }

  private fun requiresConsentBeforeLaunch(): Boolean {
    val survey = data.value.activeSurvey ?: return false
    return survey.requiresCollectorConsent && survey.id !in session.value.consentedSurveyIds
  }

  override fun acceptCollectorConsent() {
    val pending = session.value.pendingConsentLaunch ?: return
    val surveyId = data.value.activeSurvey?.id ?: data.value.activeSurveyId
    core.update {
      it.copy(
        consentedSurveyIds =
          if (surveyId.isNotBlank()) it.consentedSurveyIds + surveyId else it.consentedSurveyIds,
        pendingConsentLaunch = null,
      )
    }
    when (pending) {
      is PendingFormLaunch.FromFab -> launchFormFromFab(pending.formId, pending.pickerMode)
      is PendingFormLaunch.ForEntity -> launchFormForEntity(pending.entityId, pending.formId)
    }
  }

  override fun dismissCollectorConsent() {
    core.update { it.copy(pendingConsentLaunch = null) }
  }

  override fun launchFormFromFab(formId: String, pickerMode: MainSurveyViewMode) {
    val current = ui
    if (!current.survey.canCollectData) return
    val form = current.survey.forms.firstOrNull { it.id == formId } ?: return
    if (requiresConsentBeforeLaunch()) {
      core.update {
        it.copy(
          isAvailableFormsSheetOpen = false,
          pendingConsentLaunch = PendingFormLaunch.FromFab(formId, pickerMode),
        )
      }
      return
    }
    val controller =
      formWizardFor(
        launchForm(
          customFormDef = current.openForm.customFormDef,
          form = form,
          entity = null,
          candidateEntities = current.eligibleEntitiesForForm(form),
          includeEntityRefStep = form.requiresEntity,
          surveyConfig = data.value.content.config,
        ),
        deviceFormEnvironment(clock),
      )
    setController(controller)
    core.update {
      it.copy(
        isAvailableFormsSheetOpen = false,
        wasFormLaunchedWithoutEntity = true,
        entityRefSelectorViewMode = pickerMode,
        entityRefSearchQuery = "",
        activeEntityId = null,
        activeFormId = form.id,
      )
    }
    emit(DataCollectionEvent.LayersSheetClosed)
    emit(DataCollectionEvent.FormOpened)
  }

  override fun launchFormForEntity(entityId: String, formId: String) {
    val current = ui
    if (!current.survey.canCollectData) return
    val entity = current.survey.entities.firstOrNull { it.id == entityId } ?: return
    val form = current.survey.forms.firstOrNull { it.id == formId } ?: return
    if (!current.isFormButtonEnabled(entity, form)) return
    if (requiresConsentBeforeLaunch()) {
      core.update {
        it.copy(
          isAvailableFormsSheetOpen = false,
          pendingConsentLaunch = PendingFormLaunch.ForEntity(entityId, formId),
        )
      }
      return
    }
    val controller =
      formWizardFor(
        launchForm(
          customFormDef = current.openForm.customFormDef,
          form = form,
          entity = entity,
          surveyConfig = data.value.content.config,
        ),
        deviceFormEnvironment(clock),
      )
    setController(controller)
    core.update {
      it.copy(
        isAvailableFormsSheetOpen = false,
        wasFormLaunchedWithoutEntity = false,
        selectedEntityId = entity.id,
        activeEntityId = entity.id,
        activeFormId = form.id,
      )
    }
    emit(DataCollectionEvent.EntityHighlighted(entity.id))
    emit(DataCollectionEvent.LayersSheetClosed)
    emit(DataCollectionEvent.FormOpened)
  }

  override fun launchActiveOrDefaultFormForTesting() {
    when (val launch = chooseTestingFormLaunch(ui)) {
      is TestingFormLaunch.ForEntity -> launchFormForEntity(launch.entityId, launch.formId)
      is TestingFormLaunch.FromFab -> launchFormFromFab(launch.formId)
      null -> Unit
    }
  }

  override fun closeActiveFormRunner() {
    val wasOpen = ui.isDataCollectionFormOpen
    setController(null)
    core.update {
      it.copy(
        activeEntityId = null,
        activeFormId = null,
        wasFormLaunchedWithoutEntity = false,
        isSubmissionConfirmationShown = false,
        entityRefSearchQuery = "",
      )
    }
    if (wasOpen) emit(DataCollectionEvent.FormClosed)
  }

  override fun completeActiveFormSubmission(
    recordInstance: RecordInstance?,
    entityStates: List<EntityState>?,
    showConfirmation: Boolean,
  ) {
    val current = ui
    // The submission is recorded once: its confirmation is already showing.
    if (!current.survey.canCollectData || current.openForm.isSubmissionConfirmationShown) return
    val controller = current.openForm.activeFormWizardController
    val location = locationRepository.getLocationSnapshot()
    val profile = data.value.profile
    val unitSystem = data.value.unitSystem
    val check =
      checkSubmissionQuota(
        data = data.value,
        activeEntityId = current.openForm.activeDataCollectionEntityId,
        wasFormLaunchedWithoutEntity = current.openForm.wasFormLaunchedWithoutEntity,
      )
    if (check is QuotaCheckResult.Exceeded) {
      viewModelScope.launch { emit(DataCollectionEvent.Notice(check.message.toUiText())) }
      return
    }

    viewModelScope.launch {
      val result =
        completeFormSubmission(
          recordInstance =
            recordInstance ?: controller?.formState?.recordInstance ?: RecordInstance(),
          entityStates = entityStates ?: controller?.formState?.entityStates ?: emptyList(),
          formRunner = controller?.let(::WizardFormRunner),
          activeDataCollectionFormId = current.openForm.activeDataCollectionFormId,
          activeDataCollectionEntityId = current.openForm.activeDataCollectionEntityId,
          wasFormLaunchedWithoutEntity = current.openForm.wasFormLaunchedWithoutEntity,
          selectedEntityId = current.selection.selectedEntityId,
          customFormDef = current.openForm.customFormDef,
          gnssAccuracy = location.gnssAccuracyMeters?.let(unitSystem::gnssAccuracy),
          signedInUserName = profile.displayName,
          signedInUserEmail = profile.email,
          userGpsCoordinatesLabel = location.coordinatesLabel,
          userGpsNormalizedX = location.normalizedX,
          userGpsNormalizedY = location.normalizedY,
          userLatLng = location.latLngOrNull(),
        ) ?: return@launch
      core.update {
        it.copy(
          selectedEntityId = result.selectedEntityId,
          selectedSubmissionId =
            when {
              // The confirmation leads to the saved map feature, not to the submission's answers.
              showConfirmation && result.selectedEntityId != null -> null
              result.updateSelectedSubmissionId -> result.selectedSubmissionId
              else -> it.selectedSubmissionId
            },
          isSubmissionConfirmationShown = showConfirmation,
        )
      }
      emit(DataCollectionEvent.EntityHighlighted(result.selectedEntityId))
      if (showConfirmation) return@launch
      emit(DataCollectionEvent.Notice(result.notice.toUiText()))
      closeActiveFormRunner()
    }
  }

  override fun dismissSubmissionConfirmation() {
    val current = ui
    if (!current.openForm.isSubmissionConfirmationShown) return
    closeActiveFormRunner()
    val entityId = current.selection.selectedEntityId ?: return
    emit(DataCollectionEvent.DetailsReturnedToProperties)
    emit(DataCollectionEvent.EntityHighlighted(entityId, frameAgain = true))
  }

  override fun updateCustomFormDef(
    formDef: FormDef?,
    isPreset: Boolean,
    relaunchOpenForm: Boolean,
  ) {
    core.update { it.copy(customFormDef = formDef) }
    val current = ui
    if (!relaunchOpenForm || current.openForm.activeFormWizardController == null) return
    val form = current.activeDataCollectionForm ?: current.survey.forms.firstOrNull() ?: return
    val includeEntityRefStep =
      current.openForm.wasFormLaunchedWithoutEntity &&
        form.requiresEntity &&
        (formDef == null || !isPreset)
    setController(
      formWizardFor(
        launchForm(
          customFormDef = formDef,
          form = form,
          entity = null,
          candidateEntities = current.eligibleEntitiesForForm(form),
          includeEntityRefStep = includeEntityRefStep,
          // The refreshed form keeps pointing at the feature already picked, if any.
          defaultSelectedEntityId = current.openForm.activeDataCollectionEntityId.orEmpty(),
          surveyConfig = data.value.content.config,
        ),
        deviceFormEnvironment(clock),
      )
    )
  }
}
