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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.withModificationFrom
import org.openforis.collectone.v2.app.domain.repository.EntityTableRepository
import org.openforis.collectone.v2.web.domain.model.editor.SampleGenerationProgress
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorViewModel
import org.openforis.collectone.v2.web.ui.surveyoutcome.SurveyOutcomeCardHolder
import org.openforis.collectone.v2.web.ui.text.EditorText

/**
 * The parts of a Survey editor, wired together: the draft [store], the open Form editors, one
 * handler per group of user intents (each changing the draft through the store), and the
 * [lifecycle] of the editing session. [SurveyEditorViewModel] delegates each of its action
 * interfaces to the matching part.
 */
internal class SurveyEditorParts(deps: SurveyEditorDependencies, val scope: CoroutineScope) {
  private val surveyEditorRepository = deps.surveyEditorRepository
  private val placeRepository = deps.placeRepository
  private val generateSamplePlots = deps.generateSamplePlots
  private val inviteCollaboratorUseCase = deps.inviteCollaboratorUseCase
  private val getRestorableWorkingCopy = deps.getRestorableWorkingCopy

  private val lazyEntityTableRepository = deps.entityTableRepository

  /** The "What happened with this data?" card, offered after closing the survey. */
  val outcomeCard = SurveyOutcomeCardHolder(deps.surveyLifecycle, scope)

  val store: SurveyEditorDraftStore =
    SurveyEditorDraftStore(
      deps,
      scope,
      outcomeCard,
      recordFormMutation = { formKey, before, after ->
        formEditors[formKey].recordExternalSurveyMutation(before, after)
      },
    )

  private val session
    get() = store.session

  private val data
    get() = store.data

  private val uiState
    get() = store.uiState

  private val draft
    get() = store.draft

  private val draftSession
    get() = store.draftSession

  private val libraryContext
    get() = store.libraryContext

  private val libraryHandler
    get() = store.libraryHandler

  private fun edit(block: SurveyDraftEdits.() -> Unit) = store.edit(block)

  private fun formEditor(formKey: String): FormEditorViewModel = formEditors[formKey]

  /** The open Form editors, one per Form. */
  val formEditors: SurveyFormEditors = SurveyFormEditors(scope, ::createFormEditor)

  val sharingHandler = SurveySharingHandler(draftSession, inviteCollaboratorUseCase)

  val detailsHandler =
    SurveyDetailsHandler(
      draftSession,
      placeRepository,
      dismissNotice = { store.update { it.copy(organizationNotice = null) } },
    )

  val purposeHandler = SurveyPurposeHandler(draftSession)

  val datasetHandler = SurveyDatasetHandler(draftSession)

  val samplePlotHandler =
    SurveySamplePlotHandler(
      draftSession,
      generateSamplePlots,
      scope,
      status =
        object : SampleGenerationStatus {
          override val progress: SampleGenerationProgress?
            get() = session.value.generation

          override fun setProgress(progress: SampleGenerationProgress?) = store.update {
            it.copy(generation = progress)
          }

          override fun setError(datasetKey: String, message: EditorText?) = store.update {
            it.copy(
              generationErrors =
                if (message == null) it.generationErrors - datasetKey
                else it.generationErrors + (datasetKey to message)
            )
          }
        },
      organizations = { data.value.organizations },
    )

  val plotReviewHandler =
    SurveyPlotReviewHandler(draftSession, onFormsRemoved = { it.forEach(formEditors::close) })

  val formCatalogHandler =
    SurveyFormCatalogHandler(
      draftSession,
      libraryContext,
      deps.importFormIntoDraft,
      // Offer links for unlinked questions that match standard fields.
      onFormImported = { formKey -> formEditor(formKey).suggestImportMatches() },
      onFormDeleted = formEditors::close,
    )

  val formDatasetLinkHandler = SurveyFormDatasetLinkHandler(draftSession)

