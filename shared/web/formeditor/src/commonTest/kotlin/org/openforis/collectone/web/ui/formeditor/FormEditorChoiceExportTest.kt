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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorDatasetProperty
import org.openforis.collectone.app.domain.model.editor.EditorDatasetRow
import org.openforis.collectone.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.app.domain.model.editor.EditorPropertyKind
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.app.domain.model.messageKey
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

class FormEditorChoiceExportTest {

  @Test
  fun state_setChoiceColorValidatesAndClears() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.setChoiceColor("q3", 0, "#1a73e8")
    assertEquals("#1A73E8", state.ui.form.find("q3")!!.choices[0].colorHex)
    state.choices.setChoiceColor("q3", 0, "blue")
    assertEquals("#1A73E8", state.ui.form.find("q3")!!.choices[0].colorHex)
    state.choices.setChoiceColor("q3", 0, null)
    assertNull(state.ui.form.find("q3")!!.choices[0].colorHex)
  }

  @Test
  fun state_setChoiceImageEnforcesSizeLimit() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    val small = EditorChoiceImage("image/png", "iVBORw0KGgo=")
    assertTrue(state.choices.setChoiceImage("q3", 1, small))
    assertEquals(small, state.ui.form.find("q3")!!.choices[1].image)

    val tooBigBase64 = "A".repeat(EditorChoiceImage.MAX_BYTES / 3 * 4 + 8)
    val tooBig = EditorChoiceImage("image/png", tooBigBase64)
    assertFalse(state.choices.setChoiceImage("q3", 1, tooBig))
    assertFalse(state.choices.setChoiceImage("q3", 1, EditorChoiceImage("text/plain", "AAAA")))
    assertFalse(state.choices.setChoiceImage("q3", 9, small))
    assertEquals(small, state.ui.form.find("q3")!!.choices[1].image)

    assertTrue(state.choices.setChoiceImage("q3", 1, null))
    assertNull(state.ui.form.find("q3")!!.choices[1].image)
  }

  @Test
  fun state_labelEditsKeepChoiceImageAndColor() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.setChoiceColor("q3", 0, "#1E8E3E")
    state.choices.setChoiceImage("q3", 0, EditorChoiceImage("image/png", "iVBORw0KGgo="))
    state.choices.updateChoiceLabel("q3", 0, "Yes, many")
    val choice = state.ui.form.find("q3")!!.choices[0]
    assertEquals("#1E8E3E", choice.colorHex)
    assertNotNull(choice.image)
  }

  @Test
  fun xforms_choiceColorIsExportedAsSecondaryInstanceColumn() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.setChoiceColor("q3", 0, "#1E8E3E")
    val formDef = state.ui.compiledForm()

    // pyxform shape: a choice list instance whose rows have `name`, `label`, and extra columns.
    val choiceList = assertNotNull(formDef.secondaryInstance("has_shade_trees"))
    assertEquals(listOf("yes", "no"), choiceList.column("name"))
    assertEquals(listOf("Yes", "No"), choiceList.column("label"))
    assertEquals(listOf("#1E8E3E", null), choiceList.column("color"))
    val control = formDef.control("has_shade_trees")
    val itemset = assertNotNull(control.itemset)
    assertEquals("has_shade_trees", itemset.instance_id)
    assertEquals("/root/item", itemset.nodeset_path)
    assertEquals("name", itemset.value_ref)
    assertEquals("label", itemset.label_ref)
    // No Collect One-only attributes: color exists only as instance data.
    assertTrue(control.foreign_attributes.isEmpty())
    assertTrue(formDef.binding("has_shade_trees").foreign_attributes.isEmpty())
    state.preview.startPreview()
    assertNull(state.preview.uiState.value.previewError)
    val options =
      shadeTreeStep(assertNotNull(state.preview.previewController.value)).control.options
    assertEquals(listOf("yes", "no"), options.map { it.value })
    assertEquals(listOf("Yes", "No"), options.map { it.label.text })
    assertEquals("#1E8E3E", options[0].properties["color"])
    assertNull(options[1].properties["color"])
  }

  @Test
  fun xforms_choiceImagesTravelInTheChoiceList() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.setChoiceImage("q3", 0, EditorChoiceImage("image/jpeg", "/9j/4AAQ"))
    val formDef = state.ui.compiledForm()

    val choiceList = assertNotNull(formDef.secondaryInstance("has_shade_trees"))
    assertEquals(
      listOf("data:image/jpeg;base64,/9j/4AAQ", null),
      choiceList.column("collectone_image"),
    )
    assertEquals(listOf("Yes", "No"), choiceList.column("label"))
    assertEquals("label", formDef.control("has_shade_trees").itemset?.label_ref)

    state.preview.startPreview()
    assertNull(state.preview.uiState.value.previewError)
    val options =
      shadeTreeStep(assertNotNull(state.preview.previewController.value)).control.options
    assertEquals(listOf("Yes", "No"), options.map { it.label.text })
    assertEquals("data:image/jpeg;base64,/9j/4AAQ", options[0].properties["collectone_image"])
    assertNull(options[1].properties["collectone_image"])
  }

  @Test
  fun xforms_listsWithoutColorOrImageKeepInlineItems() {
    val form = FormEditorSamples.shadeTreeVisit()
    val before = EditorXFormsGenerator.compile(form).proto
    assertTrue(before.controls().none { it.itemset != null })
    assertTrue(before.model?.secondary_instances.orEmpty().isEmpty())
    assertTrue(before.controls().any { it.choices.isNotEmpty() })

    // Coloring one list leaves every other list's inline items unchanged.
    val state = formEditorViewModel(form)
    state.choices.setChoiceColor("q3", 0, "#1E8E3E")
    val after = state.ui.compiledForm()
    fun controlsAfterQ3(formDef: FormDef) =
      formDef.controls().dropWhile { it.field_ref != "has_shade_trees" }.drop(1)
    assertTrue(controlsAfterQ3(before).isNotEmpty())
    assertEquals(controlsAfterQ3(before), controlsAfterQ3(after))
  }

  @Test
  fun choiceSource_switchesBetweenManualAndDatasetAndExportsItemset() {
    val plotsDataset =
      EditorDataset(
        id = "sample_plots",
        displayName = "Sample plots",
        isMapLayer = true,
        keyProperty = "plot_id",
        labelProperty = "plot_name",
        properties =
          listOf(
            EditorDatasetProperty("plot_id", "Plot ID", EditorPropertyKind.TEXT),
            EditorDatasetProperty("plot_name", "Plot name", EditorPropertyKind.TEXT),
          ),
        rows =
          listOf(
            EditorDatasetRow("P-01", "Plot 01 — Ridge"),
            EditorDatasetRow("P-02", "Plot 02 — Valley"),
          ),
      )
    val speciesDataset =
      EditorDataset(
        id = "tree_species",
        displayName = "Tree species",
        isMapLayer = false,
        keyProperty = "code",
        labelProperty = "common_name",
        properties =
          listOf(
            EditorDatasetProperty("code", "Code", EditorPropertyKind.TEXT),
            EditorDatasetProperty("common_name", "Common name", EditorPropertyKind.TEXT),
          ),
        rows =
          listOf(
            EditorDatasetRow("grevillea", "Silky oak"),
            EditorDatasetRow("cordia", "Cordia"),
          ),
      )
    val state =
      formEditorViewModel(
        form = FormEditorSamples.shadeTreeVisit(),
        datasets = listOf(plotsDataset, speciesDataset),
      )

    // Switch q3 (SELECT_ONE) to Map layer and q6 (SELECT_MULTIPLE) to Data table.
    state.choices.setChoiceSource("q3", ChoiceSource.MAP_LAYER)
    assertEquals(ChoiceSource.MAP_LAYER, state.ui.form.find("q3")?.choiceSource)
    assertEquals("sample_plots", state.ui.form.find("q3")?.choiceDatasetId)
    assertEquals(listOf(plotsDataset), state.ui.choiceDatasetsFor(ChoiceSource.MAP_LAYER))

    state.choices.setChoiceSource("q6", ChoiceSource.DATA_TABLE)
    assertEquals(ChoiceSource.DATA_TABLE, state.ui.form.find("q6")?.choiceSource)
    assertEquals("tree_species", state.ui.form.find("q6")?.choiceDatasetId)
    assertEquals(listOf(speciesDataset), state.ui.choiceDatasetsFor(ChoiceSource.DATA_TABLE))

    // The published form has external secondary instances and itemset controls.
    val formDef = state.ui.compiledForm()
    for (datasetId in listOf("sample_plots", "tree_species")) {
      val instance = assertNotNull(formDef.secondaryInstance(datasetId), datasetId)
      assertEquals("jr://file-csv/$datasetId.csv", instance.uri)
      assertTrue(instance.rows.isEmpty(), datasetId)
      val itemset =
        formDef.controls().mapNotNull { it.itemset }.single { it.instance_id == datasetId }
      assertEquals("/root/item", itemset.nodeset_path)
    }

    // The preview's form embeds dataset rows so the form engine can evaluate itemset options.
    state.preview.startPreview()
    assertNull(state.preview.uiState.value.previewError)
    assertNotNull(state.preview.previewController.value)

    // Renaming a dataset updates choiceDatasetId on questions referencing it.
    state.saveTo.renameTargetDataset("tree_species", "shade_species")
    assertEquals("shade_species", state.ui.form.find("q6")?.choiceDatasetId)

    // Switching back to manual clears choiceDatasetId.
    state.choices.setChoiceSource("q3", ChoiceSource.MANUAL)
    assertEquals(ChoiceSource.MANUAL, state.ui.form.find("q3")?.choiceSource)
    assertNull(state.ui.form.find("q3")?.choiceDatasetId)
  }

  @Test
  fun allowAddEntity_emitsAppearanceAndValidatesDatasetCreationForm() {
    val unlinkedDataset =
      EditorDataset(
        id = "tree_species",
        displayName = "Tree species",
        isMapLayer = false,
        keyProperty = "code",
        labelProperty = "common_name",
        properties = emptyList(),
        rows = listOf(EditorDatasetRow("grevillea", "Silky oak")),
        key = "d_species",
        linkedFormKey = null,
      )
    val linkedDataset =
      unlinkedDataset.copy(
        linkedFormKey = "f_species",
        linkedFormTitle = "Tree species form",
      )

    // With a dataset that has a creation form, allowAddEntity is valid and emits
    // appearance="add-entity".
    val state =
      formEditorViewModel(
        form = FormEditorSamples.shadeTreeVisit(),
        datasets = listOf(linkedDataset),
      )
    state.choices.setChoiceSource("q3", ChoiceSource.DATA_TABLE)
    state.choices.setAllowAddEntity("q3", true)
    assertTrue(state.ui.form.find("q3")?.allowAddEntity == true)
    assertTrue(state.ui.issues.isEmpty())
    assertEquals("add-entity", state.ui.compiledForm().control("has_shade_trees").appearance)

    // If the dataset has no creation form, validator reports an issue.
    val unlinkedForm =
      state.ui.form.copy(
        questions =
          state.ui.form.questions.map {
            if (it.key == "q3") {
              it.copy(
                choiceSource = ChoiceSource.DATA_TABLE,
                choiceDatasetId = "tree_species",
                allowAddEntity = true,
              )
            } else {
              it
            }
          }
      )
    val unlinkedIssues = FormEditorValidator.validate(unlinkedForm, listOf(unlinkedDataset))
    assertTrue(
      unlinkedIssues.any {
        it.questionKey == "q3" &&
          it.message.messageKey == EditorIssueMessage.CHOICE_DATASET_NO_CREATION_FORM_DATA_TABLE
      }
    )

    // Switching back to Manual list clears allowAddEntity.
    state.choices.setChoiceSource("q3", ChoiceSource.MANUAL)
    assertEquals(false, state.ui.form.find("q3")?.allowAddEntity)
  }
}
