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
package org.openforis.collectone.core.forms.model

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GroupDef
import org.openforis.collectone.proto.forms.RepeatDef
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

class FormComponentVisitorTest {
  private fun sampleForm(): FormDef =
    FormDef(
      form_id = "test_form",
      view =
        ViewDef(
          components =
            listOf(
              ViewComponent(
                control = ControlDef(field_ref = "top_field", type = ControlType.CONTROL_TYPE_INPUT)
              ),
              ViewComponent(
                group =
                  GroupDef(
                    field_ref = "grp",
                    components =
                      listOf(
                        ViewComponent(
                          control =
                            ControlDef(field_ref = "a", type = ControlType.CONTROL_TYPE_INPUT)
                        ),
                        ViewComponent(
                          repeat =
                            RepeatDef(
                              field_ref = "rep",
                              components =
                                listOf(
                                  ViewComponent(
                                    control =
                                      ControlDef(
                                        field_ref = "b",
                                        type = ControlType.CONTROL_TYPE_INPUT,
                                      )
                                  )
                                ),
                            )
                        ),
                      ),
                  )
              ),
              ViewComponent(), // empty component is safely ignored
              ViewComponent(
                control =
                  ControlDef(field_ref = "tail_field", type = ControlType.CONTROL_TYPE_INPUT)
              ),
            )
        ),
    )

  @Test
  fun visitorWalksInDocumentOrderWithEnterAndExitCallbacks() {
    val events = mutableListOf<String>()
    sampleForm()
      .walkComponents(
        object : FormComponentVisitor {
          override fun onControl(control: ControlDef) {
            events += "control:${control.field_ref}"
          }

          override fun onGroupEnter(group: GroupDef) {
            events += "groupEnter:${group.field_ref}"
          }

          override fun onGroupExit(group: GroupDef) {
            events += "groupExit:${group.field_ref}"
          }

          override fun onRepeatEnter(repeat: RepeatDef) {
            events += "repeatEnter:${repeat.field_ref}"
          }

          override fun onRepeatExit(repeat: RepeatDef) {
            events += "repeatExit:${repeat.field_ref}"
          }
        }
      )

    assertEquals(
      listOf(
        "control:top_field",
        "groupEnter:grp",
        "control:a",
        "repeatEnter:rep",
        "control:b",
        "repeatExit:rep",
        "groupExit:grp",
        "control:tail_field",
      ),
      events,
    )
  }

  @Test
  fun lambdaWalkComponentsVisitsPreOrder() {
    val visited = mutableListOf<String>()
    sampleForm()
      .walkComponents(
        onControl = { visited += "c:${it.field_ref}" },
        onGroup = { visited += "g:${it.field_ref}" },
        onRepeat = { visited += "r:${it.field_ref}" },
      )

    assertEquals(
      listOf("c:top_field", "g:grp", "c:a", "r:rep", "c:b", "c:tail_field"),
      visited,
    )
  }

  @Test
  fun contextualWalkThreadsContextThroughNestedContainers() {
    val paths = mutableListOf<String>()
    sampleForm()
      .walkComponentsWithContext(
        initialContext = "",
        onControl = { control, prefix ->
          paths += if (prefix.isEmpty()) control.field_ref else "$prefix/${control.field_ref}"
        },
        onGroup = { group, prefix ->
          if (prefix.isEmpty()) group.field_ref else "$prefix/${group.field_ref}"
        },
        onRepeat = { repeat, prefix ->
          if (prefix.isEmpty()) repeat.field_ref else "$prefix/${repeat.field_ref}"
        },
      )

    assertEquals(listOf("top_field", "grp/a", "grp/rep/b", "tail_field"), paths)
  }

  @Test
  fun allControlsReturnsControlsInDocumentOrder() {
    val form = sampleForm()
    val expected = listOf("top_field", "a", "b", "tail_field")
    assertEquals(expected, form.allControls().map { it.field_ref })
    assertEquals(expected, form.view?.components.orEmpty().allControls().map { it.field_ref })
  }

  @Test
  fun nullViewIsHandledGracefully() {
    val emptyForm = FormDef(form_id = "empty", view = null)
    var count = 0
    emptyForm.walkComponents(
      object : FormComponentVisitor {
        override fun onControl(control: ControlDef) {
          count++
        }
      }
    )
    emptyForm.walkComponents(onControl = { count++ })
    emptyForm.walkComponentsWithContext(initialContext = Unit, onControl = { _, _ -> count++ })
    assertEquals(0, count)
    assertEquals(emptyList(), emptyForm.allControls())
  }
}
