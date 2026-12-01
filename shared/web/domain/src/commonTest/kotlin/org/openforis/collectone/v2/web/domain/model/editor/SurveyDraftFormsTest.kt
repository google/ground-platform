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
package org.openforis.collectone.v2.web.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SurveyFormTemplates
import org.openforis.collectone.v2.app.domain.model.editor.dataset
import org.openforis.collectone.v2.app.domain.model.editor.form
import org.openforis.collectone.v2.app.domain.model.library.FormTemplate
import org.openforis.collectone.v2.app.domain.model.library.LocalizedText

class SurveyDraftFormsTest {
  private val draft = SurveyEditorSamples.draft()
  private val names: (DatasetKind) -> String = { "New dataset" }

  @Test
  fun addBlank_addsAFormAndTheDatasetItAddsFeaturesTo() {
    val (updated, key) = SurveyDraftForms.addBlank(draft, "New form") { "form_1" }
    val (again, secondKey) = SurveyDraftForms.addBlank(updated, "New form") { "form_2" }

    val form = assertNotNull(updated.form(key)).form
    assertEquals("f${draft.nextKeyId}", key)
    assertEquals("form_1", form.formId)
    assertEquals("New form", form.title)
    val dataset = updated.datasets.last()
    assertEquals("d${draft.nextKeyId + 1}", dataset.key)
    assertEquals(key, dataset.linkedFormKey)
    assertEquals("New form", dataset.displayName)
    assertEquals(draft.nextKeyId + 2, updated.nextKeyId)
    assertEquals(draft.forms, updated.forms.dropLast(1))
    assertEquals(draft.datasets, updated.datasets.dropLast(1))
    assertEquals("New form 2", again.form(secondKey)?.form?.title)
  }

  @Test
  fun addForDataset_addsAFormWithAQuestionPerProperty_linkedToTheDataset() {
    val dataset = draft.datasets.first { it.linkedFormKey == null }

    val (updated, key) =
      assertNotNull(SurveyDraftForms.addForDataset(draft, dataset.key) { "form_1" })

    val form = assertNotNull(updated.form(key)).form
    assertEquals("f${draft.nextKeyId}", key)
    assertEquals("form_1", form.formId)
    assertEquals("${dataset.displayName} form", form.title)
    assertEquals(FormDatasetLinks.questionsFor(dataset), form.questions)
    assertEquals(key, updated.dataset(dataset.key)?.linkedFormKey)
    assertNull(SurveyDraftForms.addForDataset(draft, "missing"))
  }

  @Test
  fun addFromTemplates_addsEachTemplateInOrder_andReturnsTheFirstFormsKey() {
    val form = draft.forms.first().form
    fun template(id: String, title: String) =
      FormTemplate(
        id = id,
        organizationId = "organization",
        title = LocalizedText.en(title),
        form = form.copy(title = title),
      )
    val templates = listOf(template("t1", "Tree count"), template("t2", "Soil sample"))

    val (updated, firstKey) = SurveyDraftForms.addFromTemplates(draft, templates)

    val (one, oneKey) = SurveyFormTemplates.addTemplate(draft, templates[0]) { "id" }
    assertEquals(oneKey, firstKey)
    assertEquals(
      listOf("Tree count", "Soil sample"),
      updated.forms.drop(draft.forms.size).map { it.form.title },
    )
    assertEquals(one.nextKeyId + 2, updated.nextKeyId)
    assertEquals(draft to null, SurveyDraftForms.addFromTemplates(draft, emptyList()))
  }

  @Test
  fun delete_removesTheForm_andKeepsItsDatasetUnlinked() {
    val (withForm, key) = SurveyDraftForms.addBlank(draft, "New form") { "form_1" }
    val dataset = withForm.datasets.last()

    val updated = SurveyDraftForms.delete(withForm, key)

    assertNull(updated.form(key))
    assertEquals(draft.forms, updated.forms)
    assertEquals(dataset.copy(linkedFormKey = null), updated.dataset(dataset.key))
    assertSame(draft, SurveyDraftForms.delete(draft, "missing"))
  }

  @Test
  fun move_reordersTheForms() {
    val lastKey = draft.forms.last().key

    assertEquals(
      listOf(draft.forms.last()) + draft.forms.dropLast(1),
      SurveyDraftForms.move(draft, lastKey, 0).forms,
    )
    assertEquals(draft, SurveyDraftForms.move(draft, "missing", 0))
    assertEquals(draft, SurveyDraftForms.move(draft, lastKey, 99))
  }

  @Test
  fun withSaveToMode_update_detachesTheFormsDataset_andTargetsAnotherOne() {
    val (withForm, key) = SurveyDraftForms.addBlank(draft, "New form") { "form_1" }
    val own = withForm.datasets.last()

    val updated = SurveyDraftForms.withSaveToMode(withForm, key, SaveToMode.UPDATE, names)

    val saveTo = updated.form(key)!!.form.saveTo
    assertEquals(SaveToMode.UPDATE, saveTo.mode)
    // The Form's own, still empty dataset is deleted, and never picked as the target.
    assertNull(updated.dataset(own.key))
    assertEquals(draft.datasets.first().id, saveTo.targetDatasetId)
    assertFalse(updated.form(key)!!.form.openInGoogleEarth)
    assertEquals(updated, SurveyDraftForms.withSaveToMode(updated, key, SaveToMode.UPDATE, names))
    assertSame(draft, SurveyDraftForms.withSaveToMode(draft, "missing", SaveToMode.UPDATE, names))
  }

  @Test
  fun withSaveToMode_create_givesTheFormANewLinkedDataset_whenItHasNone() {
    val (withForm, key) = SurveyDraftForms.addBlank(draft, "", newFormId = { "form_1" })
    val updating = SurveyDraftForms.withSaveToMode(withForm, key, SaveToMode.UPDATE, names)
    assertTrue(updating.datasets.none { it.linkedFormKey == key })

    val updated = SurveyDraftForms.withSaveToMode(updating, key, SaveToMode.CREATE, names)

    assertEquals(SaveToMode.CREATE, updated.form(key)!!.form.saveTo.mode)
    val linked = updated.datasets.single { it.linkedFormKey == key }
    assertEquals("d${updating.nextKeyId}", linked.key)
    assertEquals(updating.datasets, updated.datasets - linked)
    // A Form that already adds to a dataset keeps it.
    assertEquals(
      withForm.datasets,
      SurveyDraftForms.withSaveToMode(withForm, key, SaveToMode.CREATE, names).datasets,
    )
  }
}
