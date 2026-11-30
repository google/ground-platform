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
package org.openforis.collectone.v2.web.ui.surveyeditor

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.EntityTableRepository
import org.openforis.collectone.v2.app.domain.repository.ImpactEventRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.PlaceRepository
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.data.repository.InMemorySurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.usecase.DraftSamplePlotGenerator
import org.openforis.collectone.v2.web.domain.usecase.GenerateSamplePlotsUseCase
import org.openforis.collectone.v2.web.domain.usecase.InviteCollaboratorUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.SurveyLifecycleUseCase
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorViewModel
import org.openforis.collectone.v2.web.ui.surveyoutcome.SurveyOutcomeActions
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames
import org.openforis.collectone.v2.web.ui.text.loadEditorDefaultNames

/**
 * ViewModel of the Survey editor page: survey details, sharing, Forms, Map layers, and Data tables
 * of the active survey, plus the currently selected section.
 *
 * This class only assembles the editor and exposes it. The draft under edit is the
 * [SurveyDraftEditingRepository]'s working copy, which the editor reads and changes through
 * [SurveyEditorDraftStore], where the screen state is; opening, saving, publishing, discarding, and
 * the survey's lifecycle are [SurveyEditorLifecycleHandler]'s; the other intents are implemented by
 * handlers that change the draft through [SurveyDraftSession]: [SurveyDetailsHandler],
 * [SurveySharingHandler], [SurveyPurposeHandler], [SurveyFormCatalogHandler],
 * [SurveyFormDatasetLinkHandler], [SurveyDatasetHandler], [SurveySamplePlotHandler], and
 * [SurveyPlotReviewHandler]. Form edits go through per-Form [FormEditorViewModel]s ([formEditor]),
 * which write into the same draft.
 */
