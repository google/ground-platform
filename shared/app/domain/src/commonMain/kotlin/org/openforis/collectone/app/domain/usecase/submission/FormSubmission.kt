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

import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.FormRunner
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.model.EntityState
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance

/** Outcome of finalizing an active form submission via [CompleteFormSubmissionUseCase]. */
data class FormSubmissionCompletionResult(
  /** ID of the submission that was recorded. */
  val submissionId: String,
  val selectedEntityId: String?,
  val selectedSubmissionId: String?,
  /** What happened, for the notice shown to the collector. */
  val notice: DomainMessage,
  val updateSelectedSubmissionId: Boolean = true,
)

/**
 * A form submission as the collector hands it in: the record to save, the Form it answers, and the
 * map feature it was opened on or is about.
 */
data class FormSubmission(
  /** The record to save, or `null` for the record [formRunner] holds (empty without a runner). */
  val recordInstance: RecordInstance?,
  /** The entities the form declares, or `null` for those [formRunner] holds. */
  val entityStates: List<EntityState>?,
  /** The form being filled in, if one is open. */
  val formRunner: FormRunner?,
  val customFormDef: FormDef?,
  val activeFormId: String?,
  val activeEntityId: String?,
  val selectedEntityId: String?,
  val wasFormLaunchedWithoutEntity: Boolean,
  /**
   * The media of the record's photo, video, audio, and file answers, which the device keeps with
   * the submission. Their content is handed over: don't discard them once submitted.
   */
  val attachments: List<MediaAttachment> = emptyList(),
)
