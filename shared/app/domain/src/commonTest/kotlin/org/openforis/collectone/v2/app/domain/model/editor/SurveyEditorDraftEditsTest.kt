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
package org.openforis.collectone.v2.app.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.seed.SurveyEditorSamples

class SurveyEditorDraftEditsTest {
  private val draft = SurveyEditorSamples.draft()
  private val formKey = draft.forms.first().key

  /** [draft] with a new dataset linked to its first Form, following the Form's questions. */
  private fun draftWithLinkedDataset(): SurveyEditorDraft {
    val form = draft.forms.first().form
    val linked =
      FormDatasetLinks.newLinkedDataset(
        form = form,
        key = "d9",
        formKey = formKey,
        displayName = "Visits",
        id = "visits",
      )
    return draft.copy(datasets = draft.datasets + linked)
  }

  @Test
  fun lookups_findFormsAndDatasetsByKey() {
    assertEquals(draft.forms.first(), draft.form(formKey))
    assertNull(draft.form("missing"))
    assertEquals(draft.datasets.first(), draft.dataset(draft.datasets.first().key))
    assertNull(draft.dataset("missing"))
    assertEquals(draft.datasets.map { it.id }, draft.datasetCatalog(formKey).map { it.id })
  }

  @Test
  fun withNewKey_numbersKeysFromTheDraftsCounter() {
    val (first, formKey) = draft.withNewKey("f")
    val (second, datasetKey) = first.withNewKey("d")

    assertEquals("f${draft.nextKeyId}", formKey)
    assertEquals("d${draft.nextKeyId + 1}", datasetKey)
    assertEquals(draft.nextKeyId + 2, second.nextKeyId)
    assertEquals(draft, second.copy(nextKeyId = draft.nextKeyId))
  }

  @Test
  fun withForm_replacesTheForm_andLeavesTheDraftAloneWhenNothingChanges() {
    val retitled = draft.withForm(formKey) { it.copy(title = "Retitled") }

    assertEquals("Retitled", retitled.form(formKey)?.form?.title)
    assertEquals(draft.datasets, retitled.datasets)
    assertEquals(draft.forms.drop(1), retitled.forms.drop(1))
    assertSame(draft, draft.withForm(formKey) { it })
    assertSame(draft, draft.withForm("missing") { it.copy(title = "Retitled") })
  }

  @Test
  fun withForm_changedQuestions_areFollowedByTheLinkedDataset() {
    val linked = draftWithLinkedDataset()
    val removed =
      linked.forms.first().form.questions.first { q ->
        linked.dataset("d9")!!.properties.any { it.name == q.name }
      }

    val updated =
      linked.withForm(formKey) { form ->
        form.copy(questions = form.questions.filterNot { it.key == removed.key })
      }

    val dataset = updated.dataset("d9")!!
    assertTrue(dataset.properties.none { it.name == removed.name })
    assertEquals(
      FormDatasetLinks.syncedWithForm(linked.dataset("d9")!!, updated.form(formKey)!!.form)
        .properties
        .map { it.name },
      dataset.properties.map { it.name },
    )
    // Datasets that aren't linked to the Form are left as they are.
    assertEquals(draft.datasets, updated.datasets.filterNot { it.key == "d9" })
  }

  @Test
  fun withDataset_replacesTheDataset_andFormsFollowARenamedId() {
    val target = draft.datasets.first()
    val updating =
      draft.withForm(formKey) {
        it.copy(saveTo = EditorSaveTo(mode = SaveToMode.UPDATE, targetDatasetId = target.id))
      }

    val renamed = updating.withDataset(target.key) { it.copy(id = "renamed_dataset") }
    val relabelled = updating.withDataset(target.key) { it.copy(displayName = "Relabelled") }

    assertEquals("renamed_dataset", renamed.dataset(target.key)?.id)
    assertEquals("renamed_dataset", renamed.form(formKey)?.form?.saveTo?.targetDatasetId)
    assertEquals("Relabelled", relabelled.dataset(target.key)?.displayName)
    assertEquals(updating.forms, relabelled.forms)
    assertSame(draft, draft.withDataset("missing") { it.copy(id = "renamed_dataset") })
  }

  @Test
  fun withDatasetsSyncedToForm_onlyTouchesDatasetsLinkedToTheForm() {
    val linked = draftWithLinkedDataset()
    val stale =
      linked.copy(
        datasets =
          linked.datasets.map {
            if (it.key == "d9") it.copy(properties = it.properties.take(1)) else it
          }
      )

    val synced = stale.withDatasetsSyncedToForm(formKey)

    assertEquals(
      FormDatasetLinks.syncedWithForm(stale.dataset("d9")!!, stale.form(formKey)!!.form),
      synced.dataset("d9"),
    )
    assertEquals(draft.datasets, synced.datasets.filterNot { it.key == "d9" })
    assertSame(draft, draft.withDatasetsSyncedToForm(formKey))
    assertSame(stale, stale.withDatasetsSyncedToForm("missing"))
  }

  @Test
  fun withOrganization_removingTheOrganization_restrictsASurveySharedWithIt() {
    val shared = draft.copy(sharing = draft.sharing.copy(policy = SharingPolicy.ORGANIZATION))

    val moved = shared.withOrganization("another-organization")
    val removed = shared.withOrganization(" ")
    val restrictedAlready = draft.withOrganization(null)

    assertEquals("another-organization", moved.details.organizationId)
    assertEquals(SharingPolicy.ORGANIZATION, moved.sharing.policy)
    assertNull(removed.details.organizationId)
    assertEquals(SharingPolicy.RESTRICTED, removed.sharing.policy)
    assertNull(restrictedAlready.details.organizationId)
    assertEquals(draft.sharing, restrictedAlready.sharing)
  }

  @Test
  fun hasSameContentAs_ignoresTheKeyCounter() {
    assertTrue(draft.hasSameContentAs(draft.copy(nextKeyId = draft.nextKeyId + 5)))
    assertTrue(!draft.hasSameContentAs(draft.withOrganization("another-organization")))
  }
}
