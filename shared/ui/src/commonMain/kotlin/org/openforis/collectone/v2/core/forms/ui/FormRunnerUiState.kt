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
package org.openforis.collectone.v2.core.forms.ui

import org.openforis.collectone.v2.core.forms.engine.FormSession
import org.openforis.collectone.v2.core.forms.model.ComponentState
import org.openforis.collectone.v2.core.forms.model.FinalizationResult
import org.openforis.collectone.v2.core.forms.model.FormState
import org.openforis.collectone.v2.core.forms.model.ValidationError
import org.openforis.collectone.v2.core.forms.model.ValidationStatus

/**
 * Screen state of the one-question-per-screen form runner over a [FormSession]: which step is
 * shown, the validation banner, the overview sheet, and the last submission attempt.
 *
 * Its properties are Compose snapshot state, so composables read them directly; it is not a
 * ViewModel and isn't thread-safe (call it from the UI thread). Edits go through the session, whose
 * synchronous state listener rebuilds [steps] and keeps the user on the same step by its key (see
 * [FormWizardStep.stepKey]) when relevance changes add or remove screens. [onRecordUpdated] gets
 * the initial state on construction and every later one, so hosts can autosave drafts.
 */
/**
 * Immutable UI snapshot of [FormRunnerViewModel]: the active [variant], [formState], flattened
 * [steps], [currentStepIndex], validation banner visibility, overview sheet state, and last
 * [submissionResult].
 */
data class FormRunnerUiState(
  val variant: FormVariant = FormVariant.MOBILE,
  val formState: FormState,
  val steps: List<FormWizardStep>,
  val currentStepIndex: Int = 0,
  val showCurrentStepValidationWarning: Boolean = false,
  val isOverviewOpen: Boolean = false,
  val submissionResult: FinalizationResult? = null,
) {
  /** Currently active [FormWizardStep]. */
  val currentStep: FormWizardStep
    get() = steps.getOrElse(currentStepIndex) { FormWizardStep.SummaryStep() }

  /** Total number of steps (including the final Review & Submit screen). */
  val totalSteps: Int
    get() = steps.size

  /** Total number of question/group steps (excluding the final Review & Submit screen). */
  val totalQuestionSteps: Int
    get() = (steps.size - 1).coerceAtLeast(0)

  /** Returns true if there is a previous screen before [currentStepIndex]. */
  val canGoBack: Boolean
    get() = currentStepIndex > 0

  /** Returns true if there is a subsequent screen after [currentStepIndex]. */
  val canGoNext: Boolean
    get() = currentStepIndex < steps.lastIndex

  /** Validation errors applicable to the controls on the [currentStep]. */
  val currentStepErrors: List<ValidationError>
    get() =
      when (val step = currentStep) {
        is FormWizardStep.QuestionStep -> errorsForControl(step.control)
        is FormWizardStep.FieldListGroupStep -> step.controls.flatMap { errorsForControl(it) }
        is FormWizardStep.RepeatHubStep -> emptyList()
        is FormWizardStep.SummaryStep -> formState.validationErrors
      }

  /**
   * Whether the [currentStep] contains a geometry (`TYPE_GEOPOINT`, `TYPE_GEOTRACE`, or
   * `TYPE_GEOSHAPE`) question waiting for coordinates / vertices to be captured before advancing
   * via "Next".
   */
  val isCurrentStepWaitingForLocationCapture: Boolean
    get() = isWaitingForGeometryCapture(currentStep, variant)

  /**
   * Whether the [currentStep] is an optional question (all its input controls are not required).
   */
  val isCurrentStepOptional: Boolean
    get() = isStepOptional(currentStep)

  private fun errorsForControl(control: ComponentState.ControlState): List<ValidationError> =
    when (val status = control.fieldState.validationStatus) {
      is ValidationStatus.Valid -> emptyList()
      is ValidationStatus.Invalid -> status.errors
    }
}
