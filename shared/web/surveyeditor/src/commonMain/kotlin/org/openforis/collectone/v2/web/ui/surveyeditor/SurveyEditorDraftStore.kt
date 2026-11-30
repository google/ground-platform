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

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.ImpactEvent
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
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
import org.openforis.collectone.v2.web.domain.model.editor.SuggestedGridSpacing
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorMutation
import org.openforis.collectone.v2.web.domain.model.editor.SurveyUndoRedoStack
import org.openforis.collectone.v2.web.domain.usecase.DeleteSurveyUseCase
import org.openforis.collectone.v2.web.domain.usecase.GenerateSamplePlotsUseCase
import org.openforis.collectone.v2.web.domain.usecase.GetRestorableWorkingCopyUseCase
import org.openforis.collectone.v2.web.domain.usecase.ImportFormIntoDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.InviteCollaboratorUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.SaveSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.SurveyLifecycleUseCase
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorViewModel
import org.openforis.collectone.v2.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.v2.web.ui.surveyoutcome.SurveyOutcomeCardHolder
import org.openforis.collectone.v2.web.ui.surveyoutcome.SurveyOutcomeCardState
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames
import org.openforis.collectone.v2.web.ui.text.loadEditorDefaultNames

/**
 * What a Survey editor is built from: the repositories and use cases it reads and writes through.
 */
internal class SurveyEditorDependencies(
  val surveyRepository: SurveyRepository,
  val surveyEditorRepository: SurveyEditorRepository,
  val organizationRepository: OrganizationRepository,
  val authRepository: AuthRepository,
  val placeRepository: PlaceRepository,
  val generateSamplePlots: GenerateSamplePlotsUseCase = GenerateSamplePlotsUseCase(),
  val inviteCollaboratorUseCase: InviteCollaboratorUseCase = InviteCollaboratorUseCase(),
  val libraryRepository: LibraryRepository? = null,
  val manageLibraryUseCase: ManageLibraryUseCase? = null,
  val resolveLibraryUseCase: ResolveLibraryUseCase = ResolveLibraryUseCase(),
  val surveyLifecycle: SurveyLifecycleUseCase? = null,
  val impactEventRepository: ImpactEventRepository? = null,
  val entityTableRepository: EntityTableRepository? = null,
  val settingsRepository: SettingsRepository? = null,
  val loadDefaultNames: suspend (languageCode: String) -> EditorDefaultNames =
    ::loadEditorDefaultNames,
) {
  /** Adds an imported Form to the draft. */
  val importFormIntoDraft = ImportFormIntoDraftUseCase()

  /** Checks a draft's design against its quota limits and saves it. */
  val saveSurveyDraft = SaveSurveyDraftUseCase(surveyEditorRepository)

  /** Deletes the survey. */
  val deleteSurvey = DeleteSurveyUseCase(surveyRepository, surveyEditorRepository)

  /** Finds the survey's unsaved edits worth offering to continue. */
  val getRestorableWorkingCopy = GetRestorableWorkingCopyUseCase(surveyEditorRepository)
}

