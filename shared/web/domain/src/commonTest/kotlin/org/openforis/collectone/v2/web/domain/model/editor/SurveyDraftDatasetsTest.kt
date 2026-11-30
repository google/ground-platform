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
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EntityProperty
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.dataset
import org.openforis.collectone.v2.app.domain.model.editor.form
import org.openforis.collectone.v2.app.domain.model.editor.withForm
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.map.LatLng

class SurveyDraftDatasetsTest {
  private val draft = SurveyEditorSamples.draft()
  private val formKey = draft.forms.first().key
  private val names: (DatasetKind) -> String = {
    if (it == DatasetKind.MAP_LAYER) "New map layer" else "New data table"
  }

  @Test
  fun addBlank_addsAnEmptyDatasetWithAnIdAndANameProperty() {
    val (updated, key) = SurveyDraftDatasets.addBlank(draft, DatasetKind.DATA_TABLE, "New table")
    val (again, secondKey) =
      SurveyDraftDatasets.addBlank(updated, DatasetKind.DATA_TABLE, "New table")

    val dataset = assertNotNull(updated.dataset(key))
    assertEquals("d${draft.nextKeyId}", key)
    assertEquals(draft.nextKeyId + 1, updated.nextKeyId)
    assertEquals(DatasetKind.DATA_TABLE, dataset.kind)
    assertEquals("New table", dataset.displayName)
    assertEquals("new_table", dataset.id)
    assertEquals(listOf("id", "name"), dataset.properties.map { it.name })
    assertEquals("id", dataset.keyProperty)
    assertEquals("name", dataset.labelProperty)
    assertTrue(dataset.rows.isEmpty())
    assertEquals(draft.datasets + dataset, updated.datasets)
    // A second one gets a name and an ID of its own.
    val second = assertNotNull(again.dataset(secondKey))
    assertEquals("New table 2", second.displayName)
    assertEquals(2, again.datasets.map { it.id }.count { it.startsWith("new_table") })
  }

  @Test
  fun delete_removesTheDataset_andFormsThatNeededItStopOpeningInGoogleEarth() {
    val layer = draft.datasets.first { it.kind == DatasetKind.MAP_LAYER }

    val updated = SurveyDraftDatasets.delete(draft, layer.key)

    assertNull(updated.dataset(layer.key))
    assertEquals(draft.datasets - layer, updated.datasets)
    updated.forms.forEach { entry ->
      val before = draft.form(entry.key)!!.form
      assertEquals(before.copy(openInGoogleEarth = entry.form.openInGoogleEarth), entry.form)
      assertTrue(before.openInGoogleEarth || !entry.form.openInGoogleEarth)
    }
    assertSame(draft, SurveyDraftDatasets.delete(draft, "missing"))
  }

  @Test
  fun move_reordersADatasetAmongThoseOfItsKind() {
    val layers = draft.datasets.filter { it.kind == DatasetKind.MAP_LAYER }
    val tables = draft.datasets.filter { it.kind == DatasetKind.DATA_TABLE }

    val updated = SurveyDraftDatasets.move(draft, layers.last().key, 0)

    assertEquals(
      listOf(layers.last()) + layers.dropLast(1),
      updated.datasets.filter { it.kind == DatasetKind.MAP_LAYER },
    )
    assertEquals(tables, updated.datasets.filter { it.kind == DatasetKind.DATA_TABLE })
    assertEquals(draft.datasets.map { it.kind }, updated.datasets.map { it.kind })
    assertSame(draft, SurveyDraftDatasets.move(draft, "missing", 0))
    assertEquals(draft, SurveyDraftDatasets.move(draft, layers.first().key, 99))
  }

