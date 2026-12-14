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
package org.openforis.collectone.app.domain.importer

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Buffer
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * Forms saved before question groups and repeats were removed: their `ViewComponent`s still carry
 * the group (field 2) or repeat (field 3) as unknown fields, and [FormImport] flattens them into
 * top-level questions. A `<group>` in an XForms XML body is not: it is skipped, with a note.
 */
class LegacyGroupImportTest {
  private fun text(ref: String, label: String = ref) =
    ViewComponent(
      control =
        ControlDef(
          field_ref = ref,
          type = ControlType.CONTROL_INPUT,
          label = LabelDef(text = label),
        )
    )

  private fun yesNo(ref: String, label: String = ref) =
    ViewComponent(
      control =
        ControlDef(
          field_ref = ref,
          type = ControlType.CONTROL_SELECT_ONE,
          label = LabelDef(text = label),
          choices =
            listOf(
              ChoiceItem(value_ = "yes", label = LabelDef(text = "Yes")),
              ChoiceItem(value_ = "no", label = LabelDef(text = "No")),
            ),
        )
    )

  /** A component as the removed `group` (tag 2) or `repeat` (tag 3) field of `ViewComponent`. */
  private fun legacyContainer(
    containerTag: Int,
    componentsTag: Int,
    ref: String,
    label: String,
    children: List<ViewComponent>,
  ): ViewComponent {
    val container = Buffer()
    val containerWriter = ProtoWriter(container)
    ProtoAdapter.STRING.encodeWithTag(containerWriter, FIELD_REF_TAG, ref)
    LabelDef.ADAPTER.encodeWithTag(containerWriter, LABEL_TAG, LabelDef(text = label))
    children.forEach { ViewComponent.ADAPTER.encodeWithTag(containerWriter, componentsTag, it) }
    val component = Buffer()
    ProtoAdapter.BYTES.encodeWithTag(
      ProtoWriter(component),
      containerTag,
      container.readByteString(),
    )
    return ViewComponent(unknownFields = component.readByteString())
  }

  private fun group(ref: String, label: String, vararg children: ViewComponent) =
    legacyContainer(GROUP_TAG, GROUP_COMPONENTS_TAG, ref, label, children.toList())

  private fun repeat(ref: String, label: String, vararg children: ViewComponent) =
    legacyContainer(REPEAT_TAG, REPEAT_COMPONENTS_TAG, ref, label, children.toList())

  private fun bind(path: String, relevant: String = "", type: DataType = DataType.TYPE_STRING) =
    FieldBinding(field_path = path, type = type, relevant_expression = relevant)

  /**
   * A stored Form with [components] and [bindings], encoded and decoded again as it is when read
   * from storage.
   */
  private fun storedForm(
    vararg components: ViewComponent,
    bindings: List<FieldBinding> = emptyList(),
  ): FormDef {
    val form =
      FormDef(
        form_id = "plot_visit",
        title = "Plot visit",
        model = ModelDef(bindings = bindings),
        view = ViewDef(components = components.toList()),
      )
    return FormDef.ADAPTER.decode(FormDef.ADAPTER.encode(form))
  }

  private fun import(form: FormDef): ImportedForm = FormImport.fromFormDef(form)

  private fun ImportedForm.names() = form.questions.map { it.name }

  private fun ImportedForm.question(name: String): EditorQuestion =
    assertNotNull(form.questions.firstOrNull { it.name == name }, name)

  @Test
  fun storedGroup_decodesAsUnknownFieldsOfItsComponent() {
    val stored = storedForm(group("plot", "Plot details", text("plot_name")))

    val component = assertNotNull(stored.view).components.single()

    assertNull(component.control)
    assertNull(component.raw_element)
    assertTrue(component.unknownFields.size > 0)
  }

