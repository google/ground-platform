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
package org.openforis.collectone.web.ui.formeditor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.web.domain.model.editor.ActiveSurveyDraft
import org.openforis.collectone.web.domain.model.editor.FormEditingState
import org.openforis.collectone.web.domain.model.editor.SurveyDraftEdit
import org.openforis.collectone.web.domain.model.editor.SurveyDraftEditingSession
import org.openforis.collectone.web.domain.model.editor.SurveyDraftEditingTransitions
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository

/**
 * In-memory [SurveyDraftEditingRepository] over a single [EditorForm] without a backing survey
 * store, for editing library templates and standalone Form editor fixtures.
 */
class StandaloneSurveyDraftEditingRepository(
  initialForm: EditorForm,
  val standaloneDatasets: List<EditorDataset> = emptyList(),
  val formKey: String = FormEditorViewModel.DEFAULT_STANDALONE_FORM_KEY,
  surveyId: String = "standalone",
) : SurveyDraftEditingRepository {
  private val initialDraft =
    SurveyEditorDraft(
      details = SurveyDetails(surveyId = surveyId, title = initialForm.title, description = ""),
      sharing = SharingSettings(ownerEmail = ""),
      forms = listOf(SurveyEditorForm(key = formKey, form = initialForm)),
    )

  private val mutableActiveSurvey =
    MutableStateFlow(ActiveSurveyDraft(surveyId = surveyId, saved = initialDraft))

  override val activeSurvey: StateFlow<ActiveSurveyDraft> = mutableActiveSurvey.asStateFlow()

  private val mutableSession =
    MutableStateFlow(
      SurveyDraftEditingSession(
        surveyId = surveyId,
        opened = initialDraft,
        draft = initialDraft,
        forms =
          mapOf(
            formKey to FormEditingState(selectedKey = initialForm.questions.firstOrNull()?.key)
          ),
      )
    )

  override val session: StateFlow<SurveyDraftEditingSession> = mutableSession.asStateFlow()

  override val surveyId: String
    get() = mutableSession.value.surveyId(mutableActiveSurvey.value)

  override val draft: SurveyEditorDraft
    get() = mutableSession.value.draft(mutableActiveSurvey.value)

  override val opened: SurveyEditorDraft
    get() = mutableSession.value.opened(mutableActiveSurvey.value)

  override val isReadOnly: Boolean
    get() = false

  override fun update(transform: (SurveyDraftEditingSession) -> SurveyDraftEditingSession) =
    mutableSession.update(transform)

  override fun edit(transform: (SurveyDraftEdit) -> SurveyDraftEdit) {
    mutableSession.update { current ->
      SurveyDraftEditingTransitions.commitEdit(
        session = current,
        active = mutableActiveSurvey.value,
        applySuggestedGridSpacing = false,
        transform = transform,
      )
    }
  }

  override fun editForDataset(datasetKey: String, transform: (SurveyDraftEdit) -> SurveyDraftEdit) {
    mutableSession.update { current ->
      SurveyDraftEditingTransitions.commitDatasetEdit(
        session = current,
        active = mutableActiveSurvey.value,
        datasetKey = datasetKey,
        applySuggestedGridSpacing = false,
        transform = transform,
      )
    }
  }

  override fun rewindDataset(datasetKey: String, toUndo: Boolean) {
    mutableSession.update { current ->
      SurveyDraftEditingTransitions.rewindDataset(
        session = current,
        active = mutableActiveSurvey.value,
        datasetKey = datasetKey,
        toUndo = toUndo,
      )
    }
  }

  override fun editForForm(
    formKey: String,
    selectAfter: ((EditorForm) -> String?)?,
    transform: (SurveyDraftEdit) -> SurveyDraftEdit,
  ) {
    mutableSession.update { current ->
      SurveyDraftEditingTransitions.commitFormEdit(
        session = current,
        active = mutableActiveSurvey.value,
        formKey = formKey,
        applySuggestedGridSpacing = false,
        selectAfter = selectAfter,
        transform = transform,
      )
    }
  }

  override fun rewindForm(formKey: String, toUndo: Boolean) {
    mutableSession.update { current ->
      SurveyDraftEditingTransitions.rewindForm(
        session = current,
        active = mutableActiveSurvey.value,
        formKey = formKey,
        toUndo = toUndo,
      )
    }
  }

  override fun recordFormMutation(
    formKey: String,
    before: SurveyEditorDraft,
    after: SurveyEditorDraft,
  ) {
    mutableSession.update { current ->
      SurveyDraftEditingTransitions.recordFormMutation(
        session = current,
        active = mutableActiveSurvey.value,
        formKey = formKey,
        before = before,
        after = after,
      )
    }
  }

  override fun restoreDraft(draft: SurveyEditorDraft) {
    mutableSession.update { it.copy(draft = draft) }
  }

  override fun replaceDraft(
    transform: (SurveyEditorDraft) -> SurveyEditorDraft,
    section: SurveyEditorSection?,
  ) {
    edit { it.copy(draft = transform(it.draft), section = section ?: it.section) }
  }
}