/**
 * The survey draft being edited and what the editor reads about the active survey.
 *
 * The survey's draft comes from [SurveyEditorRepository.observeDraft]. Until the first edit the
 * editor shows that live draft; the first edit freezes a copy as the opened snapshot and the draft
 * under edit, which are compared for unpublished changes. Every change of the draft goes through
 * [edit] (or [editForForm], [editForDataset], which also record it for undo), and the screen state
 * ([uiState]) is derived from the result. [draftSession] is this store as the action handlers see
 * it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SurveyEditorDraftStore(
  deps: SurveyEditorDependencies,
  private val scope: CoroutineScope,
  /** The "What happened with this data?" card, shown in the screen state. */
  private val outcomeCard: SurveyOutcomeCardHolder,
  /** Records a draft change on Form `formKey`'s undo stack (before, after). */
  private val recordFormMutation: (String, SurveyEditorDraft, SurveyEditorDraft) -> Unit,
) {
  private val surveyRepository = deps.surveyRepository
  private val surveyEditorRepository = deps.surveyEditorRepository
  private val organizationRepository = deps.organizationRepository
  private val authRepository = deps.authRepository
  private val placeRepository = deps.placeRepository
  private val libraryRepository = deps.libraryRepository
  private val manageLibraryUseCase = deps.manageLibraryUseCase
  private val resolveLibraryUseCase = deps.resolveLibraryUseCase
  private val impactEventRepository = deps.impactEventRepository
  private val entityTableRepository = deps.entityTableRepository

  val data: StateFlow<SurveyEditorData> =
    combine(
        surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
          combine(
            surveyEditorRepository.observeDraft(id),
            surveyEditorRepository.observeWorkingCopyDraft(id),
            surveyRepository.observeSurveyContent(id).map { content ->
              content.entities
                .groupBy { it.datasetId }
                .mapValues { (_, entities) -> entities.sumOf { it.submissions.size } }
            },
            surveyRepository.observeSurveys().map { surveys ->
              surveys.firstOrNull { it.id == id }
            },
            impactEventRepository?.observeEvents()?.map { events ->
              events.filter { it.surveyId == id }.sortedByDescending { it.occurredAt }
            } ?: flowOf(emptyList()),
          ) { draft, workingCopy, counts, survey, activity ->
            ActiveSurvey(id, draft, workingCopy, counts, survey, activity)
          }
        },
        organizationRepository.observeOrganizations(),
        authRepository.observeSession(),
        placeRepository.observeLocalPlaces(),
        libraryRepository?.observeLibraries() ?: flowOf(emptyMap()),
      ) { active, organizations, auth, places, libraries ->
        SurveyEditorData(
          surveyId = active.surveyId,
          liveDraft = active.draft,
          workingCopyDraft = active.workingCopyDraft,
          organizations = organizations,
          signedInUserEmail = auth.profile.email,
          localPlaces = places,
          submissionCountByDatasetId = active.submissionCounts,
          libraries = libraries,
          survey = active.survey,
          activity = active.activity,
        )
      }
      .stateIn(scope, SharingStarted.Eagerly, SurveyEditorData())

  /** What the editor reads about the active survey. */
  data class ActiveSurvey(
    val surveyId: String,
    val draft: SurveyEditorDraft,
    val workingCopyDraft: SurveyEditorDraft?,
    val submissionCounts: Map<String, Int>,
    val survey: SurveyPreviewItem?,
    val activity: List<ImpactEvent>,
  )

  private val mutableSession = MutableStateFlow(SurveyEditorSession())

  /** The session state, which only [update] replaces. */
  val session: StateFlow<SurveyEditorSession> = mutableSession.asStateFlow()

  /** Replaces the session state with [transform] of it. */
  fun update(transform: (SurveyEditorSession) -> SurveyEditorSession) =
    mutableSession.update(transform)

  /** The library and dictionary writes the Form editors request; see [SurveyLibraryHandler]. */
  val libraryHandler =
    SurveyLibraryHandler(
      manageLibraryUseCase,
      resolveLibraryUseCase,
      scope,
      libraries = { data.value.libraries },
      libraryContext = { libraryContext.value },
    )

  /** The editor's screen state; see [buildSurveyEditorUiState]. */
  val uiState: StateFlow<SurveyEditorUiState> =
    combine(data, session, outcomeCard.card, ::buildUiState)
      .stateIn(scope, SharingStarted.Eagerly, SurveyEditorUiState())

  /** The dictionary the Form editors link questions to: the survey's resolved library. */
  val libraryContext: StateFlow<FormLibraryContext> =
    uiState
      .map { it.library }
      .distinctUntilChanged()
      .stateIn(scope, SharingStarted.Eagerly, uiState.value.library)

  init {
    // New items are named in the display language of the user's settings, whenever it changes.
    deps.settingsRepository?.let { settings ->
      scope.launch {
        settings
          .observeUserSettings()
          .map { it.language }
          .distinctUntilChanged()
          .collectLatest { language ->
            val names = deps.loadDefaultNames(language)
            mutableSession.update { it.copy(defaultNames = names) }
          }
      }
    }
  }

  /** Starting names of new items, in the display language of the user's settings. */
  val defaultNames: EditorDefaultNames
    get() = session.value.defaultNames

  /** The editing session as the action handlers below see it. */
  val draftSession =
    object : SurveyDraftSession {
      override val uiState: SurveyEditorUiState
        get() = this@SurveyEditorDraftStore.uiState.value

      override val draft: SurveyEditorDraft
        get() = this@SurveyEditorDraftStore.draft

      override val section: SurveyEditorSection
        get() = session.value.section

      override fun edit(block: SurveyDraftEdits.() -> Unit) =
        this@SurveyEditorDraftStore.edit(block)

      override fun editForForm(formKey: String, block: SurveyDraftEdits.() -> Unit) =
        this@SurveyEditorDraftStore.editForForm(formKey, block)

      override fun editForDataset(datasetKey: String, block: SurveyDraftEdits.() -> Unit) =
        this@SurveyEditorDraftStore.editForDataset(datasetKey, block)
    }

  fun buildUiState(
    data: SurveyEditorData,
    session: SurveyEditorSession,
    outcomeCard: SurveyOutcomeCardState?,
  ): SurveyEditorUiState =
    buildSurveyEditorUiState(
      data,
      session,
      outcomeCard,
      hasLiveGeocoder = placeRepository.hasLiveGeocoder,
      libraryContextFor = libraryHandler::contextFor,
      lazyLoadedProperties = entityTableRepository?.isLazyLoadingEnabled == true,
    )

  /**
   * The survey being edited: the session's, or the store's active survey before the session has
   * one.
   */
  val activeSessionSurveyId: String
    get() = session.value.surveyId?.takeIf { it.isNotBlank() } ?: data.value.surveyId

  /** The draft under edit, or the live draft until the first edit. */
  val draft: SurveyEditorDraft
    get() =
      session.value
        .takeIf {
          it.draft != null && (it.surveyId == data.value.surveyId || it.surveyId != null)
        }
        ?.draft ?: data.value.liveDraft

  /** The draft the edits started from, or the live draft until the first edit. */
  val opened: SurveyEditorDraft
    get() =
      session.value
        .takeIf {
          it.opened != null && (it.surveyId == data.value.surveyId || it.surveyId != null)
        }
        ?.opened ?: data.value.liveDraft

  // --- Draft edits ---

  /**
   * Applies [block] to a working copy of the draft and stores the result as the edited draft,
   * freezing the opened snapshot on the first edit. A block that changes nothing leaves the session
   * as it is. Ignored while the survey is closed or archived.
   */
  fun edit(block: SurveyDraftEdits.() -> Unit) {
    if (uiState.value.isReadOnly) return
    val current = session.value
    val before = draft
    val openedBefore = opened
    val edits =
      SurveyDraftEdits(before, current.section, current.organizationNotice, defaultNames)
        .apply(block)
    val edited = edits.toDraft()
    val after = if (edited == before) edited else SuggestedGridSpacing.applyTo(before, edited)
    if (
      after == before &&
        edits.section == current.section &&
        edits.organizationNotice == current.organizationNotice
    ) {
      return
    }
    mutableSession.update {
      it.copy(
        surveyId = activeSessionSurveyId,
        opened = openedBefore,
        draft = after,
        isPromptingWorkingCopy = false,
        section = edits.section,
        organizationNotice = edits.organizationNotice,
      )
    }
  }

  /**
   * Runs [edit] and records the resulting survey draft mutation on [formKey]'s
   * [FormEditorViewModel] so that Form-scoped actions handled at the Survey editor level can be
   * undone and redone.
   */
  fun editForForm(formKey: String, block: SurveyDraftEdits.() -> Unit) {
    val before = draft
    edit(block)
    val after = draft
    if (after != before && after.forms.any { it.key == formKey }) {
      recordFormMutation(formKey, before, after)
    }
  }

  /**
   * Runs [edit] and records the resulting survey draft mutation on dataset [datasetKey]'s undo/redo
   * stack so schema, table, and map edits can be undone and redone.
   */
  fun editForDataset(datasetKey: String, block: SurveyDraftEdits.() -> Unit) {
    val before = draft
    edit(block)
    val after = draft
    val mutation = SurveyEditorMutation.between(before, after) ?: return
    if (after.datasets.none { it.key == datasetKey }) return
    mutableSession.update { s ->
      val stack = s.datasetUndoRedo[datasetKey] ?: SurveyUndoRedoStack()
      s.copy(datasetUndoRedo = s.datasetUndoRedo + (datasetKey to stack.record(mutation)))
    }
  }

  fun rewindDataset(key: String, toUndo: Boolean) {
    if (uiState.value.isReadOnly) return
    val currentDraft = draft
    val stack = session.value.datasetUndoRedo[key] ?: return
    val transition = (if (toUndo) stack.undo(currentDraft) else stack.redo(currentDraft)) ?: return
    val openedBefore = opened
    mutableSession.update { s ->
      s.copy(
        surveyId = activeSessionSurveyId,
        opened = openedBefore,
        draft = transition.draft,
        isPromptingWorkingCopy = false,
        datasetUndoRedo = s.datasetUndoRedo + (key to transition.stack),
      )
    }
  }

  /**
   * Stores [after], a whole survey draft restored by a Form editor's undo or redo, as the edited
   * draft. Unlike [edit] it applies no derivations (such as suggested grid spacing): the draft was
   * already derived when it was first recorded.
   */
  fun applyFormUndoRedoDraft(after: SurveyEditorDraft) {
    if (uiState.value.isReadOnly) return
    val openedBefore = opened
    mutableSession.update {
      it.copy(
        surveyId = activeSessionSurveyId,
        opened = openedBefore,
        draft = after,
        isPromptingWorkingCopy = false,
      )
    }
  }

  /** Replaces the working draft in the current session, freezing [opened] on the first edit. */
  fun replaceWorkingDraft(
    transform: (SurveyEditorDraft) -> SurveyEditorDraft,
    section: SurveyEditorSection? = null,
  ) {
    if (uiState.value.isReadOnly) return
    val before = draft
    val openedBefore = opened
    val after = SuggestedGridSpacing.applyTo(before, transform(before))
    mutableSession.update {
      it.copy(
        surveyId = activeSessionSurveyId,
        opened = openedBefore,
        draft = after,
        isPromptingWorkingCopy = false,
        section = section ?: it.section,
      )
    }
  }
}
