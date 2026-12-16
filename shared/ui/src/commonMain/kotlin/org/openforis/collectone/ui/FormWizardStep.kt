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
package org.openforis.collectone.ui

import org.openforis.collectone.core.forms.model.ControlState
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_review_and_submit

/** Represents a single navigable screen in the mobile one-question-at-a-time form runner. */
sealed interface FormWizardStep {
  /** Stable identifier used to preserve user position when dynamic steps are recomputed. */
  val stepKey: String

  /** Display title for step overview lists and navigation headers. */
  val title: FormUiText

  /** Standard single-question screen rendering a single [ControlState]. */
  data class QuestionStep(val control: ControlState) : FormWizardStep {
    /** The question's canonical path, which stays stable while answers change relevance. */
    override val stepKey: String
      get() = control.canonicalPath

    /** The question's label, or its data name when it has none. */
    val questionLabel: String
      get() = control.questionLabel()

    override val title: FormUiText
      get() = FormUiText.Verbatim(questionLabel)
  }

  /**
   * Final summary and review screen displaying all relevant questions, validation statuses,
   * evaluated XForms Entities, and the final submission button.
   */
  data class SummaryStep(
    override val stepKey: String = "__summary__",
    override val title: FormUiText = FormUiText.Resource(Res.string.forms_review_and_submit),
  ) : FormWizardStep
}

/** The question's label, or its data name (the last path segment) when it has none. */
fun ControlState.questionLabel(): String =
  label?.text?.takeIf { it.isNotBlank() } ?: canonicalPath.substringAfterLast('/')

/**
 * Returns `true` if [control] represents a geometry question (`DATA_TYPE_GEOPOINT`,
 * `DATA_TYPE_GEOTRACE`, or `DATA_TYPE_GEOSHAPE`) that has not yet captured the minimum required
 * vertices:
 * - `DATA_TYPE_GEOPOINT`: value is null
 * - `DATA_TYPE_GEOTRACE`: fewer than 2 points
 * - `DATA_TYPE_GEOSHAPE`: fewer than 3 points
 */
fun isControlWaitingForGeometryCapture(control: ControlState): Boolean {
  val fieldState = control.fieldState
  val scalar = fieldState.value?.scalar_value
  return when (fieldState.dataType) {
    DataType.DATA_TYPE_GEOPOINT -> scalar?.geopoint_value == null
    DataType.DATA_TYPE_GEOTRACE -> (scalar?.geotrace_value?.points?.size ?: 0) < 2
    DataType.DATA_TYPE_GEOSHAPE -> (scalar?.geoshape_value?.points?.size ?: 0) < 3
    else -> false
  }
}

/**
 * Returns `true` if [step] contains a geometry question (`DATA_TYPE_GEOPOINT`,
 * `DATA_TYPE_GEOTRACE`, or `DATA_TYPE_GEOSHAPE`) that still has to be captured before Next moves
 * on: a required one without sufficient coordinates, or an optional one left half drawn. An
 * optional geometry question without any answer doesn't hold the step back.
 */
fun isWaitingForGeometryCapture(
  step: FormWizardStep,
  variant: FormVariant = FormVariant.MOBILE,
): Boolean =
  when (step) {
    is FormWizardStep.QuestionStep -> blocksNextUntilGeometryCaptured(step.control, variant)
    is FormWizardStep.SummaryStep -> false
  }

private fun blocksNextUntilGeometryCaptured(
  control: ControlState,
  variant: FormVariant,
): Boolean =
  incompatibleQuestionTypeForVariant(control, variant) == null &&
    isControlWaitingForGeometryCapture(control) &&
    (control.fieldState.isRequired || !control.fieldState.isEmpty)

/**
 * Returns `true` if [step] represents an optional question (not required, not read-only, and not
 * calculated).
 */
fun isStepOptional(step: FormWizardStep): Boolean =
  when (step) {
    is FormWizardStep.QuestionStep ->
      !step.control.fieldState.isRequired &&
        !step.control.fieldState.isReadOnly &&
        !step.control.fieldState.isCalculated
    is FormWizardStep.SummaryStep -> false
  }
