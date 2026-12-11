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
package org.openforis.collectone.web.ui.surveyeditor

import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.web.domain.model.editor.ActiveSurveyDraft
import org.openforis.collectone.web.domain.model.editor.SurveyDraftEditingSession
import org.openforis.collectone.web.ui.surveyoutcome.SurveyOutcomeCardState

/**
 * Derives the Survey editor shell's [SurveyEditorUiState] from the editing session and its inputs.
 */
internal fun buildShellUiState(
  base: BaseShellInputs,
  libraries: Map<String, OrganizationLibrary>,
  outcome: SurveyOutcomeCardState?,
  panelWidth: Float,
  capabilities: SurveyEditorCapabilities,
  resolveLibraryUseCase: ResolveLibraryUseCase,
): SurveyEditorUiState {
  val active = base.active
  val editing = base.editing
  val activeSurveyId = editing.surveyId?.takeIf { it.isNotBlank() } ?: active.surveyId
  val dataMatchesSession = editing.surveyId == null || editing.surveyId == active.surveyId
  val draft = editing.draft(active)
  val opened = editing.opened(active)
  val hasChanges = draft.copy(nextKeyId = 0) != opened.copy(nextKeyId = 0)
  val lifecycleState =
    if (dataMatchesSession) active.survey?.state ?: SurveyLifecycleState.PUBLISHED
    else SurveyLifecycleState.DRAFT
  val isReadOnly =
    lifecycleState == SurveyLifecycleState.CLOSED || lifecycleState == SurveyLifecycleState.ARCHIVED
  val libraryContext =
    resolveLibraryContextFor(
      details = draft.details,
      organizations = base.organizations,
      email = base.signedInUserEmail,
      libraries = libraries,
      resolveLibraryUseCase = resolveLibraryUseCase,
      canManageLibrary = capabilities.canManageLibrary,
    )
  return SurveyEditorUiState(
    survey =
      SurveyEditorSurveyState(
        surveyId = activeSurveyId,
        opened = opened,
        draft = draft,
        submissionCountByDatasetId =
          active.submissionCounts.takeIf { dataMatchesSession }.orEmpty(),
        lifecycleState = lifecycleState,
        closedAt = active.survey?.closedAt.takeIf { dataMatchesSession },
        canManageSurvey =
          canManageSurveyFor(active, editing, draft, base.signedInUserEmail, base.organizations),
        activity = active.activity.takeIf { dataMatchesSession }.orEmpty(),
      ),
    context =
      SurveyEditorContextState(
        organizations = base.organizations,
        signedInUserEmail = base.signedInUserEmail,
        localPlaces = base.localPlaces.takeUnless { capabilities.hasLiveGeocoder }.orEmpty(),
        library = libraryContext,
        lazyLoadedProperties = capabilities.hasLazyLoadedProperties,
      ),
    session =
      SurveyEditorSessionState(
        isDirty = editing.draft != null && draft != opened,
        isPromptingWorkingCopy = editing.isPromptingWorkingCopy && hasChanges && !isReadOnly,
        isSaving = editing.isSaving,
        section = editing.section,
        sidePanelWidthDp = panelWidth,
        organizationNotice = editing.notice?.toEditorText(),
        outcomeCard = outcome?.takeIf { it.surveyId == activeSurveyId },
        datasetUndoRedo = editing.datasetUndoRedo,
      ),
    sampling =
      SampleGenerationState(
        generation = editing.generation,
        generationErrors = editing.generationErrors.mapValues { (_, err) -> err.toEditorText() },
      ),
  )
}

/**
 * What the editor's session can do, as the ViewModel reads it from its repositories and use cases.
 */
internal data class SurveyEditorCapabilities(
  val canManageLibrary: Boolean,
  val hasLiveGeocoder: Boolean,
  val hasLazyLoadedProperties: Boolean,
)

/**
 * What the shell's UI state is derived from, besides libraries, the outcome card, and the panel
 * width.
 */
internal data class BaseShellInputs(
  val active: ActiveSurveyDraft,
  val editing: SurveyDraftEditingSession,
  val organizations: List<Organization>,
  val signedInUserEmail: String,
  val localPlaces: List<SurveyPlaceItem>,
)
