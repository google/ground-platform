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

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.PlaceRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorFormTemplates
import org.openforis.collectone.app.domain.model.editor.FormIds
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.repository.LibraryRepository
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.repository.SurveyContent
import org.openforis.collectone.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.testing.FakeClock
import org.openforis.collectone.core.sampling.SamplingEngine
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.domain.usecase.GenerateSamplePlotsUseCase
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.FormEditorViewModel
import org.openforis.collectone.web.ui.formeditor.FormEditorViewModels
import org.openforis.collectone.web.ui.text.EditorDefaultNames

/**
 * [SurveyEditorRepository] over an in-memory draft, for Survey editor tests that start from a
 * hand-authored draft rather than the seeded store. Every survey ID shares the one draft; saving
 * replaces it and records the call in [saved].
 */
class FakeSurveyEditorRepository(
  initial: SurveyEditorDraft,
  initialWorkingCopy: SurveyEditorDraft? = null,
) : SurveyEditorRepository {
  val drafts = MutableStateFlow(initial)
  val workingCopyDrafts = MutableStateFlow(initialWorkingCopy)
  val saved = mutableListOf<Pair<SurveyEditorDraft, SurveyEditorDraft?>>()
  val autosaved = mutableListOf<Pair<String, SurveyEditorDraft>>()

  override suspend fun getDraft(surveyId: String): SurveyEditorDraft = drafts.value

  override fun observeDraft(surveyId: String): Flow<SurveyEditorDraft> = drafts

  override suspend fun getWorkingCopyDraft(surveyId: String): SurveyEditorDraft? =
    workingCopyDrafts.value?.takeIf {
      it.copy(nextKeyId = 0) != drafts.value.copy(nextKeyId = 0)
    }

  override fun observeWorkingCopyDraft(surveyId: String): Flow<SurveyEditorDraft?> =
    combine(workingCopyDrafts, drafts) { workingCopy, savedDraft ->
      workingCopy?.takeIf { it.copy(nextKeyId = 0) != savedDraft.copy(nextKeyId = 0) }
    }

  override suspend fun saveDraft(
    surveyId: String,
    draft: SurveyEditorDraft,
    previous: SurveyEditorDraft?,
  ) {
    saved += draft to previous
    drafts.update { draft }
    workingCopyDrafts.value = null
  }

  override suspend fun autosaveDraft(surveyId: String, draft: SurveyEditorDraft) {
    autosaved += surveyId to draft
    val hasChanges = draft.copy(nextKeyId = 0) != drafts.value.copy(nextKeyId = 0)
    workingCopyDrafts.value = draft.takeIf { hasChanges }
  }

  override suspend fun discardWorkingCopy(surveyId: String) {
    workingCopyDrafts.value = null
  }

  override suspend fun saveSharing(
    surveyId: String,
    sharing: org.openforis.collectone.app.domain.model.editor.SharingSettings,
  ) {
    drafts.update { it.copy(sharing = sharing) }
    workingCopyDrafts.update { it?.copy(sharing = sharing) }
  }
}

/**
 * A Survey editor over [draft] (by default the sample survey) backed by an empty store, with a
 * [FakeSurveyEditorRepository]. Build it outside `runNow`, like other ViewModel fixtures.
 */
fun surveyEditorViewModel(
  draft: SurveyEditorDraft = SurveyEditorSamples.draft(),
  store: LocalStore = InMemoryLocalStore(),
  editorRepository: SurveyEditorRepository = FakeSurveyEditorRepository(draft),
  surveyRepository: SurveyRepository = SurveyRepositoryImpl(store),
  samplingEngine: SamplingEngine? = null,
  yieldBetweenChunks: suspend () -> Unit = {},
  clock: Clock = FakeClock(Instant.parse("2026-01-01T00:00:00Z")),
  settingsRepository: SettingsRepository? = null,
  loadDefaultNames: suspend (languageCode: String) -> EditorDefaultNames = {
    EditorDefaultNames.ENGLISH
  },
): SurveyEditorViewModels {
  val draftEditing =
    org.openforis.collectone.web.data.repository.InMemorySurveyDraftEditingRepository(
      surveyRepository,
      editorRepository,
    )
  return SurveyEditorViewModels.create(
    surveyRepository = surveyRepository,
    surveyEditorRepository = editorRepository,
    organizationRepository = OrganizationRepositoryImpl(store),
    authRepository = AuthRepositoryImpl(),
    placeRepository = PlaceRepositoryImpl(store),
    generateSamplePlots =
      GenerateSamplePlotsUseCase(
        samplingEngine = samplingEngine,
        yieldBetweenChunks = yieldBetweenChunks,
        clock = clock,
      ),
    settingsRepository = settingsRepository,
    loadDefaultNames = loadDefaultNames,
    draftEditing = draftEditing,
  )
}

