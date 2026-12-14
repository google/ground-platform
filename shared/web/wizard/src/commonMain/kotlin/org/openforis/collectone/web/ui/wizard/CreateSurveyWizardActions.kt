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

import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.MapLayerImportPlan
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod

/**
 * User intents of the 5-step Survey Creation Wizard (`CreateSurveyWizardPage`), grouped by the part
 * of the wizard that sends them. Implemented by [CreateSurveyWizardViewModel]; page tests pass
 * fakes.
 */
interface CreateSurveyWizardActions :
  WizardSessionActions, WizardOverviewActions, WizardMapFeaturesActions, WizardSharingActions

/** Starting, moving through, and leaving the wizard. */
interface WizardSessionActions {
  /**
   * Starts a wizard session in [defaultOrganizationId] (the organization being browsed, if any), or
   * as a personal survey with no organization when [personal] is `true`. Offers to continue an
   * unfinished survey from an earlier session instead (see
   * [CreateSurveyWizardUiState.isPromptingUnsavedDraft]); otherwise creates a blank survey right
   * away, which the wizard then edits through the Survey editor.
   */
  fun startWizard(defaultOrganizationId: String? = null, personal: Boolean = false)

  /** Goes to [step]; moving forward is refused (and the step's errors shown) while it's invalid. */
  fun selectStep(step: CreateSurveyWizardStep)

  fun nextStep()

  fun previousStep()

  /** Moves on from an optional step without completing it. */
  fun skipStep()

  /**
   * Stores the survey (still a draft) and opens it in the Survey editor where the wizard left it.
   */
  fun openInSurveyEditor()

  /**
   * Stores the survey (still a draft), closes the wizard's Survey editor session, and opens the
   * survey in the Survey editor.
   */
  fun finishWizard()

  /** Deletes the working survey and returns to the survey that was active before. */
  fun cancelWizard()

  /** Dismisses the unsaved draft prompt and continues editing the previous survey draft. */
  fun continueUnsavedDraft() {}

  /** Discards the previous unsaved survey draft and starts a fresh survey creation session. */
  fun discardUnsavedDraft() {}
}

/** Step 1: the survey's title, organization, and how it starts (blank, copied, or imported). */
interface WizardOverviewActions {
  fun updateTitle(title: String)

  fun updateDescription(description: String)

  /**
   * Moves the survey to [organizationId] (or none); stops the default organization being applied.
   */
  fun selectOrganization(organizationId: String?)

  fun selectStartMethod(method: WizardStartMethod)

  fun selectCopySourceSurvey(surveyId: String?)
}

/** Steps 3 and 4: the primary map layer and the primary Form. */
interface WizardMapFeaturesActions {
  /**
   * Chooses where map features come from (drawn in the field or an imported file) and reshapes the
   * primary layer to match.
   */
  fun selectMapFeatureSource(source: WizardMapFeatureSource)

  fun updatePrimaryLayerDisplayName(name: String)

  /** Sets the primary layer's geometry and makes the primary Form's geometry question match. */
  fun updatePrimaryLayerGeometryType(kind: GeometryType)

  fun updatePrimaryLayerFieldCreation(enabled: Boolean)

  /** Imports [plan] as the primary layer, replacing an empty one the wizard created. */
  fun importPrimaryMapLayer(plan: MapLayerImportPlan)

  /**
   * Creates a new Map layer or Data table of [kind] and automatically binds question at
   * [questionIndex] of the wizard's primary Form to it.
   */
  fun createDatasetForChoiceQuestion(questionIndex: Int, kind: DatasetKind)
}

/** Step 6: collector consent. */
interface WizardSharingActions {
  /** Requires collectors to accept a consent statement, starting from a default text. */
  fun updateCollectorConsentRequired(required: Boolean)

  fun updateCollectorConsentText(text: String)
}
