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
package org.openforis.collectone.core.forms.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.buildRecordNode
import org.openforis.collectone.core.forms.model.ControlState
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * Characterizes how the engine turns a [ViewDef] into the [ControlState] list the form runners
 * render: synthetic paths, inherited relevance and choice resolution.
 */
class ViewMaterializationTest {

  @Test
  fun controlWithoutFieldRef_getsSyntheticPathFromItsPosition() {
    val state = FormEngine.initialize(viewForm)

    assertEquals("/data/_control_0", state.control(0).canonicalPath)
  }

  @Test
  fun unboundTrigger_isReadOnly() {
    val state = FormEngine.initialize(viewForm)

    assertTrue(state.control(0).fieldState.isReadOnly)
  }

  @Test
  fun control_resolvesHint() {
    val state = FormEngine.initialize(viewForm)

    assertEquals("Pick one", state.control(1).hint?.text)
  }

  @Test
  fun staticChoice_withoutParentValue_readsParentFromProperties() {
    val state = FormEngine.initialize(viewForm)

    val option = state.control(1).options.single { it.value == "north" }
    assertEquals("region_a", option.parentValue)
  }

  @Test
  fun staticChoice_withoutLabel_usesItsValueAsLabel() {
    val state = FormEngine.initialize(viewForm)

    val option = state.control(1).options.single { it.value == "south" }
    assertEquals("south", option.label.text)
  }

  @Test
  fun nonRelevantControl_listsNoOptions() {
    val state = FormEngine.initialize(viewForm).hideZone()

    assertFalse(state.control(1).isRelevant)
    assertTrue(state.control(1).options.isEmpty())
  }

  @Test
  fun nonRelevantParentNode_marksChildControlNonRelevant() {
    val state = FormEngine.initialize(viewForm).hideZone()

    assertFalse(state.control(2).isRelevant)
  }

  private fun FormState.hideZone(): FormState =
    FormEngine.updateFieldValue(
      this,
      "/data/show_zone",
      FieldValue(scalar_value = TypedValue(string_value = "no")),
    )

  private fun FormState.control(index: Int): ControlState = controls[index]

  private val viewForm: FormDef =
    FormDef(
      form_id = "view_materialization",
      model =
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "data",
                  fields =
                    listOf(
                      FieldDefinition(name = "show_zone", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(name = "zone", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(
                        name = "zone_details",
                        type = DataType.DATA_TYPE_MESSAGE,
                        fields =
                          listOf(FieldDefinition(name = "area", type = DataType.DATA_TYPE_INT32)),
                      ),
                    ),
                ),
              default_values = buildRecordNode { string("show_zone", "yes") },
            ),
          bindings =
            listOf(
              FieldBinding(
                field_path = "zone",
                type = DataType.DATA_TYPE_STRING,
                relevant_expression = "/data/show_zone = 'yes'",
              ),
              FieldBinding(
                field_path = "zone_details",
                type = DataType.DATA_TYPE_MESSAGE,
                relevant_expression = "/data/show_zone = 'yes'",
              ),
            ),
        ),
      view =
        ViewDef(
          components =
            listOf(
              ViewComponent(
                control =
                  ControlDef(type = ControlType.CONTROL_TYPE_TRIGGER, label = LabelDef(text = "Go"))
              ),
              ViewComponent(
                control =
                  ControlDef(
                    field_ref = "zone",
                    type = ControlType.CONTROL_TYPE_SELECT_ONE,
                    hint = LabelDef(text = "Pick one"),
                    choices =
                      listOf(
                        ChoiceItem(
                          value_ = "north",
                          label = LabelDef(text = "North"),
                          properties = mapOf("parent" to "region_a"),
                        ),
                        ChoiceItem(value_ = "south"),
                      ),
                  )
              ),
              ViewComponent(
                control =
                  ControlDef(field_ref = "zone_details/area", type = ControlType.CONTROL_TYPE_INPUT)
              ),
            )
        ),
    )
}
