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
package org.openforis.collectone.v2.web.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.repository.ImpactEventRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.web.domain.model.editor.ActiveSurveyDraft
import org.openforis.collectone.v2.web.domain.model.editor.SuggestedGridSpacing
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEdit
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEditingSession
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorMutation
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.model.editor.SurveyUndoRedoStack
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository

/**
 * The [SurveyDraftEditingRepository] of one web session, kept in memory.
 *
 * It reads the active survey from [surveyRepository], [surveyEditorRepository], and
 * [impactEventRepository] (without which the survey has no activity), and autosaves the edited
 * draft through [surveyEditorRepository], which queues the changes per field and sends them once
 * the organizer pauses. Both run in [scope] for as long as it lives.
 *
 * Not thread-safe: use it from one thread (the ViewModels' dispatcher) only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InMemorySurveyDraftEditingRepository(
  surveyRepository: SurveyRepository,
  private val surveyEditorRepository: SurveyEditorRepository,
  impactEventRepository: ImpactEventRepository? = null,
  scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
) : SurveyDraftEditingRepository {
  override val activeSurvey: StateFlow<ActiveSurveyDraft> =
    surveyRepository
      .observeActiveSurveyId()
      .flatMapLatest { id ->
        combine(
          surveyEditorRepository.observeDraft(id),
          surveyEditorRepository.observeWorkingCopyDraft(id),
          surveyRepository.observeSurveyContent(id).map { content ->
            content.entities
              .groupBy { it.datasetId }
              .mapValues { (_, entities) -> entities.sumOf { it.submissions.size } }
          },
          surveyRepository.observeSurveys().map { surveys -> surveys.firstOrNull { it.id == id } },
          impactEventRepository?.observeEvents()?.map { events ->
            events.filter { it.surveyId == id }.sortedByDescending { it.occurredAt }
          } ?: flowOf(emptyList()),
        ) { draft, workingCopy, counts, survey, activity ->
          ActiveSurveyDraft(id, draft, workingCopy, counts, survey, activity)
        }
      }
      .stateIn(scope, SharingStarted.Eagerly, ActiveSurveyDraft())

  private val mutableSession = MutableStateFlow(SurveyDraftEditingSession())

  override val session: StateFlow<SurveyDraftEditingSession> = mutableSession.asStateFlow()

  init {
    scope.launch {
      session
        .map { Triple(it.surveyId, it.draft, it.isSaving) }
        .distinctUntilChanged()
        .collect { (surveyId, draft, isSaving) ->
          if (surveyId == null || draft == null) return@collect
          // Skipped while saving (the save clears the working copy, and a late autosave of the
          // draft being saved would bring it back as "unsaved changes") and while prompting to
          // continue a restored working copy (nothing has been edited in this session yet).
          if (!isSaving && !session.value.isPromptingWorkingCopy && !isReadOnly) {
            surveyEditorRepository.autosaveDraft(surveyId, draft)
          }
        }
    }
  }

  override val surveyId: String
    get() = session.value.surveyId(activeSurvey.value)

  override val draft: SurveyEditorDraft
    get() = session.value.draft(activeSurvey.value)

  override val opened: SurveyEditorDraft
    get() = session.value.opened(activeSurvey.value)

  override val isReadOnly: Boolean
    get() = session.value.isReadOnly(activeSurvey.value)

  override fun update(transform: (SurveyDraftEditingSession) -> SurveyDraftEditingSession) =
    mutableSession.update(transform)

  override fun edit(transform: (SurveyDraftEdit) -> SurveyDraftEdit) {
    if (isReadOnly) return
    val current = session.value
    val before = draft
    val openedBefore = opened
    val edit = transform(SurveyDraftEdit(before, current.section, current.notice))
    val after =
      if (edit.draft == before) edit.draft else SuggestedGridSpacing.applyTo(before, edit.draft)
    if (after == before && edit.section == current.section && edit.notice == current.notice) {
      return
    }
    val editedSurveyId = surveyId
    mutableSession.update {
      it.copy(
        surveyId = editedSurveyId,
        opened = openedBefore,
        draft = after,
        isPromptingWorkingCopy = false,
        section = edit.section,
        notice = edit.notice,
      )
    }
  }

  override fun editForDataset(datasetKey: String, transform: (SurveyDraftEdit) -> SurveyDraftEdit) {
    val before = draft
    edit(transform)
    val after = draft
    val mutation = SurveyEditorMutation.between(before, after) ?: return
    if (after.datasets.none { it.key == datasetKey }) return
    mutableSession.update { s ->
      val stack = s.datasetUndoRedo[datasetKey] ?: SurveyUndoRedoStack()
      s.copy(datasetUndoRedo = s.datasetUndoRedo + (datasetKey to stack.record(mutation)))
    }
  }

  override fun rewindDataset(datasetKey: String, toUndo: Boolean) {
    if (isReadOnly) return
    val currentDraft = draft
    val stack = session.value.datasetUndoRedo[datasetKey] ?: return
    val transition = (if (toUndo) stack.undo(currentDraft) else stack.redo(currentDraft)) ?: return
    val openedBefore = opened
    val editedSurveyId = surveyId
    mutableSession.update { s ->
      s.copy(
        surveyId = editedSurveyId,
        opened = openedBefore,
        draft = transition.draft,
        isPromptingWorkingCopy = false,
        datasetUndoRedo = s.datasetUndoRedo + (datasetKey to transition.stack),
      )
    }
  }

  override fun restoreDraft(draft: SurveyEditorDraft) {
    if (isReadOnly) return
    val openedBefore = opened
    val editedSurveyId = surveyId
    mutableSession.update {
      it.copy(
        surveyId = editedSurveyId,
        opened = openedBefore,
        draft = draft,
        isPromptingWorkingCopy = false,
      )
    }
  }

  override fun replaceDraft(
    transform: (SurveyEditorDraft) -> SurveyEditorDraft,
    section: SurveyEditorSection?,
  ) {
    if (isReadOnly) return
    val before = draft
    val openedBefore = opened
    val after = SuggestedGridSpacing.applyTo(before, transform(before))
    val editedSurveyId = surveyId
    mutableSession.update {
      it.copy(
        surveyId = editedSurveyId,
        opened = openedBefore,
        draft = after,
        isPromptingWorkingCopy = false,
        section = section ?: it.section,
      )
    }
  }
}