  @Test
  fun group_importsItsQuestionsInPlaceAsTopLevelQuestions() {
    val stored =
      storedForm(
        text("visit_code", "Visit code"),
        group("plot", "Plot details", text("plot_name", "Plot name"), text("plot_owner", "Owner")),
        text("notes", "Notes"),
        bindings =
          listOf(
            bind("visit_code"),
            bind("plot/plot_name"),
            bind("plot/plot_owner"),
            bind("notes"),
          ),
      )

    val imported = import(stored)

    assertEquals(listOf("visit_code", "plot_name", "plot_owner", "notes"), imported.names())
    assertEquals(
      listOf("Visit code", "Plot name", "Owner", "Notes"),
      imported.form.questions.map { it.label },
    )
    assertEquals(emptyList(), imported.notes)
    assertEquals(emptyList(), imported.form.deletedQuestions)
  }

  @Test
  fun repeat_importsItsQuestionsOnce_andSaysSo() {
    val stored =
      storedForm(
        text("visit_code"),
        repeat("trees", "Trees", text("species"), text("height")),
        text("notes"),
        bindings =
          listOf(
            bind("visit_code"),
            bind("trees/species"),
            bind("trees/height", type = DataType.TYPE_DOUBLE),
            bind("notes"),
          ),
      )

    val imported = import(stored)

    assertEquals(listOf("visit_code", "species", "height", "notes"), imported.names())
    assertEquals(
      listOf("Repeated group \"Trees\" isn't supported; its questions were imported once."),
      imported.notes,
    )
  }

  @Test
  fun conditionalGroup_givesItsDisplayLogicToQuestionsWithoutTheirOwn() {
    val stored =
      storedForm(
        yesNo("has_trees"),
        yesNo("has_shade"),
        group("trees", "Trees", text("species"), text("shade_species")),
        bindings =
          listOf(
            bind("has_trees"),
            bind("has_shade"),
            bind("trees", relevant = "/data/has_trees = 'yes'"),
            bind("trees/species"),
            bind("trees/shade_species", relevant = "/data/has_shade = 'yes'"),
          ),
      )

    val imported = import(stored)

    assertEquals(listOf("has_trees", "has_shade", "species", "shade_species"), imported.names())
    assertEquals(
      EditorRelevance(imported.question("has_trees").key, RelevanceOperator.EQUALS, "yes"),
      imported.question("species").relevance,
    )
    // A question with its own display logic keeps it; the group's is dropped, with a note.
    assertEquals(
      EditorRelevance(imported.question("has_shade").key, RelevanceOperator.EQUALS, "yes"),
      imported.question("shade_species").relevance,
    )
    assertEquals(
      listOf(
        "\"shade_species\" keeps its own display logic; that of its group " +
          "(\"/data/has_trees = 'yes'\") was dropped."
      ),
      imported.notes,
    )
  }

  @Test
  fun nestedGroupsAndRepeats_areFlattenedToo() {
    val stored =
      storedForm(
        yesNo("has_trees"),
        group(
          "plot",
          "Plot details",
          text("plot_name"),
          group("soil", "Soil", text("soil_type")),
          repeat("trees", "Trees", text("species")),
          text("plot_owner"),
        ),
        bindings =
          listOf(
            bind("has_trees"),
            bind("plot", relevant = "/data/has_trees = 'yes'"),
            bind("plot/plot_name"),
            bind("plot/soil/soil_type"),
            bind("plot/trees/species"),
            bind("plot/plot_owner"),
          ),
      )

    val imported = import(stored)

    assertEquals(
      listOf("has_trees", "plot_name", "soil_type", "species", "plot_owner"),
      imported.names(),
    )
    assertEquals(
      listOf("Repeated group \"Trees\" isn't supported; its questions were imported once."),
      imported.notes,
    )
    // The outer group's display logic reaches the questions of the groups inside it.
    val expected =
      EditorRelevance(imported.question("has_trees").key, RelevanceOperator.EQUALS, "yes")
    assertEquals(
      listOf(null, expected, expected, expected, expected),
      imported.form.questions.map { it.relevance },
    )
  }

