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
package org.openforis.collectone.v2.web.ui.wizard

import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.exporter.toEditorDataset
import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.app.domain.validation.EditorIssue
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator
import org.openforis.collectone.v2.app.domain.validation.SaveToValidator
import org.openforis.collectone.v2.web.data.repository.WizardSessionRepository
import org.openforis.collectone.v2.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.v2.web.domain.model.editor.FormEditingState
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection

/**
 * What the wizard shows when a step can't be left yet: it reveals the step's validation messages
 * and selects the question a Form variant compatibility issue is about.
 */
internal class WizardStepValidationFeedback(private val wizardSession: WizardSessionRepository) {
  /**
   * Reveals inline validation messages for [current] and increments
   * [CreateSurveyWizardSession.validationAttemptCount] so the step UI can re-trigger focus or shake
   * feedback on repeated blocked Next attempts.
   */
  fun flagCurrentStepValidationErrors(current: CreateSurveyWizardStep) {
    when (current) {
      CreateSurveyWizardStep.OVERVIEW ->
        wizardSession.update {
          it.copy(
            showOverviewValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      CreateSurveyWizardStep.MODE_AND_PURPOSE ->
        wizardSession.update {
          it.copy(
            showPurposeValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      CreateSurveyWizardStep.SURVEY_AREA ->
        wizardSession.update {
          it.copy(
            showSurveyAreaValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      CreateSurveyWizardStep.FORM_QUESTIONS -> {
        selectFirstFormVariantIssueQuestion()
        wizardSession.update {
          it.copy(
            showFormQuestionsValidationErrors = true,
            validationAttemptCount = it.validationAttemptCount + 1,
          )
        }
      }
      else -> {}
    }
  }

  /**
   * Selects the first Form and question with a Form variant compatibility issue (`Web` or `Google
   * Earth`) so the organizer immediately sees the offending question when Step 5 or survey saving
   * is blocked.
   */
  fun selectFirstFormVariantIssueQuestion() {
    val draft = wizardSession.draft
    for (formEntry in draft.forms) {
      val issue = formIssues(draft, formEntry).firstOrNull { it.isVariantCompatibilityIssue() }
      if (issue != null) {
        wizardSession.selectSection(SurveyEditorSection.Form(formEntry.key))
        val selectedKey = issue.questionKey?.takeIf { k -> formEntry.form.indexOf(k) >= 0 }
        wizardSession.draftEditing.update { s ->
          val current = s.forms[formEntry.key] ?: FormEditingState()
          val updated =
            current.copy(
              previewTarget = FormPreviewTarget.WEB,
              selectedKey = selectedKey,
              selectedSectionId = null,
            )
          s.copy(forms = s.forms + (formEntry.key to updated))
        }
        return
      }
    }
  }

  /** The first Form variant compatibility issue of [draft]'s Forms, if any. */
  fun firstFormVariantIssue(draft: SurveyEditorDraft): EditorIssue? =
    draft.forms.firstNotNullOfOrNull { formEntry ->
      formIssues(draft, formEntry).firstOrNull { it.isVariantCompatibilityIssue() }
    }

  private fun formIssues(draft: SurveyEditorDraft, entry: SurveyEditorForm): List<EditorIssue> {
    val catalog = draft.datasets.map { it.toEditorDataset(entry.key, draft.forms) }
    return FormEditorValidator.validate(entry.form, catalog) +
      SaveToValidator.validate(entry.form, catalog)
  }

  private fun EditorIssue.isVariantCompatibilityIssue(): Boolean {
    val key = (message as? DomainMessage.Text)?.key
    return key == EditorIssueMessage.GOOGLE_EARTH_INCOMPATIBLE_QUESTION
  }
}
