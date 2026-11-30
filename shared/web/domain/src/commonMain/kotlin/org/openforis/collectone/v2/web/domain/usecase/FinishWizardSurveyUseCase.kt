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

import kotlin.coroutines.cancellation.CancellationException
import org.openforis.collectone.v2.app.domain.error.DomainError
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.repository.OutboxSyncRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits

/**
 * Saves the survey the Survey Creation Wizard worked on, and waits until the server has accepted
 * it. Without a sync engine ([outboxSyncRepository] is `null`) a survey counts as saved once it is
 * stored locally.
 */
class FinishWizardSurveyUseCase(
  private val surveyRepository: SurveyRepository,
  private val outboxSyncRepository: OutboxSyncRepository?,
) {
  /** The title [draft]'s survey is saved with: its own, trimmed, or the placeholder title. */
  fun finalTitle(draft: SurveyEditorDraft): String =
    draft.details.title.trim().ifBlank { CreateSurveyUseCase.DEFAULT_TITLE }

  /**
   * Saves survey [surveyId] and returns why saving failed, or `null` when it is saved.
   *
   * Changes the server rejected on an earlier attempt are sent again first. Then [saveDraft] stores
   * the survey's design and returns it, the survey's entry in the survey list is brought in line
   * with it, [title], and the description and organization of [draft] (the design as the wizard
   * left it), and the server is awaited. [organization] is the survey's organization, if known. A
   * cancelled caller is cancelled here too, not reported as a failure.
   */
  suspend operator fun invoke(
    surveyId: String,
    title: String,
    draft: SurveyEditorDraft,
    organization: Organization?,
    saveDraft: suspend () -> SurveyEditorDraft,
  ): DomainError? = runCatching {
    outboxSyncRepository?.retryRejected(surveyId)
    val savedDraft = saveDraft()
    surveyRepository.updateSurvey(surveyId) { preview ->
      WizardDraftEdits.finishedSurveyPreview(
        preview = preview,
        surveyId = surveyId,
        title = title,
        description = draft.details.description.trim(),
        organizationId = draft.details.organizationId,
        organization = organization,
        savedDraft = savedDraft,
      )
    }
    outboxSyncRepository?.awaitSurveySaved(surveyId)
  }
    .fold(
      onSuccess = { it },
      onFailure = { e ->
        if (e is CancellationException) throw e
        DomainError.Unknown(e)
      },
    )
}