  @Test
  fun expressionReferringToAQuestionInAGroup_resolvesToTheImportedQuestion() {
    val stored =
      storedForm(
        group("plot", "Plot details", yesNo("has_trees"), text("plot_name")),
        text("species"),
        text("notes"),
        bindings =
          listOf(
            bind("plot/has_trees"),
            bind("plot/plot_name"),
            bind("species", relevant = "/data/plot/has_trees = 'yes'"),
            bind("notes", relevant = "string-length(/data/plot/plot_name) > 0"),
          ),
      )

    val imported = import(stored)

    assertEquals(listOf("has_trees", "plot_name", "species", "notes"), imported.names())
    assertEquals(
      EditorRelevance(imported.question("has_trees").key, RelevanceOperator.EQUALS, "yes"),
      imported.question("species").relevance,
    )
    assertEquals(
      EditorRelevance(imported.question("plot_name").key, RelevanceOperator.IS_ANSWERED),
      imported.question("notes").relevance,
    )
    assertEquals(emptyList(), imported.notes)
  }

  @Test
  fun importedForm_isExportedWithOnlyTopLevelControls() {
    val stored =
      storedForm(
        yesNo("has_trees"),
        group("plot", "Plot details", text("plot_name"), group("soil", "Soil", text("soil_type"))),
        repeat("trees", "Trees", text("species")),
        text("notes"),
        bindings =
          listOf(
            bind("has_trees"),
            bind("plot/plot_name"),
            bind("plot/soil/soil_type"),
            bind("trees", relevant = "/data/has_trees = 'yes'"),
            bind("trees/species"),
            bind("notes", relevant = "string-length(/data/plot/plot_name) > 0"),
          ),
      )
    val imported = import(stored)
    val names = listOf("has_trees", "plot_name", "soil_type", "species", "notes")
    assertEquals(names, imported.names())

    val exported = EditorXFormsGenerator.compile(imported.form).proto

    val components = assertNotNull(exported.view).components
    assertEquals(names, components.map { it.control?.field_ref })
    assertTrue(components.all { it.unknownFields.size == 0 })
    val relevantByPath =
      assertNotNull(exported.model)
        .bindings
        .filter { it.relevant_expression.isNotBlank() }
        .associate { it.field_path to it.relevant_expression }
    assertEquals(
      mapOf(
        "species" to "/data/has_trees = 'yes'",
        "notes" to "string-length(/data/plot_name) > 0",
      ),
      relevantByPath,
    )

    // What the exported XML reads back as is the same flat Form.
    val reimported = assertNotNull(FormImport.fromXml(EditorXFormsGenerator.toXml(imported.form)))
    assertEquals(names, reimported.names())
    assertEquals(
      imported.form.questions.map { it.relevance },
      reimported.form.questions.map { it.relevance },
    )
    assertEquals(emptyList(), reimported.notes)
  }

  @Test
  fun groupInAnXFormsXmlBody_isSkippedWithANote() {
    val xml =
      """
      <?xml version="1.0"?>
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
        <h:head>
          <h:title>Plot visit</h:title>
          <model>
            <instance>
              <data id="plot_visit">
                <visit_code/>
                <plot><plot_name/></plot>
              </data>
            </instance>
            <bind nodeset="/data/visit_code" type="string"/>
            <bind nodeset="/data/plot/plot_name" type="string"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/visit_code"><label>Visit code</label></input>
          <group ref="/data/plot">
            <label>Plot details</label>
            <input ref="/data/plot/plot_name"><label>Plot name</label></input>
          </group>
        </h:body>
      </h:html>
      """
        .trimIndent()

    val imported = assertNotNull(FormImport.fromXml(xml))

    assertEquals(listOf("visit_code"), imported.names())
    assertEquals(listOf("<group> isn't supported by the editor and was skipped."), imported.notes)
  }

  private companion object {
    const val GROUP_TAG = 2
    const val REPEAT_TAG = 3
    const val FIELD_REF_TAG = 1
    const val LABEL_TAG = 2
    const val GROUP_COMPONENTS_TAG = 5
    const val REPEAT_COMPONENTS_TAG = 6
  }
}
