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
package org.openforis.collectone.core.forms.serialization

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.openforis.collectone.proto.forms.ActionDef
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.EntityDeclaration
import org.openforis.collectone.proto.forms.EntityPropertyMapping
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.forms.ViewComponent

/**
 * The `id` and `sort_order` fields of ProtoForms list items address and order items for sparse
 * mutations; they are not part of the form. XForms XML has no place for them, so a form must
 * serialize to the same XML whatever their values, and the order of the XML must follow the order
 * of the lists, not `sort_order`.
 *
 * `SecondaryInstance.id` is not one of these fields: it is the XForms instance id
 * (`instance('id')`).
 */
class XFormsSyncBookkeepingNotSerializedTest {

  @Test
  fun testIdAndSortOrderOfKeyedItemsDoNotChangeXml() {
    val bookkeeping = Bookkeeping()

    val decorated = bookkeeping.applyTo(baselineForm)

    assertNotEquals(baselineForm, decorated)
    assertEquals(
      expected = XFormsXmlSerializer.serialize(baselineForm, prettyPrint = true),
      actual = XFormsXmlSerializer.serialize(decorated, prettyPrint = true),
    )
  }

  @Test
  fun testFixtureHasEveryKindOfKeyedItem() {
    val bookkeeping = Bookkeeping()

    bookkeeping.applyTo(baselineForm)

    // Without an item of a kind, the test above says nothing about that kind.
    for (kind in KEYED_ITEM_KINDS) {
      assertTrue((bookkeeping.decoratedByKind[kind] ?: 0) > 0, "Fixture has no $kind")
    }
    assertEquals(KEYED_ITEM_KINDS.toSet(), bookkeeping.decoratedByKind.keys)
  }

  @Test
  fun testParentQuestionKeyOfControlDoesNotChangeXml() {
    val withParentKey =
      baselineForm.copy(
        view =
          baselineForm.view?.let { view ->
            view.copy(components = view.components.map { it.withParentQuestionKey("plot_name") })
          }
      )

    assertNotEquals(baselineForm, withParentKey)
    assertEquals(
      expected = XFormsXmlSerializer.serialize(baselineForm, prettyPrint = true),
      actual = XFormsXmlSerializer.serialize(withParentKey, prettyPrint = true),
    )
  }

  private fun ViewComponent.withParentQuestionKey(key: String): ViewComponent =
    copy(
      control = control?.copy(parent_question_key = key),
      group =
        group?.let { g -> g.copy(components = g.components.map { it.withParentQuestionKey(key) }) },
      repeat =
        repeat?.let { r ->
          r.copy(components = r.components.map { it.withParentQuestionKey(key) })
        },
    )

  /**
   * Sets a distinct `id` and a non-zero `sort_order` on every keyed item of a form. `sort_order`
   * counts down, so the items of each list get the reverse of their list order: a serializer that
   * sorted by it would write them backwards.
   */
  private class Bookkeeping {
    val decoratedByKind = mutableMapOf<String, Int>()
    private var nextId = 0
    private var nextSortOrder = FIRST_SORT_ORDER

    private fun id(kind: String): String {
      decoratedByKind[kind] = (decoratedByKind[kind] ?: 0) + 1
      return "bookkeeping-${nextId++}"
    }

    private fun sortOrder(): Int = nextSortOrder--

    fun applyTo(form: FormDef): FormDef {
      id("FormDef")
      return form.copy(
        sort_order = sortOrder(),
        model = form.model?.let { model(it) },
        view = form.view?.let { view -> view.copy(components = view.components.map(::component)) },
      )
    }

    private fun model(model: ModelDef): ModelDef =
      model.copy(
        primary_instance =
          model.primary_instance?.let { primary ->
            primary.copy(
              record_schema =
                primary.record_schema?.let { schema ->
                  schema.copy(fields = schema.fields.map(::fieldDefinition))
                },
              default_values = primary.default_values?.let(::recordNode),
            )
          },
        secondary_instances =
          model.secondary_instances.map { secondary ->
            id("SecondaryInstance")
            secondary.copy(sort_order = sortOrder(), rows = secondary.rows.map(::recordNode))
          },
        bindings = model.bindings.map(::binding),
        translations =
          model.translations?.let { catalog ->
            catalog.copy(
              languages =
                catalog.languages.map { language ->
                  id("LanguageTranslation")
                  language.copy(sort_order = sortOrder())
                }
            )
          },
        actions = model.actions.map(::action),
        entities = model.entities.map(::entity),
      )

    private fun fieldDefinition(field: FieldDefinition): FieldDefinition =
      field.copy(
        id = id("FieldDefinition"),
        sort_order = sortOrder(),
        fields = field.fields.map(::fieldDefinition),
      )

    private fun recordNode(node: RecordNode): RecordNode =
      node.copy(
        id = id("RecordNode"),
        sort_order = sortOrder(),
        fields = node.fields.mapValues { (_, value) -> fieldValue(value) },
      )

    private fun fieldValue(value: FieldValue): FieldValue =
      value.copy(
        node_value = value.node_value?.let(::recordNode),
        repeat_value =
          value.repeat_value?.let { RecordNodeList(nodes = it.nodes.map(::recordNode)) },
      )

    private fun binding(binding: FieldBinding): FieldBinding =
      binding.copy(
        id = id("FieldBinding"),
        foreign_attributes =
          binding.foreign_attributes.map { it.copy(id = id("ForeignAttribute")) },
      )

