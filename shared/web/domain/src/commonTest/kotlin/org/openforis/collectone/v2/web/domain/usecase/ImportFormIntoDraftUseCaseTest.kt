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
package org.openforis.collectone.v2.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.EditorFieldMapping
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.v2.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.dataset
import org.openforis.collectone.v2.app.domain.model.editor.form
import org.openforis.collectone.v2.app.domain.model.library.ConceptLink

class ImportFormIntoDraftUseCaseTest {
  private val draft = SurveyEditorSamples.draft()
  private val import = ImportFormIntoDraftUseCase(newFormId = { "form_generated" })
  private val parcelCheck: EditorForm = draft.forms.last().form.copy(saveTo = EditorSaveTo())

  private fun updating(targetId: String?, mappings: List<EditorFieldMapping> = emptyList()) =
    parcelCheck.copy(
      saveTo =
        EditorSaveTo(
          mode = SaveToMode.UPDATE,
          targetDatasetId = targetId,
          idSource = EntityIdSource.QUESTION,
          idQuestionKey = parcelCheck.questions.first().key,
          mappings = mappings,
        )
    )

  private fun import(
    form: EditorForm,
    into: SurveyEditorDraft = draft,
    createDatasetId: String? = null,
    idMatchColumn: String? = null,
  ) = import(into, ImportedForm(form, createDatasetId, idMatchColumn)) { true }

  @Test
  fun addsTheFormWithAUniqueTitleAndId_andANewLinkedDataset() {
    val (updated, key) = import(parcelCheck)

    val form = assertNotNull(updated.form(key)).form
    assertEquals("f${draft.nextKeyId}", key)
    assertEquals("${parcelCheck.title} 2", form.title)
    assertEquals("${parcelCheck.formId}_2", form.formId)
    assertEquals(parcelCheck.questions.map { it.key }, form.questions.map { it.key })
    val dataset = updated.datasets.last()
    assertEquals("d${draft.nextKeyId + 1}", dataset.key)
    assertEquals(key, dataset.linkedFormKey)
    assertEquals(form.title, dataset.displayName)
    assertEquals(draft.nextKeyId + 2, updated.nextKeyId)
    assertEquals(draft.forms, updated.forms.dropLast(1))
    assertEquals(draft.datasets, updated.datasets.dropLast(1))
  }

  @Test
  fun untitledFormWithTheDefaultInstanceId_getsADefaultTitleAndAGeneratedId() {
    val (updated, key) = import(parcelCheck.copy(title = "", formId = "data"))

    assertEquals("Imported form", updated.form(key)?.form?.title)
    assertEquals("form_generated", updated.form(key)?.form?.formId)
  }

  @Test
  fun choicesFromADatasetTheSurveyLacks_fallBackToTheListedChoices() {
    val questions = parcelCheck.questions.map { it.copy(choiceDatasetId = "missing") }
    val known = draft.datasets.first().id
    val kept = parcelCheck.questions.map { it.copy(choiceDatasetId = known) }

    val (updated, key) = import(parcelCheck.copy(questions = questions))
    val (withKnown, knownKey) = import(parcelCheck.copy(questions = kept))

    updated.form(key)!!.form.questions.forEach { question ->
      if (question.choices.isNotEmpty()) {
        assertNull(question.choiceDatasetId)
        assertEquals(ChoiceSource.MANUAL, question.choiceSource)
      } else {
        assertEquals("missing", question.choiceDatasetId)
      }
    }
    assertTrue(withKnown.form(knownKey)!!.form.questions.all { it.choiceDatasetId == known })
  }

  @Test
  fun conceptLinks_areKeptOnlyForConceptsTheDictionaryKnows() {
    val linked =
      parcelCheck.copy(
        questions =
          parcelCheck.questions.mapIndexed { index, question ->
            question.copy(conceptLink = ConceptLink(if (index == 0) "known" else "unknown"))
          }
      )

    val (updated, key) = import(draft, ImportedForm(linked)) { it == "known" }

    val links = updated.form(key)!!.form.questions.map { it.conceptLink?.conceptId }
    assertEquals(listOf("known") + List(linked.questions.size - 1) { null }, links)
  }

