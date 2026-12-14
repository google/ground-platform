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
package org.openforis.collectone.app.domain.usecase

import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.MapThumbnailTheme
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailGenerator
import org.openforis.collectone.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.repository.TransactionRunner
import org.openforis.collectone.core.ids.RecordIds

/**
 * Creates a new survey owned by the signed-in user, optionally in an organization, and makes it the
 * active survey. The survey starts in [SurveyLifecycleState.DRAFT] mode with an empty draft.
 *
 * Building the survey ([newSurvey]) is pure, so callers can hand out its ID right away; persisting
 * it ([invoke]) writes the survey list entry and a blank Survey editor draft in one transaction.
 */
class CreateSurveyUseCase(
  private val surveyRepository: SurveyRepository,
  private val surveyEditorRepository: SurveyEditorRepository,
  private val transactionRunner: TransactionRunner,
  /** IDs of new surveys (random UUIDs). */
  private val newSurveyId: () -> String = RecordIds::newId,
) {
  /**
   * A new survey titled [title] (or `"Untitled survey"` when blank) owned by [ownerEmail] in
   * [organization] (or personal when `null`), with a new random ID. [existingSurveys] picks the
   * thumbnail theme.
   */
  fun newSurvey(
    title: String,
    existingSurveys: List<SurveyPreviewItem>,
    organization: Organization?,
    ownerEmail: String,
  ): SurveyPreviewItem {
    val trimmedTitle = title.trim().ifBlank { DEFAULT_TITLE }
    val id = newSurveyId()
    return SurveyPreviewItem(
      id = id,
      title = trimmedTitle,
      description = "",
      location = organization?.country?.name ?: "No survey area yet",
      isDownloaded = false,
      thumbnailTheme =
        MapThumbnailTheme.entries[existingSurveys.size % MapThumbnailTheme.entries.size],
      entityCount = 0,
      thumbnail = SurveyThumbnailGenerator.forNewSurvey(),
      ownerEmail = ownerEmail,
      organizationId = organization?.id,
      state = SurveyLifecycleState.DRAFT,
    )
  }

  /**
   * Stores [survey] (from [newSurvey]) with a blank editor draft owned by [survey]'s owner, named
   * [ownerName], and makes it the active survey.
   */
  suspend operator fun invoke(
    survey: SurveyPreviewItem,
    ownerName: String,
    transformDraft: (SurveyEditorDraft) -> SurveyEditorDraft = { it },
  ): SurveyEditorDraft {
    val initialDraft = transformDraft(newDraft(survey, ownerName))
    transactionRunner {
      surveyRepository.setSurveys(surveyRepository.getSurveys() + survey)
      surveyEditorRepository.saveDraft(survey.id, initialDraft)
      surveyRepository.setActiveSurveyId(survey.id)
    }
    return initialDraft
  }

  /** The first blank editor draft of [survey]. Pure. */
  fun newDraft(survey: SurveyPreviewItem, ownerName: String): SurveyEditorDraft {
    val blank = SurveyEditorDraft.blank(survey.id, title = survey.title)
    return blank.copy(
      details = blank.details.copy(organizationId = survey.organizationId),
      sharing =
        blank.sharing.copy(
          ownerEmail = survey.ownerEmail,
          ownerProfile = CachedProfile(ownerName),
        ),
    )
  }

  companion object {
    const val DEFAULT_TITLE = "Untitled survey"
  }
}