    private fun action(action: ActionDef): ActionDef =
      action.copy(id = id("ActionDef"), sort_order = sortOrder())

    private fun entity(entity: EntityDeclaration): EntityDeclaration =
      entity.copy(
        id = id("EntityDeclaration"),
        property_mappings =
          entity.property_mappings.map { it.copy(id = id("EntityPropertyMapping")) },
      )

    private fun component(component: ViewComponent): ViewComponent =
      component.copy(
        id = id("ViewComponent"),
        sort_order = sortOrder(),
        control = component.control?.let(::control),
        group =
          component.group?.let { group ->
            group.copy(
              label = group.label?.let(::label),
              components = group.components.map(::component),
            )
          },
        repeat =
          component.repeat?.let { repeat ->
            repeat.copy(
              label = repeat.label?.let(::label),
              components = repeat.components.map(::component),
              actions = repeat.actions.map(::action),
            )
          },
      )

    private fun control(control: ControlDef): ControlDef =
      control.copy(
        label = control.label?.let(::label),
        hint = control.hint?.let(::label),
        choices = control.choices.map(::choice),
        actions = control.actions.map(::action),
      )

    private fun choice(choice: ChoiceItem): ChoiceItem =
      choice.copy(
        id = id("ChoiceItem"),
        sort_order = sortOrder(),
        label = choice.label?.let(::label),
      )

    private fun label(label: LabelDef): LabelDef =
      label.copy(outputs = label.outputs.map { it.copy(id = id("OutputFragment")) })
  }

  private companion object {
    const val FIRST_SORT_ORDER = 1000

    val KEYED_ITEM_KINDS =
      listOf(
        "FormDef",
        "FieldDefinition",
        "RecordNode",
        "SecondaryInstance",
        "FieldBinding",
        "ForeignAttribute",
        "LanguageTranslation",
        "ActionDef",
        "EntityDeclaration",
        "EntityPropertyMapping",
        "OutputFragment",
        "ChoiceItem",
        "ViewComponent",
      )

    val FORM_XML =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml" xmlns:jr="http://openrosa.org/javarosa" xmlns:odk="http://www.opendatakit.org/xforms" xmlns:entities="http://www.opendatakit.org/xforms/entities" xmlns:acme="http://example.org/acme">
        <h:head>
          <h:title>Tree Census</h:title>
          <model odk:xforms-version="1.0.0">
            <itext>
              <translation lang="English" default="true()">
                <text id="species:label">
                  <value>Species</value>
                </text>
              </translation>
              <translation lang="French">
                <text id="species:label">
                  <value>Espèce</value>
                </text>
              </translation>
            </itext>
            <instance>
              <data id="tree_census" version="1">
                <plot_name/>
                <plot_count>2</plot_count>
                <species/>
                <tree>
                  <height_m/>
                </tree>
                <meta>
                  <instanceID/>
                  <entity dataset="trees" id="" create="1">
                    <label>/data/plot_name</label>
                  </entity>
                </meta>
              </data>
            </instance>
            <instance id="soil_types">
              <root>
                <item>
                  <name>clay</name>
                  <label>Clay</label>
                </item>
                <item>
                  <name>sand</name>
                  <label>Sand</label>
                </item>
              </root>
            </instance>
            <bind nodeset="/data/plot_name" type="string" entities:saveto="plot" acme:audit="yes"/>
            <bind nodeset="/data/plot_count" type="int"/>
            <bind nodeset="/data/species" type="string"/>
            <bind nodeset="/data/tree/height_m" type="decimal"/>
            <bind nodeset="/data/meta/instanceID" type="string" readonly="true()" jr:preload="uid"/>
            <setvalue event="odk-instance-first-load" ref="/data/plot_name" value="'P1'"/>
            <setvalue event="odk-instance-first-load" ref="/data/plot_count" value="3"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/plot_name">
            <label>Plot</label>
          </input>
          <input ref="/data/plot_count">
            <label>Number of plots</label>
          </input>
          <select1 ref="/data/species">
            <label ref="jr:itext('species:label')"/>
            <item>
              <label>Oak</label>
              <value>oak</value>
            </item>
            <item>
              <label>Elm</label>
              <value>elm</value>
            </item>
          </select1>
          <group ref="/data/tree">
            <label>Trees in <output value="/data/plot_name"/></label>
            <repeat nodeset="/data/tree">
              <input ref="/data/tree/height_m">
                <label>Height</label>
              </input>
            </repeat>
          </group>
        </h:body>
      </h:html>
      """
        .trimIndent()

    /**
     * The parsed fixture, with one entity property mapping added when the parser produces none (it
     * records `entities:saveto` on the binding), so that kind of keyed item is covered too.
     */
    val baselineForm: FormDef by lazy {
      val parsed = XFormsXmlSerializer.deserializeFormDef(FORM_XML)
      val model = checkNotNull(parsed.model)
      parsed.copy(
        model =
          model.copy(
            entities =
              model.entities.map { entity ->
                if (entity.property_mappings.isNotEmpty()) {
                  entity
                } else {
                  entity.copy(
                    property_mappings =
                      listOf(
                        EntityPropertyMapping(
                          entity_property = "plot",
                          source_field_path = "plot_name",
                        )
                      )
                  )
                }
              }
          )
      )
    }
  }
}
