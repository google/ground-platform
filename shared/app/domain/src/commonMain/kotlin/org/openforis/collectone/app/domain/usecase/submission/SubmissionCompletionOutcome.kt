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
package org.openforis.collectone.app.domain.usecase.submission

/**
 * Explicit outcome of finalizing and recording a form submission via
 * [CompleteFormSubmissionUseCase].
 */
sealed interface SubmissionCompletionOutcome {
  /** The submission was recorded and its sync mutations were queued. */
  data class Completed(val result: FormSubmissionCompletionResult) : SubmissionCompletionOutcome

  /** No active survey is currently selected on the device. */
  data object MissingSurvey : SubmissionCompletionOutcome

  /** No form could be resolved for the active survey. */
  data class FormNotFound(val requestedFormId: String?) : SubmissionCompletionOutcome

  /** The resolved form requires a target map feature, but none was supplied or available. */
  data class MissingRequiredEntity(val formId: String) : SubmissionCompletionOutcome

  /** The resolved target map feature ID does not exist in the active survey. */
  data class TargetEntityNotFound(val entityId: String) : SubmissionCompletionOutcome

  /** Returns the [FormSubmissionCompletionResult] when [Completed], or `null` otherwise. */
  fun resultOrNull(): FormSubmissionCompletionResult? = (this as? Completed)?.result
}
