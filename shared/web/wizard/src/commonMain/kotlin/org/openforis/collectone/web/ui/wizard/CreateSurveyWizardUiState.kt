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
package org.openforis.collectone.web.ui.wizard

import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_validation_copy_source_required
import org.openforis.collectone.web.resources.wizard_validation_form_variant_incompatible
import org.openforis.collectone.web.resources.wizard_validation_survey_area_required
import org.openforis.collectone.web.resources.wizard_validation_title_required

/**
 * Immutable UI state for the full-page 5-step Collect One Survey Creation Wizard
 * (`CreateSurveyWizardPage`): the wizard's [progress], and one sub-state per step, which is what
 * that step's views take.
 */
data class CreateSurveyWizardUiState(
  val progress: WizardProgressState = WizardProgressState(),
  val overview: WizardOverviewState = WizardOverviewState(),
  val area: WizardSurveyAreaState = WizardSurveyAreaState(),
  val mapFeatures: WizardMapFeaturesState = WizardMapFeaturesState(),
  val formQuestions: WizardFormQuestionsState = WizardFormQuestionsState(),
  val sharing: WizardSharingState = WizardSharingState(),
) {
  /**
   * User-facing validation error message for the current step when the user has attempted to
   * advance before completing required fields, or `null` when no active error banner should be
   * shown.
   */
  val currentStepValidationMessage: StringResource?
    get() =
      when (progress.currentStep) {
        CreateSurveyWizardStep.OVERVIEW ->
          if (!overview.showOverviewValidationErrors) {
            null
          } else if (overview.title.isBlank()) {
            Res.string.wizard_validation_title_required
          } else if (
            overview.startMethod == WizardStartMethod.COPY_EXISTING &&
              overview.copySourceSurveyId.isNullOrBlank()
          ) {
            Res.string.wizard_validation_copy_source_required
          } else {
            null
          }
        CreateSurveyWizardStep.SURVEY_AREA ->
          if (area.isSurveyAreaInvalid) {
            Res.string.wizard_validation_survey_area_required
          } else {
            null
          }
        CreateSurveyWizardStep.FORM_QUESTIONS ->
          if (formQuestions.isFormQuestionsInvalid) {
            Res.string.wizard_validation_form_variant_incompatible
          } else {
            null
          }
        else -> null
      }

  /** Whether the user can advance from the current step via the **Next** button. */
  val canProceedFromCurrentStep: Boolean
    get() =
      when (progress.currentStep) {
        CreateSurveyWizardStep.OVERVIEW ->
          overview.title.isNotBlank() && overview.isStartMethodReady
        CreateSurveyWizardStep.SURVEY_AREA -> area.isSurveyAreaValid
        CreateSurveyWizardStep.MAP_FEATURES -> true
        CreateSurveyWizardStep.FORM_QUESTIONS -> !formQuestions.hasFormVariantIncompatibility
        CreateSurveyWizardStep.SHARING -> true
      }

  /** Whether Step 2 (`Survey area`) shows the secondary skip action. */
  val canSkipCurrentStep: Boolean
    get() = false
}

/** Where the organizer is in the wizard, and what it is waiting for or asking them. */
data class WizardProgressState(
  val currentStep: CreateSurveyWizardStep = CreateSurveyWizardStep.OVERVIEW,
  val workingSurveyId: String = "",
  val previousActiveSurveyId: String = "",
  val validationAttemptCount: Int = 0,
  /** Why importing or finishing failed, shown on the Overview and Sharing steps. */
  val importErrorMessage: UiText? = null,
  /**
   * Whether finishing is saving the survey (its definition, map features, and sample plots) and
   * waiting for the server to accept it; the wizard stays open until it has.
   */
  val isFinishing: Boolean = false,
  /**
   * Whether the wizard is prompting the organizer to continue editing or discard a previous unsaved
   * survey draft.
   */
  val isPromptingUnsavedDraft: Boolean = false,
)

/**
 * Step 1 (`Overview`): the survey's title, description, and organization, and what it starts from.
 */
data class WizardOverviewState(
  val title: String = "",
  val showOverviewValidationErrors: Boolean = false,
  val description: String = "",
  val organizationId: String? = null,
  val selectedOrganization: Organization? = null,
  val memberOrganizations: List<Organization> = emptyList(),
  val startMethod: WizardStartMethod = WizardStartMethod.FROM_SCRATCH,
  val copySourceSurveyId: String? = null,
  val existingSurveys: List<SurveyPreviewItem> = emptyList(),
) {
  /**
   * Whether the Survey title field should display a validation error. Only becomes true after the
   * user interacts with the title field or tries to advance to the next step with a blank title.
   */
  val isTitleInvalid: Boolean
    get() = showOverviewValidationErrors && title.isBlank()

  /** Whether the chosen start method has what it needs (a survey to copy). */
  val isStartMethodReady: Boolean
    get() =
      when (startMethod) {
        WizardStartMethod.FROM_SCRATCH -> true
        WizardStartMethod.COPY_EXISTING -> !copySourceSurveyId.isNullOrBlank()
      }
}

/** Step 2 (`Survey area`): the survey area boundary. */
data class WizardSurveyAreaState(
  val surveyArea: SurveyArea? = null,
  val showSurveyAreaValidationErrors: Boolean = false,
) {
  /** Whether a non-empty survey area boundary is defined. */
  val isSurveyAreaValid: Boolean
    get() = surveyArea != null && surveyArea.parts.isNotEmpty()

  /** Whether the step should display a validation error. */
  val isSurveyAreaInvalid: Boolean
    get() = showSurveyAreaValidationErrors && !isSurveyAreaValid
}

/** Step 3 (`Map features`): where map features come from, and the primary Map layer. */
data class WizardMapFeaturesState(
  val mapFeatureSource: WizardMapFeatureSource = WizardMapFeatureSource.FIELD_FREEFORM,
  /** Whether [mapFeatureSource] was already decided before Step 3. */
  val mapFeatureSourcePreselected: Boolean = false,
  val primaryMapLayer: EntityDataset? = null,
)

/** Step 5 (`Form questions`): the primary Form. */
data class WizardFormQuestionsState(
  val primaryForm: SurveyEditorForm? = null,
  /**
   * Whether any Form in the working draft has questions that are incompatible with its selected
   * Form variants (such as GPS-only geometry questions on a web Form, or geometry/media questions
   * when "Open in Google Earth" is enabled).
   */
  val hasFormVariantIncompatibility: Boolean = false,
  val showFormQuestionsValidationErrors: Boolean = false,
) {
  /** Whether the step should display a form variant compatibility error. */
  val isFormQuestionsInvalid: Boolean
    get() = showFormQuestionsValidationErrors && hasFormVariantIncompatibility
}

/** Step 6 (`Sharing`): collector consent. */
data class WizardSharingState(
  val collectorConsentRequired: Boolean = false,
  val collectorConsentText: String = "",
)

/** One-off navigation outcomes emitted by `CreateSurveyWizardViewModel`. */
sealed interface CreateSurveyWizardEvent {
  /** Survey creation completed and should open the Survey Dashboard. */
  data class OpenSurveyDashboard(val surveyId: String) : CreateSurveyWizardEvent

  /** Survey creation handed off to the full `SurveyEditorPage`. */
  data class OpenSurveyEditor(val surveyId: String) : CreateSurveyWizardEvent

  /** Wizard was cancelled; return to the previous page. */
  data object Cancelled : CreateSurveyWizardEvent
}
