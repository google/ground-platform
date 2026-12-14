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

import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardCareReadiness

/**
 * Evaluates a survey draft's CARE / FAO Indigenous data sovereignty readiness for the Survey
 * Creation Wizard.
 */
class EvaluateWizardCareReadinessUseCase {
  /** Computes [WizardCareReadiness] for [draft] against [library] and [selectedOrganization]. */
  operator fun invoke(
    draft: SurveyEditorDraft,
    library: ResolvedLibrary,
    selectedOrganization: Organization?,
    isCareSovereigntyApplied: Boolean,
    isCollectorConsentRequired: Boolean,
  ): WizardCareReadiness {
    val linkedConceptIds = extractLinkedConceptIds(draft)
    val isCareApplied =
      draft.sharing.policy == SharingPolicy.RESTRICTED &&
        draft.sharing.peerDataVisibility == PeerDataVisibility.OWN_ONLY &&
        (isCareSovereigntyApplied ||
          isCollectorConsentRequired ||
          draft.sharing.collectorConsentRequired ||
          SurveyWizardRules.usesIplcCareDefaults(
            selectedOrganization?.organizationType,
            linkedConceptIds,
          ))

    return WizardCareReadiness(
      hasSelectedPurposes =
        draft.details.purposeIds.any {
          it == SurveyWizardRules.OTHER_PURPOSE_ID || library.purposePack(it) != null
        },
      linkedConceptCount =
        draft.forms.sumOf { entry -> entry.form.questions.count { it.conceptLink != null } },
      careSovereigntyApplied = isCareApplied,
    )
  }

  /** Extracts all dictionary concept IDs linked to questions or dataset properties in [draft]. */
  fun extractLinkedConceptIds(draft: SurveyEditorDraft): Set<String> = buildSet {
    draft.forms.forEach { entry ->
      entry.form.questions.forEach { question -> question.conceptLink?.conceptId?.let(::add) }
    }
    draft.datasets.forEach { dataset ->
      dataset.properties.forEach { property -> property.conceptLink?.conceptId?.let(::add) }
    }
  }
}
