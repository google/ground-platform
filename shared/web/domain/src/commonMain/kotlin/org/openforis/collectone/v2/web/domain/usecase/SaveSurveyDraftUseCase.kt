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

import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.QuotaAndCostEnforcer
import org.openforis.collectone.v2.app.domain.model.QuotaCheckResult
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository

/**
 * Saves the edits of a survey draft as the survey's design. The quota check is separate from the
 * write, so callers can refuse a design before they start saving.
 */
class SaveSurveyDraftUseCase(private val surveyEditorRepository: SurveyEditorRepository) {
  /**
   * Whether [draft]'s design stays within the quota limits that apply to it: its own, those of its
   * organization among [organizations], and the platform-wide ones the synthetic organization
   * holds.
   */
  fun checkQuota(draft: SurveyEditorDraft, organizations: List<Organization>): QuotaCheckResult =
    QuotaAndCostEnforcer.checkSurveyDesign(
      draft = draft,
      organization =
        draft.details.organizationId?.let { id -> organizations.firstOrNull { it.id == id } },
      globalLimits = organizations.firstOrNull { it.isSynthetic }?.quotaLimits,
    )

  /**
   * Stores [draft] as survey [surveyId]'s design, replacing [previous] (the design the edits
   * started from), and drops the survey's stored working copy.
   */
  suspend fun save(surveyId: String, draft: SurveyEditorDraft, previous: SurveyEditorDraft) {
    surveyEditorRepository.saveDraft(surveyId, draft, previous = previous)
  }
}