/** A Survey editor over the seeded store's active survey, through the real repositories. */
fun seededSurveyEditorViewModel(
  store: LocalStore,
  libraryRepository: LibraryRepository? = null,
): SurveyEditorViewModels {
  val surveyRepository = SurveyRepositoryImpl(store)
  val editorRepository = SurveyEditorRepositoryImpl(store)
  val draftEditing =
    org.openforis.collectone.web.data.repository.InMemorySurveyDraftEditingRepository(
      surveyRepository,
      editorRepository,
    )
  return SurveyEditorViewModels.create(
    surveyRepository = surveyRepository,
    surveyEditorRepository = editorRepository,
    organizationRepository = OrganizationRepositoryImpl(store),
    authRepository = AuthRepositoryImpl(),
    placeRepository = PlaceRepositoryImpl(store),
    libraryRepository = libraryRepository,
    draftEditing = draftEditing,
  )
}

/**
 * A standalone Form editor over [form] with [datasets], like the Form editor tests used to build.
 */
fun formEditorViewModel(
  form: EditorForm =
    EditorFormTemplates.blank(formId = FormIds.newFormId(), title = "Untitled form"),
  datasets: List<EditorDataset> = emptyList(),
  library: org.openforis.collectone.web.ui.formeditor.FormLibraryContext =
    org.openforis.collectone.web.ui.formeditor.FormLibraryContext(),
): FormEditorViewModels =
  FormEditorViewModels.standalone(
    initialForm = form,
    datasets = datasets,
    library = library,
  )

/** The current UI state, for assertions. */
val SurveyEditorViewModel.ui: SurveyEditorUiState
  get() = uiState.value

/** The current UI state of the Survey editor shell, for assertions. */
val SurveyEditorViewModels.ui: SurveyEditorUiState
  get() = editor.uiState.value

/** The current UI state, for assertions. */
val FormEditorViewModel.ui: FormEditorUiState
  get() = uiState.value

/** The current UI state of the Form editor shell, for assertions. */
val FormEditorViewModels.ui: FormEditorUiState
  get() = editor.uiState.value

/**
 * A [SurveyRepository] whose active survey's entities are replaced by [entities], so tests can
 * simulate submissions on Map layer features without seeding the store.
 */
class EntitiesOverrideSurveyRepository(
  private val delegate: SurveyRepository,
  private val entities: StateFlow<List<GeospatialEntityItem>>,
) : SurveyRepository by delegate {
  override fun observeSurveyContent(surveyId: String): Flow<SurveyContent> =
    combine(delegate.observeSurveyContent(surveyId), entities) { content, overrides ->
      content.copy(entities = overrides)
    }
}

/** A minimal map feature of [datasetId] with [submissionCount] submissions. */
fun fakeEntityWithSubmissions(
  datasetId: String,
  submissionCount: Int,
): GeospatialEntityItem =
  GeospatialEntityItem(
    id = "$datasetId-1",
    label = "Feature",
    datasetId = datasetId,
    datasetName = datasetId,
    layerId = datasetId,
    geoId = "",
    geometry = Geometry.Point(LatLng(-0.4198, 36.9512)),
    areaHectares = 0.0,
    perimeterMeters = 0,
    colorArgb = 0xFF000000,
    properties = emptyMap(),
    submissions =
      List(submissionCount) { i ->
        SubmissionPreviewItem(
          id = "s$i",
          formId = "f",
          formTitle = "Form",
          formVersion = "1",
          collectorName = "",
          collectorEmail = "",
          fields = emptyList(),
        )
      },
  )
