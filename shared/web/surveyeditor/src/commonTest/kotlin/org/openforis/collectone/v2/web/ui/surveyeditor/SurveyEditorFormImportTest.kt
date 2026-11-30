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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.v2.app.domain.model.editor.FormIds
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection

/**
 * Importing a Form whose file doesn't fit the survey it lands in: missing titles and IDs, datasets
 * the survey doesn't have, and dataset IDs that are taken or invalid.
 */
class SurveyEditorFormImportTest {
  /** The sample "parcel boundary check" Form as a file would describe it, adding new features. */
  private val parcelCheck: EditorForm =
    SurveyEditorSamples.draft().forms.last().form.copy(saveTo = EditorSaveTo())

  /** The sample Form as a file would describe it, updating features of dataset [targetId]. */
  private fun updating(targetId: String?): EditorForm =
    parcelCheck.copy(
      saveTo =
        EditorSaveTo(
          mode = SaveToMode.UPDATE,
          targetDatasetId = targetId,
          idSource = EntityIdSource.QUESTION,
          idQuestionKey = parcelCheck.questions.first().key,
        )
    )

  @Test
  fun untitledFormWithTheDefaultInstanceId_getsADefaultTitleAndAGeneratedId() {
    val state = surveyEditorViewModel()

    val formKey = state.importForm(ImportedForm(parcelCheck.copy(title = " ", formId = "data")))

    val form = state.formEditor(formKey).ui.form
    assertEquals("Imported form", form.title)
    assertTrue(form.formId.startsWith(FormIds.PREFIX))
    val linked = assertNotNull(state.ui.datasets.firstOrNull { it.linkedFormKey == formKey })
    assertEquals("Imported form", linked.displayName)
    assertEquals(SurveyEditorSection.Form(formKey), state.ui.section)
  }

  @Test
  fun choicesFromADatasetTheSurveyLacks_fallBackToTheListedChoices() {
    val state = surveyEditorViewModel()
    val questions =
      parcelCheck.questions.map { it.copy(choiceDatasetId = "missing", allowAddEntity = true) }
    val listed = questions.filter { it.choices.isNotEmpty() }.map { it.key }
    assertTrue(listed.isNotEmpty())

    val formKey = state.importForm(ImportedForm(parcelCheck.copy(questions = questions)))

    state.formEditor(formKey).ui.form.questions.forEach { question ->
      if (question.key in listed) {
        assertNull(question.choiceDatasetId)
        assertEquals(ChoiceSource.MANUAL, question.choiceSource)
        assertFalse(question.allowAddEntity)
      } else {
        // Without listed choices there is nothing to fall back to.
        assertEquals("missing", question.choiceDatasetId)
      }
    }
  }

  @Test
  fun formAddingToAFreeDataset_isLinkedToIt_withoutCreatingAnother() {
    val state = surveyEditorViewModel()
    val free = state.ui.datasets.first { it.linkedFormKey == null && !it.isGenerated }
    val datasetCount = state.ui.datasets.size

    val formKey = state.importForm(ImportedForm(parcelCheck, createDatasetId = free.id))

    assertEquals(datasetCount, state.ui.datasets.size)
    assertEquals(formKey, state.ui.datasets.first { it.key == free.key }.linkedFormKey)
  }

  @Test
  fun formAddingToADatasetTheSurveyLacks_getsANewDatasetWithThatId_madeUniqueOrReplacedIfInvalid() {
    val state = surveyEditorViewModel()
    fun linkedDatasetId(formKey: String) =
      state.ui.datasets.first { it.linkedFormKey == formKey }.id

    val first = state.importForm(ImportedForm(parcelCheck, createDatasetId = "boundary_checks"))
    val second = state.importForm(ImportedForm(parcelCheck, createDatasetId = "boundary_checks"))
    val invalid = state.importForm(ImportedForm(parcelCheck, createDatasetId = "Not a name!"))

    assertEquals("boundary_checks", linkedDatasetId(first))
    assertEquals("boundary_checks_2", linkedDatasetId(second))
    // An ID that isn't a valid name is replaced by one made from the Form's title.
    assertEquals("parcel_boundary_check_4", linkedDatasetId(invalid))
  }

  @Test
  fun formUpdatingADatasetTheSurveyLacks_updatesTheFirstHandMadeDataset_keepingAFittingLookup() {
    val state = surveyEditorViewModel()
    val fallback = state.ui.datasets.first { !it.isGenerated }

    val kept = state.importForm(ImportedForm(updating("missing"), idMatchColumn = "label"))
    val dropped = state.importForm(ImportedForm(updating("missing"), idMatchColumn = "no_column"))

    val keptSaveTo = state.formEditor(kept).ui.form.saveTo
    assertEquals(SaveToMode.UPDATE, keptSaveTo.mode)
    assertEquals(fallback.id, keptSaveTo.targetDatasetId)
    assertEquals(EntityIdSource.QUESTION, keptSaveTo.idSource)
    assertEquals(parcelCheck.questions.first().key, keptSaveTo.idQuestionKey)
    // A lookup by a column the fallback dataset doesn't have becomes the selected feature.
    val droppedSaveTo = state.formEditor(dropped).ui.form.saveTo
    assertEquals(fallback.id, droppedSaveTo.targetDatasetId)
    assertEquals(EntityIdSource.SELECTED_FEATURE, droppedSaveTo.idSource)
    assertNull(droppedSaveTo.idQuestionKey)
    // The fallback dataset is not the one the file named, so it gains no properties.
    assertEquals(fallback, state.ui.datasets.first { it.key == fallback.key })
  }

  @Test
  fun formUpdatingADataset_inASurveyWithoutDatasets_keepsItsSettingsAndAddsNoDataset() {
    val state = surveyEditorViewModel(SurveyEditorDraft.blank("survey", "Empty survey"))
    val imported = updating("missing")

    val formKey = state.importForm(ImportedForm(imported))

    assertEquals(imported.saveTo, state.formEditor(formKey).ui.form.saveTo)
    assertTrue(state.ui.datasets.isEmpty())
  }
}
