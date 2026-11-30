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
import org.openforis.collectone.v2.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.usecase.EvaluateWizardImpactReadinessUseCase
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModels

/** Step 6 (Sharing): collector consent and CARE data sovereignty defaults. */
internal class WizardSharingStepHandler(
  private val core: CreateSurveyWizardStore,
  private val surveyEditor: SurveyEditorViewModels,
  private val evaluateImpactReadiness: EvaluateWizardImpactReadinessUseCase,
) : WizardSharingActions {
  private val session
    get() = core.session

  private val uiState
    get() = core.uiState

  /**
   * Auto-applies CARE/FPIC data sovereignty defaults (`RESTRICTED` sharing, `OWN_ONLY` peer
   * visibility, and FPIC collector consent) the first time Step 6 (`SHARING`) is reached for an
   * IPLC organization or a survey linked to IPLC/CARE concepts.
   */
  fun maybeApplyCareDefaultsOnSharingStep() {
    if (session.value.isCareSovereigntyApplied) return
    val draft = surveyEditor.uiState.value.draft
    val org = uiState.value.selectedOrganization
    val conceptIds = evaluateImpactReadiness.extractLinkedConceptIds(draft)
    val reason = SurveyWizardRules.careDefaultsReason(org?.organizationType, conceptIds) ?: return
    applyCareSovereigntyDefaults()
    core.update { it.copy(careDefaultsAutoReason = reason, isCareCardExpanded = true) }
  }

  override fun updateCollectorConsentRequired(required: Boolean) {
    val defaultText =
      SurveyWizardRules.collectorConsentNotice(required, session.value.collectorConsentText)
    core.update {
      it.copy(isCollectorConsentRequired = required, collectorConsentText = defaultText)
    }
    surveyEditor.updateSharing { WizardDraftEdits.withCollectorConsent(it, required, defaultText) }
  }

  override fun updateCollectorConsentText(text: String) {
    core.update { it.copy(collectorConsentText = text) }
    surveyEditor.updateSharing { it.copy(collectorConsentText = text) }
  }

  override fun applyCareSovereigntyDefaults() {
    val nextConsentText =
      session.value.collectorConsentText.ifBlank { SurveyWizardRules.DEFAULT_FPIC_CONSENT_TEXT }
    surveyEditor.updateSharing { WizardDraftEdits.careSovereigntySharing(it, nextConsentText) }
    core.update {
      it.copy(
        isCareSovereigntyApplied = true,
        isCollectorConsentRequired = true,
        collectorConsentText = nextConsentText,
        careDefaultsAutoReason = null,
      )
    }
  }

  override fun setCareCardExpanded(expanded: Boolean) {
    core.update { it.copy(isCareCardExpanded = expanded) }
  }
}
