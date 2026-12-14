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

import kotlinx.coroutines.flow.first
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.web.domain.model.editor.WizardDraftEdits

/** Creates the blank survey a fresh Survey Creation Wizard session works on. */
class StartWizardSurveyUseCase(
  private val surveyRepository: SurveyRepository,
  private val authRepository: AuthRepository,
  private val createSurveyUseCase: CreateSurveyUseCase,
) {
  /**
   * A newly created blank survey: its entry in the survey list ([survey]), its design ([draft]),
   * and [existingSurveys], the surveys there were before it.
   */
  data class BlankSurvey(
    val survey: SurveyPreviewItem,
    val draft: SurveyEditorDraft,
    val existingSurveys: List<SurveyPreviewItem>,
  )

  /** Creates and stores a blank, untitled draft survey owned by the signed-in user. */
  suspend fun createBlankSurvey(): BlankSurvey {
    val existingSurveys = surveyRepository.getSurveys()
    val auth = authRepository.observeSession().first()
    val ownerEmail = auth.profile.email
    val ownerName = auth.profile.displayName.ifBlank { ownerEmail }
    val survey =
      createSurveyUseCase.newSurvey(
        title = "",
        existingSurveys = existingSurveys,
        ownerEmail = ownerEmail,
      )
    val draft =
      createSurveyUseCase(survey = survey, ownerName = ownerName) { createdDraft ->
        WizardDraftEdits.initialDraft(createdDraft)
      }
    return BlankSurvey(survey, draft, existingSurveys)
  }
}
