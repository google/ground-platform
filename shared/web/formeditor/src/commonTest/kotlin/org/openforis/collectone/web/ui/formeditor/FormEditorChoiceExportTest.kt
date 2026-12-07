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
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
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
    val xml = state.ui.xformsXml

    // pyxform shape: <instance id="list"><root><item><name/><label/><extra/></item></root>.
    assertTrue("""<instance id="has_shade_trees">""" in xml)
    assertTrue("<name>yes</name>" in xml)
    assertTrue("<label>Yes</label>" in xml)
    assertTrue("<color>#1E8E3E</color>" in xml)
    assertTrue("""<itemset nodeset="instance('has_shade_trees')/root/item">""" in xml)
    assertTrue("""<value ref="name"/>""" in xml)
    assertTrue("""<label ref="label"/>""" in xml)
    assertFalse("<itext>" in xml)
    // No Collect One-only attributes or namespaces: color exists only as instance data.
    assertFalse("color=" in xml)
    assertEquals(6, Regex("xmlns").findAll(xml).count())

    val formDef = XFormsXmlSerializer.deserializeFormDef(xml)
    assertTrue(formDef.model!!.secondary_instances.any { it.id == "has_shade_trees" })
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
  fun xforms_choiceImagesUseItextIdLikePyxform() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    state.choices.setChoiceImage("q3", 0, EditorChoiceImage("image/jpeg", "/9j/4AAQ"))
    val xml = state.ui.xformsXml

    assertTrue("<itextId>has_shade_trees-0</itextId>" in xml)
    assertTrue("<itextId>has_shade_trees-1</itextId>" in xml)
    assertTrue("""<text id="has_shade_trees-0">""" in xml)
    assertTrue("""<value form="image">jr://images/has_shade_trees-yes.jpg</value>""" in xml)
    assertTrue("""<label ref="jr:itext(itextId)"/>""" in xml)
    assertFalse("<label>Yes</label>" in xml)

    state.preview.startPreview()
    assertNull(state.preview.uiState.value.previewError)
    val options =
      shadeTreeStep(assertNotNull(state.preview.previewController.value)).control.options
    assertEquals(listOf("Yes", "No"), options.map { it.label.text })
    assertEquals("jr://images/has_shade_trees-yes.jpg", options[0].label.media?.image_uri)
    assertNull(options[1].label.media?.image_uri?.takeIf { it.isNotEmpty() })
  }

  @Test
  fun xforms_listsWithoutColorOrImageKeepInlineItems() {
    val form = FormEditorSamples.shadeTreeVisit()
    val before = EditorXFormsGenerator.toXml(form)
    assertFalse("<itemset" in before)
    assertFalse("<instance id=" in before)
    assertTrue("<item>" in before)

    // Coloring one list leaves every other list's inline items byte-for-byte unchanged.
    val state = formEditorViewModel(form)
    state.choices.setChoiceColor("q3", 0, "#1E8E3E")
    val after = state.ui.xformsXml
    fun bodyAfterQ3(xml: String) =
      xml.substringAfter("""<select1 ref="/data/has_shade_trees">""").substringAfter("</select1>")
    assertEquals(bodyAfterQ3(before), bodyAfterQ3(after))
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

    // Exported XML has external secondary instances and itemset controls.
    val xml = state.ui.xformsXml
    assertTrue("""<instance id="sample_plots" src="jr://file-csv/sample_plots.csv"/>""" in xml, xml)
    assertTrue("""<instance id="tree_species" src="jr://file-csv/tree_species.csv"/>""" in xml, xml)
    assertTrue("""<itemset nodeset="instance('sample_plots')/root/item">""" in xml, xml)
    assertTrue("""<itemset nodeset="instance('tree_species')/root/item">""" in xml, xml)

    // Preview XML embeds dataset rows so the form engine can evaluate itemset options.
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
    val generatedPlots =
      EditorDataset(
        id = "sample_plots",
        displayName = "Sample plots",
        isMapLayer = true,
        keyProperty = "plot_id",
        labelProperty = "plot_id",
        properties = emptyList(),
        key = "d_plots",
        isGenerated = true,
      )

    // With a dataset that has a creation form, allowAddEntity is valid and emits
    // appearance="add-entity".
    val state =
      formEditorViewModel(
        form = FormEditorSamples.shadeTreeVisit(),
        datasets = listOf(linkedDataset, generatedPlots),
      )
    state.choices.setChoiceSource("q3", ChoiceSource.DATA_TABLE)
    state.choices.setAllowAddEntity("q3", true)
    assertTrue(state.ui.form.find("q3")?.allowAddEntity == true)
    assertTrue(state.ui.issues.isEmpty())
    assertTrue(
      """<select1 ref="/data/has_shade_trees" appearance="add-entity">""" in state.ui.xformsXml
    )

    // Switching to a generated dataset clears allowAddEntity; if forced on, validator reports an
    // issue.
    state.choices.setChoiceSource("q3", ChoiceSource.MAP_LAYER)
    assertEquals(false, state.ui.form.find("q3")?.allowAddEntity)
    state.choices.setAllowAddEntity("q3", true)
    assertTrue(
      state.ui.issues.any {
        it.questionKey == "q3" &&
          it.message.messageKey == EditorIssueMessage.CHOICE_DATASET_GENERATED
      }
    )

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