class SurveyEditorViewModel private constructor(private val parts: SurveyEditorParts) :
  ViewModel(parts.scope),
  SurveyEditorActions,
  SurveyNavigationActions by parts.lifecycle,
  SurveyLifecycleActions by parts.lifecycle,
  SurveyDetailsActions by parts.detailsHandler,
  SharingActions by parts.sharingHandler,
  FormCatalogActions by parts.formCatalogHandler,
  PurposeActions by parts.purposeHandler,
  FormDatasetLinkActions by parts.formDatasetLinkHandler,
  DatasetActions by parts.datasetHandler,
  SamplePlotActions by parts.samplePlotHandler,
  PlotReviewActions by parts.plotReviewHandler,
  SurveyOutcomeActions by parts.outcomeCard {

  constructor(
    surveyRepository: SurveyRepository,
    surveyEditorRepository: SurveyEditorRepository,
    organizationRepository: OrganizationRepository,
    authRepository: AuthRepository,
    placeRepository: PlaceRepository,
    generateSamplePlots: GenerateSamplePlotsUseCase = GenerateSamplePlotsUseCase(),
    inviteCollaboratorUseCase: InviteCollaboratorUseCase = InviteCollaboratorUseCase(),
    dispatcher: CoroutineDispatcher = ViewModelDispatcher,
    /** Organization libraries; the Form editor links questions to their concepts. */
    libraryRepository: LibraryRepository? = null,
    /** Adds concepts to an organization's dictionary from the Form editor (Managers only). */
    manageLibraryUseCase: ManageLibraryUseCase? = libraryRepository?.let(::ManageLibraryUseCase),
    resolveLibraryUseCase: ResolveLibraryUseCase = ResolveLibraryUseCase(),
    /** Closes, archives, and reopens the survey; `null` turns those actions off. */
    surveyLifecycle: SurveyLifecycleUseCase? = null,
    /** "Data was used" events, for the survey's Activity list. */
    impactEventRepository: ImpactEventRepository? = null,
    /** Lazy-loads remote entity table tiles on scroll when lightweight web sync is active. */
    entityTableRepository: EntityTableRepository? = null,
    /**
     * The user's settings, whose display language new questions, datasets, forms, and properties
     * are named in (they're saved as the user's data); `null` names them in English.
     */
    settingsRepository: SettingsRepository? = null,
    /** Loads the names of new items in a language; see [loadEditorDefaultNames]. */
    loadDefaultNames: suspend (languageCode: String) -> EditorDefaultNames =
      ::loadEditorDefaultNames,
    /**
     * The working copy of the survey's draft, which this editor reads and changes. The web session
     * has one, shared with whatever else edits the draft; by default the editor gets its own.
     */
    draftEditing: SurveyDraftEditingRepository =
      InMemorySurveyDraftEditingRepository(
        surveyRepository,
        surveyEditorRepository,
        impactEventRepository,
        CoroutineScope(SupervisorJob() + dispatcher),
      ),
    /**
     * Generates the sample plots of the draft's layers; the web session has one, over the same
     * working copy.
     */
    sampleGenerator: DraftSamplePlotGenerator =
      DraftSamplePlotGenerator(
        draftEditing,
        generateSamplePlots,
        organizationRepository,
        CoroutineScope(SupervisorJob() + dispatcher),
      ),
  ) : this(
    SurveyEditorParts(
      SurveyEditorDependencies(
        draftEditing = draftEditing,
        sampleGenerator = sampleGenerator,
        surveyRepository = surveyRepository,
        surveyEditorRepository = surveyEditorRepository,
        organizationRepository = organizationRepository,
        authRepository = authRepository,
        placeRepository = placeRepository,
        generateSamplePlots = generateSamplePlots,
        inviteCollaboratorUseCase = inviteCollaboratorUseCase,
        libraryRepository = libraryRepository,
        manageLibraryUseCase = manageLibraryUseCase,
        resolveLibraryUseCase = resolveLibraryUseCase,
        surveyLifecycle = surveyLifecycle,
        impactEventRepository = impactEventRepository,
        entityTableRepository = entityTableRepository,
        settingsRepository = settingsRepository,
        loadDefaultNames = loadDefaultNames,
      ),
      viewModelScopeOn(dispatcher),
    )
  )

  /** Outcomes of editor actions that the app shell applies outside this slice. */
  val events: Flow<SurveyEditorEvent> = parts.lifecycle.events

  /** The editor's screen state; see [buildSurveyEditorUiState]. */
  val uiState: StateFlow<SurveyEditorUiState> = parts.store.uiState

  /**
   * Drops the editing session of the active survey without discarding its stored working copy:
   * unsaved edits, the section and panel width, the outcome card, the Form editors, and the cached
   * sample design fingerprints. Called when the app's session is reset.
   */
  fun reset() = parts.lifecycle.reset()

  /**
   * Opens [surveyId] with [initialDraft] immediately in the editor session so callers (such as the
   * Survey Creation Wizard) do not race with asynchronous data emissions. [opened] is the draft the
   * edits started from: the saved draft when [initialDraft] is a restored working copy.
   */
  fun openSurveyDraft(
    surveyId: String,
    initialDraft: SurveyEditorDraft,
    opened: SurveyEditorDraft = initialDraft,
  ) = parts.lifecycle.openSurveyDraft(surveyId, initialDraft, opened)

  /**
   * Replaces the working draft in the current session, freezing the opened one on the first edit.
   */
  fun replaceWorkingDraft(
    transform: (SurveyEditorDraft) -> SurveyEditorDraft,
    section: SurveyEditorSection? = null,
  ) = parts.store.replaceWorkingDraft(transform, section)

  /** Saves the current working draft to the repository without emitting a leave-editor event. */
  suspend fun saveWorkingDraftNow(): SurveyEditorDraft? = parts.lifecycle.saveWorkingDraftNow()

  /**
   * Replaces Form [formKey] with [transform] of it. Datasets linked to the Form follow its
   * questions.
   */
  fun updateForm(formKey: String, transform: (EditorForm) -> EditorForm) =
    parts.store.editForForm(formKey) { updateForm(formKey, transform) }

  /** Synchronizes the schema of all datasets linked to Form [formKey] with its questions. */
  fun syncDatasetsLinkedToForm(formKey: String) =
    parts.store.editForForm(formKey) { syncDatasetsLinkedToForm(formKey) }

  override fun tableRepository(): EntityTableRepository? = parts.entityTableRepository()

  override fun undoDataset(key: String) = parts.store.rewindDataset(key, toUndo = true)

  override fun redoDataset(key: String) = parts.store.rewindDataset(key, toUndo = false)

  /**
   * Fingerprint of generated layer [dataset]'s current inputs (area and design), or `null` if the
   * area isn't available. Cached, so calling it on every recomposition is cheap.
   */
  fun currentInputHash(dataset: EntityDataset): String? =
    parts.samplePlotHandler.currentInputHash(dataset)

  /**
   * Generates the sample plots of layer [datasetKey] from its design, replacing its features.
   *
   * Plots are produced in chunks; between chunks progress is published in
   * [SurveyEditorUiState.generation]. Features are only replaced once generation succeeds, so
   * cancelling ([cancelGeneration]) or a failure leaves the previous plots untouched. Failures are
   * also reported as a dataset issue until the next attempt.
   */
  suspend fun generateSample(datasetKey: String): SampleGenerationOutcome =
    parts.samplePlotHandler.generateSample(datasetKey)

  /** Same as [generateSample]; reads better at call sites that replace existing plots. */
  suspend fun regenerateSample(datasetKey: String): SampleGenerationOutcome =
    parts.samplePlotHandler.regenerateSample(datasetKey)
}
