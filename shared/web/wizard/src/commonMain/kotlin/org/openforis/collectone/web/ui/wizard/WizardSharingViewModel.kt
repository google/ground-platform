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
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.data.repository.WizardSessionRepository
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.web.domain.usecase.EvaluateWizardImpactReadinessUseCase

/** Step 6 (Sharing) ViewModel: collector consent and CARE data sovereignty defaults. */
class WizardSharingViewModel
internal constructor(
  private val wizardSession: WizardSessionRepository,
  private val evaluateImpactReadiness: EvaluateWizardImpactReadinessUseCase =
    EvaluateWizardImpactReadinessUseCase(),
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), WizardSharingActions {
  private val session
    get() = wizardSession.session

  private val uiState
    get() = wizardSession.uiState

  init {
    viewModelScope.launch {
      session
        .map { it.progress.step }
        .distinctUntilChanged()
        .filter { it == CreateSurveyWizardStep.SHARING }
        .collect { maybeApplyCareDefaultsOnSharingStep() }
    }
  }

  private fun maybeApplyCareDefaultsOnSharingStep() {
    if (session.value.sharing.isCareSovereigntyApplied) return
    val draft = wizardSession.draft
    val org = uiState.value.overview.selectedOrganization
    val conceptIds = evaluateImpactReadiness.extractLinkedConceptIds(draft)
    val reason = SurveyWizardRules.careDefaultsReason(org?.organizationType, conceptIds) ?: return
    applyCareSovereigntyDefaults()
    wizardSession.update {
      it.copy(sharing = it.sharing.copy(careDefaultsAutoReason = reason, isCareCardExpanded = true))
    }
  }

  override fun updateCollectorConsentRequired(required: Boolean) {
    val defaultText =
      SurveyWizardRules.collectorConsentNotice(required, session.value.sharing.collectorConsentText)
    wizardSession.update {
      it.copy(
        sharing =
          it.sharing.copy(isCollectorConsentRequired = required, collectorConsentText = defaultText)
      )
    }
    wizardSession.editDraft {
      it.copy(sharing = WizardDraftEdits.withCollectorConsent(it.sharing, required, defaultText))
    }
  }

  override fun updateCollectorConsentText(text: String) {
    wizardSession.update { it.copy(sharing = it.sharing.copy(collectorConsentText = text)) }
    wizardSession.editDraft { it.copy(sharing = it.sharing.copy(collectorConsentText = text)) }
  }

  override fun applyCareSovereigntyDefaults() {
    val nextConsentText =
      session.value.sharing.collectorConsentText.ifBlank {
        SurveyWizardRules.DEFAULT_FPIC_CONSENT_TEXT
      }
    wizardSession.editDraft {
      it.copy(sharing = WizardDraftEdits.careSovereigntySharing(it.sharing, nextConsentText))
    }
    wizardSession.update {
      it.copy(
        sharing =
          it.sharing.copy(
            isCareSovereigntyApplied = true,
            isCollectorConsentRequired = true,
            collectorConsentText = nextConsentText,
            careDefaultsAutoReason = null,
          )
      )
    }
  }

  override fun setCareCardExpanded(expanded: Boolean) {
    wizardSession.update { it.copy(sharing = it.sharing.copy(isCareCardExpanded = expanded)) }
  }
}
