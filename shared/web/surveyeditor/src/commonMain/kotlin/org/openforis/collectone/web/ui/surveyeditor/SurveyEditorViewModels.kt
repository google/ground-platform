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

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.job
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.repository.AuthRepository
import org.openforis.collectone.app.domain.repository.EntityTableRepository
import org.openforis.collectone.app.domain.repository.LibraryRepository
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.domain.repository.PlaceRepository
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.domain.usecase.DraftSamplePlotGenerator
import org.openforis.collectone.web.domain.usecase.GenerateSamplePlotsUseCase
import org.openforis.collectone.web.domain.usecase.InviteCollaboratorUseCase
import org.openforis.collectone.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.web.domain.usecase.SurveyLifecycleUseCase
import org.openforis.collectone.web.ui.surveyeditor.sampling.SampleGenerationOutcome
import org.openforis.collectone.web.ui.surveyoutcome.SurveyOutcomeActions
import org.openforis.collectone.web.ui.text.EditorDefaultNames
import org.openforis.collectone.web.ui.text.loadEditorDefaultNames

/**
 * Bundles the Survey editor's split ViewModels over a shared [SurveyDraftEditingRepository] so
 * screens and tests can wire them together without a monolithic ViewModel.
 */
data class SurveyEditorViewModels(
  val editor: SurveyEditorViewModel,
  val details: SurveyDetailsViewModel,
  val sharing: SurveySharingViewModel,
  val datasets: SurveyDatasetsViewModel,
  val forms: SurveyFormsViewModel,
) :
  SurveyEditorActions,
  SurveyNavigationActions by editor,
  SurveyLifecycleActions by editor,
  SurveyDetailsActions by details,
  SharingActions by sharing,
  FormCatalogActions by forms,
  PurposeActions by details,
  FormDatasetLinkActions by forms,
  DatasetActions by datasets,
  SamplePlotActions by datasets,
  PlotReviewActions by datasets,
  SurveyOutcomeActions by editor {
  val uiState: StateFlow<SurveyEditorUiState>
    get() = editor.uiState

  val events: Flow<SurveyEditorEvent>
    get() = editor.events

  fun reset() = editor.reset()

  fun openSurveyDraft(
    surveyId: String,
    initialDraft: SurveyEditorDraft,
    opened: SurveyEditorDraft = initialDraft,
  ) = editor.openSurveyDraft(surveyId, initialDraft, opened)

  fun replaceWorkingDraft(
    transform: (SurveyEditorDraft) -> SurveyEditorDraft,
    section: SurveyEditorSection? = null,
  ) = editor.replaceWorkingDraft(transform, section)

  suspend fun saveWorkingDraftNow(): SurveyEditorDraft? = editor.saveWorkingDraftNow()

  fun updateForm(formKey: String, transform: (EditorForm) -> EditorForm) =
    editor.updateForm(formKey, transform)

  fun syncDatasetsLinkedToForm(formKey: String) = editor.syncDatasetsLinkedToForm(formKey)

  suspend fun generateSample(datasetKey: String): SampleGenerationOutcome =
    datasets.generateSample(datasetKey)

  suspend fun regenerateSample(datasetKey: String): SampleGenerationOutcome =
    datasets.regenerateSample(datasetKey)

  /** Cancels the coroutine scopes owned by every ViewModel in this bundle. */
  fun dispose() {
    editor.dispose()
    details.close()
    sharing.close()
    datasets.close()
    forms.close()
  }

  companion object {
    /** Creates the full set of Survey editor ViewModels over one shared [draftEditing] holder. */
    fun create(
      surveyRepository: SurveyRepository,
      surveyEditorRepository: SurveyEditorRepository,
      organizationRepository: OrganizationRepository,
      authRepository: AuthRepository,
      placeRepository: PlaceRepository,
      generateSamplePlots: GenerateSamplePlotsUseCase = GenerateSamplePlotsUseCase(),
      inviteCollaboratorUseCase: InviteCollaboratorUseCase = InviteCollaboratorUseCase(),
      dispatcher: CoroutineDispatcher = ViewModelDispatcher,
      libraryRepository: LibraryRepository? = null,
      manageLibraryUseCase: ManageLibraryUseCase? = libraryRepository?.let(::ManageLibraryUseCase),
      resolveLibraryUseCase: ResolveLibraryUseCase = ResolveLibraryUseCase(),
      surveyLifecycle: SurveyLifecycleUseCase? = null,
      entityTableRepository: EntityTableRepository? = null,
      settingsRepository: SettingsRepository? = null,
      loadDefaultNames: suspend (languageCode: String) -> EditorDefaultNames =
        ::loadEditorDefaultNames,
      draftEditing: SurveyDraftEditingRepository,
      coroutineScope: CoroutineScope = viewModelScopeOn(dispatcher),
      sampleGenerator: DraftSamplePlotGenerator =
        DraftSamplePlotGenerator(
          draftEditing,
          generateSamplePlots,
          organizationRepository,
          viewModelScopeOn(dispatcher, parent = coroutineScope.coroutineContext.job),
        ),
    ): SurveyEditorViewModels {
      return SurveyEditorViewModels(
        editor =
          SurveyEditorViewModel(
            surveyRepository = surveyRepository,
            surveyEditorRepository = surveyEditorRepository,
            organizationRepository = organizationRepository,
            authRepository = authRepository,
            placeRepository = placeRepository,
            draftEditing = draftEditing,
            generateSamplePlots = generateSamplePlots,
            dispatcher = dispatcher,
            libraryRepository = libraryRepository,
            manageLibraryUseCase = manageLibraryUseCase,
            resolveLibraryUseCase = resolveLibraryUseCase,
            surveyLifecycle = surveyLifecycle,
            entityTableRepository = entityTableRepository,
            settingsRepository = settingsRepository,
            loadDefaultNames = loadDefaultNames,
            scope = coroutineScope,
            sampleGenerator = sampleGenerator,
          ),
        details =
          SurveyDetailsViewModel(
            draftEditing = draftEditing,
            organizationRepository = organizationRepository,
            authRepository = authRepository,
            placeRepository = placeRepository,
            libraryRepository = libraryRepository,
            settingsRepository = settingsRepository,
            loadDefaultNames = loadDefaultNames,
            coroutineScope = coroutineScope,
          ),
        sharing =
          SurveySharingViewModel(
            draftEditing = draftEditing,
            organizationRepository = organizationRepository,
            authRepository = authRepository,
            surveyEditorRepository = surveyEditorRepository,
            inviteCollaboratorUseCase = inviteCollaboratorUseCase,
            coroutineScope = coroutineScope,
          ),
        datasets =
          SurveyDatasetsViewModel(
            draftEditing = draftEditing,
            sampleGenerator = sampleGenerator,
            generateSamplePlots = generateSamplePlots,
            entityTableRepository = entityTableRepository,
            settingsRepository = settingsRepository,
            loadDefaultNames = loadDefaultNames,
            coroutineScope = coroutineScope,
          ),
        forms =
          SurveyFormsViewModel(
            draftEditing = draftEditing,
            organizationRepository = organizationRepository,
            authRepository = authRepository,
            libraryRepository = libraryRepository,
            settingsRepository = settingsRepository,
            loadDefaultNames = loadDefaultNames,
            coroutineScope = coroutineScope,
          ),
      )
    }
  }
}