  /**
   * A new editor of Form [formKey] running in [formScope], bound to this session: it reads the Form
   * and its dataset catalog from [uiState] and writes through [edit], so its edits share the
   * survey's draft, read-only state, and autosave.
   */
  private fun createFormEditor(formKey: String, formScope: CoroutineScope): FormEditorViewModel {
    val initial = uiState.value
    val initialForm =
      initial.form(formKey)?.form ?: EditorForm(formId = "", title = "", questions = emptyList())
    return FormEditorViewModel(
      formFlow =
        uiState
          .map { it.form(formKey)?.form ?: initialForm }
          .stateIn(formScope, SharingStarted.Eagerly, initialForm),
      datasetsFlow =
        uiState
          .map { it.datasetCatalog(formKey) }
          .stateIn(formScope, SharingStarted.Eagerly, initial.datasetCatalog(formKey)),
      // User edits to a Form copied from a template mark it modified.
      updateForm = { transform ->
        edit { updateForm(formKey) { form -> transform(form).withModificationFrom(form) } }
      },
      coroutineScope = formScope,
      libraryFlow = libraryContext,
      addOrganizationConcept = libraryHandler::addOrganizationConcept,
      saveTemplate = libraryHandler::saveFormAsTemplate,
      formKey = formKey,
      currentSurveyDraft = { draft },
      applySurveyDraft = store::applyFormUndoRedoDraft,
      isSurveyReadOnly = { uiState.value.isReadOnly },
      isReadOnlyFlow =
        uiState
          .map { it.isReadOnly }
          .stateIn(formScope, SharingStarted.Eagerly, initial.isReadOnly),
      createDatasetForChoiceQuestionCallback = { qIdx, kind ->
        formDatasetLinkHandler.createDatasetForChoiceQuestion(formKey, qIdx, kind)
      },
      defaultNames = { store.defaultNames },
    )
  }

  val lifecycle =
    SurveyEditorLifecycleHandler(deps, scope, store, outcomeCard, formEditors, samplePlotHandler)

  init {
    // A different active survey starts a fresh session (its own section, draft, and Form editors).
    // When the survey has a stored working copy, restore it and prompt the organizer whether to
    // continue editing or discard it.
    scope.launch {
      data
        .map { Triple(it.surveyId, it.liveDraft, it.workingCopyDraft) }
        .distinctUntilChanged()
        .collect { (surveyId, liveDraft, workingCopyDraft) ->
          val current = session.value
          if (current.surveyId != surveyId) {
            val hasStoredWorkingCopy =
              getRestorableWorkingCopy.isRestorable(workingCopyDraft, liveDraft)
            store.update {
              if (hasStoredWorkingCopy) {
                it.startingOver(
                  surveyId = surveyId,
                  opened = liveDraft,
                  draft = workingCopyDraft,
                  isPromptingWorkingCopy = true,
                )
              } else {
                it.startingOver(surveyId = surveyId)
              }
            }
            outcomeCard.dismiss()
            formEditors.clear()
          }
        }
    }
    // Autosave in-progress edits to the survey's working copy; the repository queues them per
    // field and sends them once the organizer pauses.
    scope.launch {
      session
        .map { Triple(it.surveyId, it.draft, it.isSaving) }
        .distinctUntilChanged()
        .collect { (surveyId, draft, isSaving) ->
          if (surveyId == null || draft == null) return@collect
          // Skipped while saving (the save clears the working copy, and a late autosave of the
          // draft being saved would bring it back as "unsaved changes") and while prompting to
          // continue a restored working copy (nothing has been edited in this session yet).
          if (!isSaving && !session.value.isPromptingWorkingCopy && !uiState.value.isReadOnly) {
            surveyEditorRepository.autosaveDraft(surveyId, draft)
          }
        }
    }
  }

  /** The remote entity table, when its rows are lazy-loaded. */
  fun entityTableRepository(): EntityTableRepository? = lazyEntityTableRepository?.takeIf {
    it.isLazyLoadingEnabled
  }
}