  @Test
  fun createForForm_linksANewDatasetNamedAfterTheForm_andDetachesThePreviousOne() {
    val form = draft.form(formKey)!!.form
    val (first, firstKey) =
      assertNotNull(SurveyDraftDatasets.createForForm(draft, formKey, kind = null, names))
    val filled =
      first.copy(
        datasets =
          first.datasets.map {
            if (it.key == firstKey) it.withNewRow("r1", LatLng(0.0, 0.0), null) else it
          }
      )

    val (replacedEmpty, secondKey) =
      assertNotNull(
        SurveyDraftDatasets.createForForm(first, formKey, DatasetKind.DATA_TABLE, names)
      )
    val (replacedFilled, _) =
      assertNotNull(SurveyDraftDatasets.createForForm(filled, formKey, kind = null, names))

    val linked = assertNotNull(first.dataset(firstKey))
    assertEquals(formKey, linked.linkedFormKey)
    assertEquals(form.title, linked.displayName)
    // An empty dataset the Form added to before is deleted; one with features is kept, unlinked.
    assertNull(replacedEmpty.dataset(firstKey))
    assertEquals(DatasetKind.DATA_TABLE, replacedEmpty.dataset(secondKey)?.kind)
    assertNull(replacedFilled.dataset(firstKey)?.linkedFormKey)
    assertEquals(1, replacedFilled.datasets.count { it.linkedFormKey == formKey })
    assertNull(SurveyDraftDatasets.createForForm(draft, "missing", kind = null, names))
  }

  @Test
  fun createForForm_namesTheDatasetOfAnUntitledFormByItsKind() {
    val untitled = draft.withForm(formKey) { it.copy(title = "") }

    val (updated, key) =
      assertNotNull(
        SurveyDraftDatasets.createForForm(untitled, formKey, DatasetKind.MAP_LAYER, names)
      )

    assertEquals("New map layer", updated.dataset(key)?.displayName)
  }

  @Test
  fun createForChoiceQuestion_addsADataset_andTheQuestionLoadsItsChoicesFromIt() {
    val updated =
      SurveyDraftDatasets.createForChoiceQuestion(draft, formKey, 1, DatasetKind.DATA_TABLE, "List")

    val dataset = updated.datasets.last()
    val question = updated.form(formKey)!!.form.questions[1]
    assertEquals("d${draft.nextKeyId}", dataset.key)
    assertEquals("List", dataset.displayName)
    assertEquals(ChoiceSource.DATA_TABLE, question.choiceSource)
    assertEquals(dataset.id, question.choiceDatasetId)
    assertEquals(
      ChoiceSource.MAP_LAYER,
      SurveyDraftDatasets.createForChoiceQuestion(draft, formKey, 1, DatasetKind.MAP_LAYER, "List")
        .form(formKey)!!
        .form
        .questions[1]
        .choiceSource,
    )
    assertSame(
      draft,
      SurveyDraftDatasets.createForChoiceQuestion(draft, formKey, 99, DatasetKind.DATA_TABLE, "L"),
    )
    assertSame(
      draft,
      SurveyDraftDatasets.createForChoiceQuestion(draft, "missing", 0, DatasetKind.DATA_TABLE, "L"),
    )
  }

  @Test
  fun imports_addTheDatasetOfThePlan_keyingItThenItsRows() {
    val properties = listOf(EntityProperty("id", "ID"))
    val triangle = listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(1.0, 1.0))
    val blank = SurveyEditorDraft.blank("survey")

    val (withLayer, layerKey) =
      SurveyDraftDatasets.importMapLayer(
        blank,
        MapLayerImportPlan(
          name = "Parcels",
          geometryType = GeometryType.POLYGON,
          properties = properties,
          keyProperty = "id",
          labelProperty = "id",
          rows = listOf(mapOf("id" to "a") to triangle, mapOf("id" to "b") to triangle),
          skippedFeatures = 0,
        ),
      )
    val (withTable, tableKey) =
      SurveyDraftDatasets.importDataTable(
        withLayer,
        DataTableImportPlan(
          name = "Parcels",
          properties = properties,
          keyProperty = "id",
          labelProperty = "id",
          rows = listOf(mapOf("id" to "1")),
        ),
      )

    val layer = assertNotNull(withLayer.dataset(layerKey))
    assertEquals("d100", layerKey)
    assertEquals(listOf("r101", "r102"), layer.rows.map { it.key })
    assertEquals(103, withLayer.nextKeyId)
    assertEquals(DatasetKind.MAP_LAYER, layer.kind)
    assertEquals(GeometryType.POLYGON, layer.geometryType)
    assertEquals(triangle, layer.rows.first().geometry)
    assertEquals("parcels", layer.id)
    val table = assertNotNull(withTable.dataset(tableKey))
    assertEquals("d103", tableKey)
    assertEquals(DatasetKind.DATA_TABLE, table.kind)
    assertEquals("Parcels 2", table.displayName)
    assertFalse(table.id == layer.id)
    assertEquals(listOf("r104"), table.rows.map { it.key })
    assertTrue(table.rows.single().geometry.isEmpty())
  }
}
