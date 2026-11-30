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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEdit
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEditingSession
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.usecase.DeleteSurveyUseCase
import org.openforis.collectone.v2.web.domain.usecase.DraftSamplePlotGenerator
import org.openforis.collectone.v2.web.domain.usecase.GenerateSamplePlotsUseCase
import org.openforis.collectone.v2.web.domain.usecase.GetRestorableWorkingCopyUseCase
import org.openforis.collectone.v2.web.domain.usecase.ImportFormIntoDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.InviteCollaboratorUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.SaveSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.SurveyDraftSessionUseCase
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
  /** The working copy of the survey's draft, which the editor reads and changes. */
  val draftEditing: SurveyDraftEditingRepository,
  /** Generates the sample plots of the draft's layers. */
  val sampleGenerator: DraftSamplePlotGenerator,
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

  /** Opens, saves, and drops the draft's editing sessions. */
  val sessionUseCase = SurveyDraftSessionUseCase(draftEditing, sampleGenerator, saveSurveyDraft)

  /** Finds the survey's unsaved edits worth offering to continue. */
  val getRestorableWorkingCopy = GetRestorableWorkingCopyUseCase(surveyEditorRepository)
}

/**
 * The Survey editor's view of the draft being edited and what else it reads about the active
 * survey.
 *
 * The draft's working copy is the [SurveyDraftEditingRepository]'s, which other parts of the web
 * console edit too. Every change of the draft goes through [edit] (or [editForForm],
 * [editForDataset], which also record it for undo); the editor's own screen state is [screen]; and
 * the UI state ([uiState]) is derived from both and from what the editor observes ([data]).
 * [draftSession] is this store as the action handlers see it.
 */
internal class SurveyEditorDraftStore(
  deps: SurveyEditorDependencies,
  private val scope: CoroutineScope,
  /** The "What happened with this data?" card, shown in the screen state. */
  private val outcomeCard: SurveyOutcomeCardHolder,
  /** Records a draft change on Form `formKey`'s undo stack (before, after). */
  private val recordFormMutation: (String, SurveyEditorDraft, SurveyEditorDraft) -> Unit,
) {
  private val draftEditing = deps.draftEditing
  private val startDraftSession = deps.sessionUseCase
  private val organizationRepository = deps.organizationRepository
  private val authRepository = deps.authRepository
  private val placeRepository = deps.placeRepository
  private val libraryRepository = deps.libraryRepository
  private val manageLibraryUseCase = deps.manageLibraryUseCase
  private val resolveLibraryUseCase = deps.resolveLibraryUseCase
  private val entityTableRepository = deps.entityTableRepository

  val data: StateFlow<SurveyEditorData> =
    combine(
        draftEditing.activeSurvey,
        organizationRepository.observeOrganizations(),
        authRepository.observeSession(),
        placeRepository.observeLocalPlaces(),
        libraryRepository?.observeLibraries() ?: flowOf(emptyMap()),
      ) { active, organizations, auth, places, libraries ->
        SurveyEditorData(
          surveyId = active.surveyId,
          liveDraft = active.saved,
          workingCopyDraft = active.workingCopy,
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

  /** The draft's editing session, which only [update] and the draft edits below replace. */
  val session: StateFlow<SurveyDraftEditingSession> = draftEditing.session

  /** Replaces the draft's editing session with [transform] of it. */
  fun update(transform: (SurveyDraftEditingSession) -> SurveyDraftEditingSession) =
    draftEditing.update(transform)

  private val mutableScreen = MutableStateFlow(SurveyEditorScreenState())

  /** The editor's own screen state, which only [updateScreen] replaces. */
  val screen: StateFlow<SurveyEditorScreenState> = mutableScreen.asStateFlow()

  /** Replaces the editor's own screen state with [transform] of it. */
  fun updateScreen(transform: (SurveyEditorScreenState) -> SurveyEditorScreenState) =
    mutableScreen.update(transform)

  /**
   * Starts a new editing session for [surveyId], on [draft] (edited from [opened]) when given,
   * keeping only what isn't about the survey being edited (the names of new items).
   */
  fun startOver(
    surveyId: String?,
    opened: SurveyEditorDraft? = null,
    draft: SurveyEditorDraft? = null,
    isPromptingWorkingCopy: Boolean = false,
  ) {
    startDraftSession.start(surveyId, opened, draft, isPromptingWorkingCopy)
    resetScreen()
  }

  /** Puts the editor's own screen state back to how a new editing session starts. */
  fun resetScreen() = mutableScreen.update { it.startingOver() }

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
    combine(
        data,
        // The Forms' editing state is their editors': it changes nothing this editor shows.
        session.distinctUntilChanged { old, new -> old.copy(forms = new.forms) == new },
        screen,
        outcomeCard.card,
      ) { data, editing, screen, card ->
        buildUiState(data, SurveyEditorSession(editing, screen), card)
      }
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
            mutableScreen.update { it.copy(defaultNames = names) }
          }
      }
    }
  }

  /** Starting names of new items, in the display language of the user's settings. */
  val defaultNames: EditorDefaultNames
    get() = screen.value.defaultNames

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
    get() = draftEditing.surveyId

  /** The draft under edit, or the live draft until the first edit. */
  val draft: SurveyEditorDraft
    get() = draftEditing.draft

  /** The draft the edits started from, or the live draft until the first edit. */
  val opened: SurveyEditorDraft
    get() = draftEditing.opened

  // --- Draft edits ---

  /** [block] as a change of the draft, section, and notice; see [SurveyDraftEdits]. */
  private fun applying(block: SurveyDraftEdits.() -> Unit): (SurveyDraftEdit) -> SurveyDraftEdit =
    { before ->
      val edits =
        SurveyDraftEdits(before.draft, before.section, before.notice, defaultNames).apply(block)
      SurveyDraftEdit(edits.toDraft(), edits.section, edits.organizationNotice)
    }

  /**
   * Applies [block] to a working copy of the draft and stores the result as the edited draft,
   * freezing the opened snapshot on the first edit. A block that changes nothing leaves the session
   * as it is. Ignored while the survey is closed or archived.
   */
  fun edit(block: SurveyDraftEdits.() -> Unit) = draftEditing.edit(applying(block))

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
  fun editForDataset(datasetKey: String, block: SurveyDraftEdits.() -> Unit) =
    draftEditing.editForDataset(datasetKey, applying(block))

  fun rewindDataset(key: String, toUndo: Boolean) = draftEditing.rewindDataset(key, toUndo)

  /**
   * Stores [after], a whole survey draft restored by a Form editor's undo or redo, as the edited
   * draft. Unlike [edit] it applies no derivations (such as suggested grid spacing): the draft was
   * already derived when it was first recorded.
   */
  fun applyFormUndoRedoDraft(after: SurveyEditorDraft) = draftEditing.restoreDraft(after)

  /** Replaces the working draft in the current session, freezing [opened] on the first edit. */
  fun replaceWorkingDraft(
    transform: (SurveyEditorDraft) -> SurveyEditorDraft,
    section: SurveyEditorSection? = null,
  ) = draftEditing.replaceDraft(transform, section)
}