  @Test
  fun formAddingToAFreeDataset_isLinkedToIt_otherwiseItGetsANewDatasetWithThatId() {
    val free = draft.datasets.first { it.linkedFormKey == null && !it.isGenerated }
    val generated =
      draft.copy(
        datasets =
          draft.datasets.map {
            if (it.key == free.key) it.copy(generator = SampleDesignConfig()) else it
          }
      )

    val (linked, linkedKey) = import(parcelCheck, createDatasetId = free.id)
    val (taken, takenKey) = import(parcelCheck, into = generated, createDatasetId = free.id)
    val (fresh, freshKey) = import(parcelCheck, createDatasetId = "boundary_checks")
    val (invalid, invalidKey) = import(parcelCheck, createDatasetId = "Not a name!")

    assertEquals(draft.datasets.size, linked.datasets.size)
    assertEquals(linkedKey, linked.dataset(free.key)?.linkedFormKey)
    assertEquals(draft.nextKeyId + 1, linked.nextKeyId)
    // A dataset that isn't free is left alone, and its ID is taken.
    assertNull(taken.dataset(free.key)?.linkedFormKey)
    assertEquals("${free.id}_2", taken.datasets.single { it.linkedFormKey == takenKey }.id)
    assertEquals("boundary_checks", fresh.datasets.single { it.linkedFormKey == freshKey }.id)
    assertEquals(
      "parcel_boundary_check_2",
      invalid.datasets.single { it.linkedFormKey == invalidKey }.id,
    )
  }

  @Test
  fun formUpdatingADatasetOfTheSurvey_targetsIt_andTheDatasetDeclaresWhatTheFormWrites() {
    val target = draft.datasets.first()
    val question = parcelCheck.questions.last()
    val form = updating(target.id, listOf(EditorFieldMapping(question.key, "brand_new")))

    val (updated, key) = import(form)

    assertEquals(target.id, updated.form(key)?.form?.saveTo?.targetDatasetId)
    assertEquals(draft.datasets.size, updated.datasets.size)
    assertTrue(updated.dataset(target.key)!!.properties.any { it.name == "brand_new" })
    assertEquals(draft.nextKeyId + 1, updated.nextKeyId)
  }

  @Test
  fun formUpdatingADatasetTheSurveyLacks_fallsBackToTheFirstHandMadeDataset() {
    val generatedFirst =
      draft.copy(
        datasets =
          draft.datasets.mapIndexed { index, dataset ->
            if (index == 0) dataset.copy(generator = SampleDesignConfig()) else dataset
          }
      )
    val allGenerated =
      draft.copy(datasets = draft.datasets.map { it.copy(generator = SampleDesignConfig()) })

    val (kept, keptKey) = import(updating("missing"), idMatchColumn = "label")
    val (dropped, droppedKey) = import(updating("missing"), idMatchColumn = "no_column")
    val (skipped, skippedKey) = import(updating("missing"), into = generatedFirst)
    val (onlyGenerated, onlyKey) = import(updating("missing"), into = allGenerated)

    val keptSaveTo = kept.form(keptKey)!!.form.saveTo
    assertEquals(draft.datasets.first().id, keptSaveTo.targetDatasetId)
    assertEquals(EntityIdSource.QUESTION, keptSaveTo.idSource)
    assertEquals(draft.datasets, kept.datasets)
    val droppedSaveTo = dropped.form(droppedKey)!!.form.saveTo
    assertEquals(EntityIdSource.SELECTED_FEATURE, droppedSaveTo.idSource)
    assertNull(droppedSaveTo.idQuestionKey)
    assertEquals(
      draft.datasets[1].id,
      skipped.form(skippedKey)!!.form.saveTo.targetDatasetId,
    )
    assertEquals(
      draft.datasets.first().id,
      onlyGenerated.form(onlyKey)!!.form.saveTo.targetDatasetId,
    )
  }

  @Test
  fun formUpdatingADataset_inASurveyWithoutDatasets_keepsItsSettings() {
    val form = updating("missing")

    val (updated, key) = import(form, into = SurveyEditorDraft.blank("survey"))

    assertEquals(form.saveTo, updated.form(key)?.form?.saveTo)
    assertTrue(updated.datasets.isEmpty())
  }
}
