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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.v2.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.PlaceRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.v2.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.web.data.repository.InMemorySurveyDraftEditingRepository
import org.openforis.collectone.v2.web.domain.model.editor.FormEditingState

/** The Form editors keep their selection, preview target, and undo history in the working copy. */
class SurveyEditorFormEditingStateTest {
  private val draft = SurveyEditorSamples.draft()
  private val store = InMemoryLocalStore()
  private val surveyRepository = SurveyRepositoryImpl(store)
  private val editorRepository = FakeSurveyEditorRepository(draft)
  private val draftEditing =
    InMemorySurveyDraftEditingRepository(surveyRepository, editorRepository)
  private val viewModel =
    SurveyEditorViewModel(
      surveyRepository = surveyRepository,
      surveyEditorRepository = editorRepository,
      organizationRepository = OrganizationRepositoryImpl(store),
      authRepository = AuthRepositoryImpl(),
      placeRepository = PlaceRepositoryImpl(store),
      draftEditing = draftEditing,
    )
  private val form = draft.forms.first()

  private fun editing(): FormEditingState? = draftEditing.session.value.forms[form.key]

  @Test
  fun formWithoutAnOpenEditor_hasNoEditingState() {
    assertNull(editing())
  }

  @Test
  fun newFormEditor_startsWithItsFirstQuestionSelected() {
    viewModel.formEditor(form.key)

    assertEquals(FormEditingState(selectedKey = form.form.questions.first().key), editing())
  }

  @Test
  fun selectionAndPreviewTarget_areKeptInTheWorkingCopy() {
    val editor = viewModel.formEditor(form.key)
    val last = form.form.questions.last().key

    editor.editor.select(last)
    editor.editor.selectPreviewTarget(FormPreviewTarget.WEB)

    assertEquals(last, editing()?.selectedKey)
    assertEquals(FormPreviewTarget.WEB, editing()?.previewTarget)
    assertEquals(last, editor.editor.uiState.value.selectedKey)
    assertEquals(FormPreviewTarget.WEB, editor.editor.uiState.value.previewTarget)
  }

  @Test
  fun formEdit_isRecordedOnTheFormsUndoHistoryInTheWorkingCopy() {
    val editor = viewModel.formEditor(form.key)

    editor.editor.updateTitle("Renamed")

    assertEquals(1, editing()?.undoRedo?.undoStack?.size)
    assertEquals(editing()?.undoRedo?.undoStack, editor.editor.uiState.value.undoStack)

    editor.editor.undo()

    assertTrue(editing()?.undoRedo?.undoStack.isNullOrEmpty())
    assertEquals(form.form.title, viewModel.ui.form(form.key)?.form?.title)
  }

  @Test
  fun newEditingSession_dropsTheFormsEditingState() {
    viewModel.formEditor(form.key).editor.select(form.form.questions.last().key)

    viewModel.openSurveyDraft("another-survey", draft)

    assertTrue(draftEditing.session.value.forms.isEmpty())
  }
}
