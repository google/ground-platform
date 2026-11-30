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

import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.repository.TransactionRunner

/**
 * Deletes a survey: removes it locally and queues its move to Trash for the server.
 *
 * Runs inside [transactionRunner] when provided so discarding the working copy, deleting the
 * survey, and clearing the active survey ID commit atomically.
 */
class DeleteSurveyUseCase(
  private val surveyRepository: SurveyRepository,
  private val surveyEditorRepository: SurveyEditorRepository,
  private val transactionRunner: TransactionRunner? = null,
) {
  /**
   * Deletes survey [surveyId], after discarding the stored working copy of [discardWorkingCopyOf]
   * (`null` when there is none to discard). If the survey was the active one, no survey is active
   * afterwards.
   */
  suspend operator fun invoke(surveyId: String, discardWorkingCopyOf: String? = surveyId) =
    runAtomic {
      if (discardWorkingCopyOf != null)
        surveyEditorRepository.discardWorkingCopy(discardWorkingCopyOf)
      surveyRepository.deleteSurvey(surveyId)
      if (surveyRepository.getActiveSurveyId() == surveyId) surveyRepository.setActiveSurveyId("")
    }

  /**
   * Deletes survey [surveyId] and its stored working copy, leaving the active survey as it is; for
   * surveys that were never finished, which callers replace or move away from themselves.
   */
  suspend fun deleteUnfinished(surveyId: String) = runAtomic {
    surveyEditorRepository.discardWorkingCopy(surveyId)
    surveyRepository.deleteSurvey(surveyId)
  }

  private suspend fun runAtomic(block: suspend () -> Unit) {
    if (transactionRunner != null) transactionRunner.invoke(block) else block()
  }
}
