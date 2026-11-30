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
package org.openforis.collectone.v2.web.domain.usecase

import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.hasSameContentAs
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository

/**
 * Finds the unsaved edits of a survey that are worth offering to continue: a stored working copy
 * whose content differs from the saved design.
 */
class GetRestorableWorkingCopyUseCase(private val surveyEditorRepository: SurveyEditorRepository) {
  /** A survey's unsaved [workingCopy] and the [saved] design its edits started from. */
  data class RestorableWorkingCopy(val workingCopy: SurveyEditorDraft, val saved: SurveyEditorDraft)

  /**
   * The stored working copy of survey [surveyId] with its saved design, read from the store; `null`
   * if the survey has no working copy or it holds the same content as the saved design.
   */
  suspend operator fun invoke(surveyId: String): RestorableWorkingCopy? {
    val workingCopy = surveyEditorRepository.getWorkingCopyDraft(surveyId) ?: return null
    val saved = surveyEditorRepository.getDraft(surveyId)
    return RestorableWorkingCopy(workingCopy, saved).takeIf { isRestorable(workingCopy, saved) }
  }

  /** Whether [workingCopy] holds edits of [saved]: it exists and its content differs. */
  fun isRestorable(workingCopy: SurveyEditorDraft?, saved: SurveyEditorDraft): Boolean =
    workingCopy != null && !workingCopy.hasSameContentAs(saved)
}
