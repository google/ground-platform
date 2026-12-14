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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.library.ConceptLink
import org.openforis.collectone.app.domain.model.library.LibraryStatus

/** The Survey editor gives its Form editors the survey's dictionary. */
class SurveyEditorConceptLinksTest {
  private val store = seededStore()
  private val libraries = LibraryRepositoryImpl(store)
  private val viewModel = seededSurveyEditorViewModel(store, libraries)

  @Test
  fun formEditor_linksAgainstTheSurveyOrganizationsResolvedLibrary() {
    val editor = viewModel.formEditor(viewModel.ui.forms.first().key)
    val library = editor.ui.library
    assertEquals(
      SampleOrganizationsData.KENYA_FOREST_SERVICE,
      library.library.organizationId,
    )
    assertEquals("Kenya Forest Service", library.organizationName)
    // The signed-in user manages the Kenya Forest Service.
    assertTrue(library.canAddToDictionary)
    assertNotNull(library.concept("core.area_ha"))
    assertEquals("Core", library.sourceLabel(assertNotNull(library.concept("core.area_ha"))))
  }

  @Test
  fun addLabelToDictionary_savesADraftConceptToTheOrganizationLibrary() {
    val editor = viewModel.formEditor(viewModel.ui.forms.first().key)
    editor.questions.addQuestion(EditorQuestionType.TEXT, null)
    val key = assertNotNull(editor.ui.selectedKey)
    editor.questions.updateQuestion(key) { it.copy(label = "Canopy closure notes") }
    assertNull(editor.conceptLinks.addLabelToDictionary(key))

    val id = "org.${SampleOrganizationsData.KENYA_FOREST_SERVICE}.canopy_closure_notes"
    val saved = runNow {
      libraries.getLibrary(SampleOrganizationsData.KENYA_FOREST_SERVICE)
    }
      .concept(id)
    assertEquals(LibraryStatus.DRAFT, assertNotNull(saved).status)
    val question = editor.ui.form.questions.first { it.key == key }
    assertEquals(ConceptLink(id, 1), question.conceptLink)
    assertTrue(editor.ui.warningsFor(key).isEmpty())
  }
}
