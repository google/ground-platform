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
package org.openforis.collectone.web.ui.wizard

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.data.repository.WizardSessionRepository
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod

/** Step 1 (Overview) ViewModel: title, description, organization, and how the survey starts. */
class WizardOverviewViewModel
internal constructor(
  private val wizardSession: WizardSessionRepository,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), WizardOverviewActions {
  private val session
    get() = wizardSession.session

  override fun updateTitle(title: String) {
    wizardSession.update {
      it.copy(
        start = it.start.copy(title = title),
        validation = it.validation.copy(showOverviewValidationErrors = true),
      )
    }
    wizardSession.editDraft { it.copy(details = it.details.copy(title = title)) }
  }

  override fun updateDescription(description: String) {
    wizardSession.editDraft { it.copy(details = it.details.copy(description = description)) }
  }

  override fun selectOrganization(organizationId: String?) {
    wizardSession.cancelDefaultOrganizationJob()
    wizardSession.update { it.copy(start = it.start.copy(isOrganizationChosen = true)) }
    wizardSession.applyOrganization(organizationId)
  }

  override fun selectStartMethod(method: WizardStartMethod) {
    wizardSession.update {
      it.copy(
        start = it.start.copy(startMethod = method),
        progress = it.progress.copy(importErrorMessage = null),
      )
    }
  }

  override fun selectCopySourceSurvey(surveyId: String?) {
    wizardSession.update { it.copy(start = it.start.copy(copySourceSurveyId = surveyId)) }
  }
}
