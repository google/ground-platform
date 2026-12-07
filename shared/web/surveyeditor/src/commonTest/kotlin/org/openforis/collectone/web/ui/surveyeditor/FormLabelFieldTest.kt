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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.PlaceRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.web.data.repository.InMemorySurveyDraftEditingRepository

/**
 * The "Use as label for map features" toggle on a text or single-choice question is mutually
 * exclusive per Form, undoable, and cleared when retyped to an unsupported type or duplicated.
 */
class FormLabelFieldTest {
  private val location =
    EditorQuestion("q-loc", "location", EditorQuestionType.LOCATION, "Location")
  private val siteName =
    EditorQuestion("q-site", "site_name", EditorQuestionType.TEXT, "Site", useAsLabel = true)
  private val remarks = EditorQuestion("q-remarks", "remarks", EditorQuestionType.TEXT, "Remarks")
  private val landUse =
    EditorQuestion("q-land-use", "land_use", EditorQuestionType.SELECT_ONE, "Land use")
  private val count = EditorQuestion("q-count", "tree_count", EditorQuestionType.NUMBER, "Trees")

  private val sample: SurveyEditorDraft = SurveyEditorSamples.draft()
  private val formKey: String = sample.forms.first().key
  private val sitesForm: EditorForm =
    sample.forms.first().form.copy(questions = listOf(location, siteName, remarks, landUse, count))
  private val draft: SurveyEditorDraft =
    sample.copy(
      forms = sample.forms.map { if (it.key == formKey) it.copy(form = sitesForm) else it },
      datasets =
        sample.datasets.filterNot { it.linkedFormKey == formKey } +
          FormDatasetLinks.newLinkedDataset(sitesForm, "d-sites", formKey, "Sites", "sites"),
    )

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

  private fun labelQuestionName(): String? =
    draftEditing.draft.forms.first { it.key == formKey }.form.labelQuestion?.name

  @Test
  fun setUseAsLabel_switchesMutuallyExclusively_andCanBeUndone() {
    val editor = viewModel.formEditor(formKey)
    assertEquals("site_name", labelQuestionName())

    editor.questions.setUseAsLabel(remarks.key, true)

    assertEquals("remarks", labelQuestionName())
    assertEquals(1, draftEditing.session.value.forms[formKey]?.undoRedo?.undoStack?.size)

    editor.editor.undo()

    assertEquals("site_name", labelQuestionName())
  }

  @Test
  fun setUseAsLabel_acceptsSingleChoice_andCanBeTurnedOff() {
    val editor = viewModel.formEditor(formKey)

    editor.questions.setUseAsLabel(landUse.key, true)
    assertEquals("land_use", labelQuestionName())

    editor.questions.setUseAsLabel(landUse.key, false)
    assertNull(labelQuestionName())
  }

  @Test
  fun setUseAsLabel_ignoresUnsupportedTypes_andRetypingClearsIt() {
    val editor = viewModel.formEditor(formKey)

    editor.questions.setUseAsLabel(count.key, true)
    assertNull(labelQuestionName())

    editor.questions.setUseAsLabel(siteName.key, true)
    assertEquals("site_name", labelQuestionName())

    editor.questions.changeType(siteName.key, EditorQuestionType.NUMBER)
    assertNull(labelQuestionName())
  }

  @Test
  fun duplicatingLabelQuestion_doesNotMarkTheCopy() {
    val editor = viewModel.formEditor(formKey)
    editor.questions.duplicateQuestion(siteName.key)

    val marked =
      draftEditing.draft.forms.first { it.key == formKey }.form.questions.filter { it.useAsLabel }
    assertEquals(listOf(siteName.key), marked.map { it.key })
  }
}
