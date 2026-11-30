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
package org.openforis.collectone.v2.app.ui.datacollection

import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.QuotaAndCostEnforcer
import org.openforis.collectone.v2.app.domain.model.QuotaCheckResult
import org.openforis.collectone.v2.app.domain.model.editor.SurveyAccess

// Pure functions behind DataCollectionViewModel: its screen state, who may collect data, the
// submission quota check, and the workbench's form choice. They read only their arguments, so the
// ViewModel stays a thin state holder and tests call them with plain values.

/**
 * The screen state of data collection, built from the store's [data], the [session], and the PDF
 * export state [pdf]. [webMapDrawing] and [canSharePdfFiles] are passed through unchanged.
 */
internal fun buildDataCollectionUiState(
  data: DataCollectionData,
  session: DataCollectionSession,
  pdf: PdfExportState,
  webMapDrawing: WebMapDrawingHost,
  canSharePdfFiles: Boolean,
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
        selectedEntityId = session.selectedEntityId,
        selectedSubmissionId = session.selectedSubmissionId,
      ),
    openForm =
      OpenFormState(
        activeFormWizardController = session.controller,
        activeDataCollectionEntityId = session.activeEntityId,
        activeDataCollectionFormId = session.activeFormId,
        wasFormLaunchedWithoutEntity = session.wasFormLaunchedWithoutEntity,
        isSubmissionConfirmationShown = session.isSubmissionConfirmationShown,
        isAvailableFormsSheetOpen = session.isAvailableFormsSheetOpen,
        entityRefSelectorViewMode = session.entityRefSelectorViewMode,
        entityRefSearchQuery = session.entityRefSearchQuery,
        entityRefFramingEpoch = session.entityRefFramingEpoch,
        customFormDef = session.customFormDef,
      ),
    webMap =
      WebFormMapState(
        webMapDrawing = webMapDrawing,
        webMapFramingRequest = session.webMapFramingRequest,
        webFormFocusRequest = session.webFormFocusRequest,
      ),
    sharing =
      RecordSharingState(
        activeQrCodeEntityId = session.activeQrCodeEntityId,
        activeSharedPdfSheet = pdf.activeSharedPdfSheet,
        pdfExportMessage = pdf.pdfExportMessage,
        canSharePdfFiles = canSharePdfFiles,
      ),
  )
}

/** The form the workbench's `▶ Test / Launch Form Now` opens; see [chooseTestingFormLaunch]. */
internal sealed interface TestingFormLaunch {
  /** Opens [formId] with no target feature, as from the FAB (map picker). */
  data class FromFab(val formId: String) : TestingFormLaunch

  /** Opens [formId] on the map feature [entityId]. */
  data class ForEntity(val entityId: String, val formId: String) : TestingFormLaunch
}

/**
 * The seeded sample map feature the workbench opens a form on when nothing is selected, so its
 * shortcut shows the same feature every time.
 */
internal const val WORKBENCH_DEFAULT_ENTITY_ID = "0000000a-56d7-5c1d-9457-7457267120a3"

/**
 * The form the workbench's shortcut opens in [ui], or `null` when the survey has no forms. In order
 * of preference: the first enabled form on the selected feature (or [WORKBENCH_DEFAULT_ENTITY_ID],
 * or the first feature); the first enabled form on any feature; a standalone form. A survey without
 * features opens its first form that needs no target, or else its first form.
 */
internal fun chooseTestingFormLaunch(ui: DataCollectionUiState): TestingFormLaunch? {
  val entities = ui.survey.entities
  val forms = ui.survey.forms
  if (entities.isEmpty()) {
    val standaloneForm = forms.firstOrNull { !it.requiresEntity } ?: forms.firstOrNull()
    return standaloneForm?.let { TestingFormLaunch.FromFab(it.id) }
  }
  fun enabledLaunchOn(entity: GeospatialEntityItem?): TestingFormLaunch? = entity?.let { e ->
    ui
      .formsForEntity(e)
      .firstOrNull { ui.isFormButtonEnabled(e, it) }
      ?.let { TestingFormLaunch.ForEntity(e.id, it.id) }
  }
  val currentEntity =
    ui.selectedEntity
      ?: entities.firstOrNull { it.id == WORKBENCH_DEFAULT_ENTITY_ID }
      ?: entities.firstOrNull()
  return enabledLaunchOn(currentEntity)
    ?: entities.firstNotNullOfOrNull { enabledLaunchOn(it) }
    ?: forms.firstOrNull()?.let { TestingFormLaunch.FromFab(it.id) }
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
