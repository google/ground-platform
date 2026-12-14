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
package org.openforis.collectone.web.domain.usecase

import kotlin.time.Clock
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.isoUtc
import org.openforis.collectone.app.domain.repository.SurveyRepository

/** Closes, archives, and reopens surveys. */
class SurveyLifecycleUseCase(
  private val surveyRepository: SurveyRepository,
  private val clock: Clock,
) {
  /**
   * Moves survey [surveyId] to [state].
   *
   * Closing sets the survey's closed time; archiving a closed survey keeps it; reopening clears it.
   */
  suspend fun setState(surveyId: String, state: SurveyLifecycleState) {
    val survey = surveyRepository.getSurveys().firstOrNull { it.id == surveyId } ?: return
    if (survey.state == state) return
    val isClosedOrArchived =
      state == SurveyLifecycleState.CLOSED || state == SurveyLifecycleState.ARCHIVED
    val stopsCollecting = survey.state == SurveyLifecycleState.PUBLISHED && isClosedOrArchived
    val closedAt =
      when {
        !isClosedOrArchived -> null
        stopsCollecting -> isoUtc(clock.now())
        else -> survey.closedAt ?: isoUtc(clock.now())
      }
    surveyRepository.setSurveyState(surveyId, state, closedAt)
  }
}
