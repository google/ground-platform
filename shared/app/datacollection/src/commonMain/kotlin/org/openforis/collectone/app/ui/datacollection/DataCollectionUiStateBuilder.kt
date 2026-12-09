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
package org.openforis.collectone.app.ui.datacollection

import org.openforis.collectone.app.domain.model.QuotaAndCostEnforcer
import org.openforis.collectone.app.domain.model.QuotaCheckResult
import org.openforis.collectone.app.domain.model.editor.SurveyAccess
import org.openforis.collectone.app.domain.repository.SelectionState

// Pure functions behind DataCollectionViewModel: its screen state and the submission quota check.
// They read only their arguments, so the ViewModel stays a thin state holder and tests call them
// with plain values.

/**
 * The screen state of data collection, built from the local data store's [data], the [session], and
 * the shared [selection].
 */
internal fun buildDataCollectionUiState(
  data: DataCollectionData,
  session: DataCollectionSession,
  selection: SelectionState,
): DataCollectionUiState {
  val activeSurvey = data.activeSurvey
  return DataCollectionUiState(
    survey =
      DataCollectionSurveyState(
        activeSurveyId = data.activeSurveyId,
        activeSurveyTitle = activeSurvey?.title.orEmpty(),
        forms = data.content.forms,
        formDefs =
          buildList {
            data.content.config?.primaryForm?.proto?.let(::add)
            data.content.config?.formsById?.values?.forEach { add(it.proto) }
            session.customFormDef?.let(::add)
          },
        entities = data.content.entities,
        mapLayers = data.content.mapLayers,
        standaloneSubmissions = data.content.standaloneSubmissions,
        submissionGeometries = data.content.submissionGeometries,
        collectorName = data.profile.displayName,
        isActiveSurveyPublicData = activeSurvey?.isPublicData == true,
        isActiveSurveyPrivateSubmissions = activeSurvey?.isPrivateSubmissions == true,
        canCollectData =
          SurveyAccess.canCollectData(activeSurvey, data.profile.email, data.organizations),
        pendingCollectorConsent =
          if (session.pendingConsentLaunch != null && activeSurvey != null) {
            CollectorConsentPrompt(
              surveyId = activeSurvey.id,
              surveyTitle = activeSurvey.title,
              isPublicData = activeSurvey.isPublicData,
              customConsentText = activeSurvey.collectorConsentText,
            )
          } else {
            null
          },
      ),
    selection =
      RecordSelectionState(
        selectedEntityId = selection.entityId,
        selectedSubmissionId = selection.submissionId,
      ),
    openForm =
      OpenFormState(
        isFormOpen = session.runnerSnapshot != null,
        formTitle = session.runnerSnapshot?.formTitle.orEmpty(),
        isCurrentStepEntityRef = session.runnerSnapshot?.isCurrentStepEntityRef == true,
        isCurrentStepGeometry = session.runnerSnapshot?.isCurrentStepGeometry == true,
        formGeometryOverlays = session.runnerSnapshot?.formGeometryOverlays.orEmpty(),
        activeDataCollectionEntityId = session.activeEntityId,
        activeDataCollectionFormId = session.activeFormId,
        wasFormLaunchedWithoutEntity = session.wasFormLaunchedWithoutEntity,
        isSubmissionConfirmationShown = session.isSubmissionConfirmationShown,
        isConfirmingDiscard = session.isConfirmingDiscard,
        isAvailableFormsSheetOpen = session.isAvailableFormsSheetOpen,
        entityRefSelectorViewMode = session.entityRefSelectorViewMode,
        entityRefSearchQuery = session.entityRefSearchQuery,
        entityRefFramingEpoch = session.entityRefFramingEpoch,
        customFormDef = session.customFormDef,
      ),
  )
}

/**
 * Checks the quotas of [data]'s active survey before a submission is recorded; see
 * [QuotaAndCostEnforcer.checkCanCollectSubmission]. Unlike [DataCollectionData.activeSurvey], this
 * doesn't fall back to the first survey: `null` when the active survey ID names no survey on the
 * device.
 */
internal fun checkSubmissionQuota(
  data: DataCollectionData,
  activeEntityId: String?,
  wasFormLaunchedWithoutEntity: Boolean,
): QuotaCheckResult? =
  QuotaAndCostEnforcer.checkCanCollectSubmission(
    survey = data.surveys.firstOrNull { it.id == data.activeSurveyId },
    entities = data.content.entities,
    organizations = data.organizations,
    userEmail = data.profile.email,
    activeEntityId = activeEntityId,
    wasFormLaunchedWithoutEntity = wasFormLaunchedWithoutEntity,
  )
