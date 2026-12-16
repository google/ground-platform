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
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.engine.FormEngine
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.RepeatDef
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

class NodePathTest {
  @Test
  fun propertiesOnEmptyAndRoot() {
    assertTrue(NodePath.EMPTY.isEmpty)
    assertTrue(NodePath.EMPTY.isBlank)
    assertFalse(NodePath.EMPTY.isAbsolute)
    assertTrue(NodePath.EMPTY.isRelative)
    assertEquals(emptyList(), NodePath.EMPTY.segments)
    assertEquals(0, NodePath.EMPTY.depth)
    assertEquals("", NodePath.EMPTY.leafName)
    assertNull(NodePath.EMPTY.parent)

    assertFalse(NodePath.ROOT.isEmpty)
    assertFalse(NodePath.ROOT.isBlank)
    assertTrue(NodePath.ROOT.isAbsolute)
    assertFalse(NodePath.ROOT.isRelative)
    assertEquals(emptyList(), NodePath.ROOT.segments)
    assertEquals(0, NodePath.ROOT.depth)
    assertEquals("", NodePath.ROOT.leafName)
    assertNull(NodePath.ROOT.parent)

    assertTrue(NodePath("   ").isBlank)
    assertFalse(NodePath("   ").isEmpty)
  }

  @Test
  fun segmentsDepthAndLeafName() {
    val canonical = NodePath("/household/person[2]/age")
    assertTrue(canonical.isAbsolute)
    assertFalse(canonical.isRelative)
    assertEquals(listOf("household", "person[2]", "age"), canonical.segments)
    assertEquals(3, canonical.depth)
    assertEquals("age", canonical.leafName)

    val trailing = NodePath("/household/person[1]/")
    assertEquals(listOf("household", "person[1]"), trailing.segments)
    assertEquals("person[1]", trailing.leafName)

    val relative = NodePath("person/age")
    assertTrue(relative.isRelative)
    assertEquals(listOf("person", "age"), relative.segments)
    assertEquals(2, relative.depth)
    assertEquals("age", relative.leafName)

    assertEquals("age", NodePath("age").leafName)
  }

  @Test
  fun parentResolution() {
    assertEquals(NodePath("/household/person[2]"), NodePath("/household/person[2]/age").parent)
    assertEquals(NodePath("/household"), NodePath("/household/person[2]").parent)
    assertEquals(NodePath.ROOT, NodePath("/household").parent)
    assertEquals(NodePath.ROOT, NodePath("/household/").parent)
    assertNull(NodePath.ROOT.parent)

    assertEquals(NodePath("a/b"), NodePath("a/b/c").parent)
    assertEquals(NodePath("a"), NodePath("a/b").parent)
    assertNull(NodePath("a").parent)
    assertNull(NodePath.EMPTY.parent)
  }

  @Test
  fun childAndIndexed() {
    assertEquals(NodePath("/data/age"), NodePath("/data").child("age"))
    assertEquals(NodePath("/data/age"), NodePath("/data/").child("/age/"))
    assertEquals(NodePath("/data"), NodePath.ROOT.child("data"))
    assertEquals(NodePath("age"), NodePath.EMPTY.child("age"))
    assertEquals(NodePath("person/age"), NodePath("person").child("age"))
    assertEquals(NodePath("/data"), NodePath("/data").child("   "))
    assertEquals(NodePath("/data"), NodePath("/data").child("/"))

    assertEquals(NodePath("/data/person[1]"), NodePath("/data/person").indexed(1))
    assertEquals(NodePath("/data/person[3]"), NodePath("/data/person/").indexed(3))
    assertFailsWith<IllegalArgumentException> { NodePath("/data/person").indexed(0) }
    assertFailsWith<IllegalArgumentException> { NodePath("/data/person").indexed(-2) }
    assertFailsWith<IllegalArgumentException> { NodePath.EMPTY.indexed(1) }
    assertFailsWith<IllegalArgumentException> { NodePath.ROOT.indexed(1) }
  }

  @Test
  fun normalizedResolvesSlashesAndDotSegments() {
    assertEquals(NodePath.EMPTY, NodePath("").normalized())
    assertEquals(NodePath.EMPTY, NodePath("   ").normalized())
    assertEquals(NodePath.EMPTY, NodePath(".").normalized())
    assertEquals(NodePath.ROOT, NodePath("/").normalized())
    assertEquals(NodePath.ROOT, NodePath("///").normalized())
    assertEquals(NodePath.ROOT, NodePath("/./..").normalized())

    assertEquals(
      NodePath("/data/person[1]/age"),
      NodePath("  /data//person[1]/./age/  ").normalized(),
    )
    assertEquals(NodePath("/data/age"), NodePath("/data/group/../age").normalized())
    assertEquals(NodePath("/data"), NodePath("/../../data").normalized())
    assertEquals(NodePath("a/b"), NodePath("./a/b/").normalized())
    assertEquals(NodePath("../sibling"), NodePath("../sibling").normalized())
    assertEquals(NodePath("../../a"), NodePath("../../a").normalized())
    assertEquals(NodePath("b"), NodePath("a/../b").normalized())
  }

  @Test
  fun withoutPredicatesAndRootConversions() {
    assertEquals(
      NodePath("/household/person/child/age"),
      NodePath("/household/person[2]/child[1]/age").withoutPredicates(),
    )
    assertEquals(NodePath("person/age"), NodePath("person[2]/age").withoutPredicates())
    assertEquals(NodePath.ROOT, NodePath.ROOT.withoutPredicates())
    assertEquals(NodePath.EMPTY, NodePath.EMPTY.withoutPredicates())

    assertEquals(NodePath("data/age"), NodePath("/data/age").toRelative())
    assertEquals(NodePath("data/age"), NodePath("data/age").toRelative())
    assertEquals(NodePath("/data/age"), NodePath("data/age").toAbsolute())
    assertEquals(NodePath("/data/age"), NodePath("/data/age").toAbsolute())
    assertEquals(NodePath.ROOT, NodePath.EMPTY.toAbsolute())
  }

  @Test
  fun startsWithMatchesOnSegmentBoundaries() {
    assertTrue(NodePath("/data/person/age").startsWith(NodePath("/data/person")))
    assertTrue(NodePath("/data/person").startsWith(NodePath("/data/person")))
    assertTrue(NodePath("/data/person").startsWith(NodePath.ROOT))
    assertFalse(NodePath("/data/person_name").startsWith(NodePath("/data/person")))
    assertFalse(NodePath("/data/person").startsWith(NodePath("data/person")))
    assertFalse(NodePath("/data").startsWith(NodePath("/data/person")))
    assertTrue(NodePath("person/age").startsWith(NodePath("person")))
    assertTrue(NodePath("person/age").startsWith(NodePath.EMPTY))
  }

  @Test
  fun factoriesEqualityOrderingAndToString() {
    assertEquals(NodePath("/data/age"), NodePath.parseOrNull("  /data/age  "))
    assertNull(NodePath.parseOrNull(null))
    assertNull(NodePath.parseOrNull(""))
    assertNull(NodePath.parseOrNull("   "))

    assertEquals(NodePath("/data/person/age"), NodePath.of("data", "person", "age"))
    assertEquals(
      NodePath("person/age"),
      NodePath.of("/person/", "", " age ", absolute = false),
    )
    assertEquals(NodePath.ROOT, NodePath.of())
    assertEquals(NodePath.EMPTY, NodePath.of(absolute = false))

    val a = NodePath("/data/a")
    val a2 = NodePath("/data/a")
    val b = NodePath("/data/b")
    assertEquals(a, a2)
    assertEquals(a.hashCode(), a2.hashCode())
    assertNotEquals(a, b)
    assertTrue(a < b)
    assertEquals("/data/a", a.toString())
  }

  private fun sampleFormDef(): FormDef =
    FormDef(
      form_id = "sample_form",
      title = "Sample",
      model =
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "data",
                  fields =
                    listOf(
                      FieldDefinition(name = "title", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(
                        name = "item",
                        type = DataType.DATA_TYPE_MESSAGE,
                        is_repeated = true,
                        fields =
                          listOf(FieldDefinition(name = "label", type = DataType.DATA_TYPE_STRING)),
                      ),
                    ),
                )
            ),
          bindings =
            listOf(
              FieldBinding(
                field_path = "/data/title",
                type = DataType.DATA_TYPE_STRING,
                required_expression = "true()",
              ),
              FieldBinding(field_path = "/data/item/label", type = DataType.DATA_TYPE_STRING),
            ),
        ),
      view =
        ViewDef(
          components =
            listOf(
              ViewComponent(
                control =
                  ControlDef(field_ref = "/data/title", type = ControlType.CONTROL_TYPE_INPUT)
              ),
              ViewComponent(
                repeat =
                  RepeatDef(
                    field_ref = "/data/item",
                    components =
                      listOf(
                        ViewComponent(
                          control =
                            ControlDef(
                              field_ref = "/data/item/label",
                              type = ControlType.CONTROL_TYPE_INPUT,
                            )
                        )
                      ),
                  )
              ),
            )
        ),
    )

  @Test
  fun formEngineAcceptsNodePathOverloads() {
    val formDef = sampleFormDef()
    val titlePath = NodePath.of("data", "title")
    val itemRepeatPath = NodePath.of("data", "item")

    val initialState = FormEngine.initialize(formDef)
    assertEquals(titlePath, initialState.validationErrors.single().path)
    assertEquals(titlePath, initialState.rootComponents.first().path)
    assertEquals(titlePath, assertNotNull(initialState.findFieldState(titlePath)).path)

    val updatedViaEngine =
      FormEngine.updateFieldValue(
        initialState,
        titlePath,
        FieldValue(scalar_value = TypedValue(string_value = "Forest")),
      )
    assertEquals(
      "Forest",
      updatedViaEngine.findFieldState(titlePath)?.value?.scalar_value?.string_value,
    )

    val withRepeat = FormEngine.addRepeatInstance(updatedViaEngine, itemRepeatPath)
    val repeatGroup = withRepeat.rootComponents[1] as ComponentState.RepeatGroupState
    assertEquals(itemRepeatPath.indexed(1), repeatGroup.instances.first().path)

    val afterRemove = FormEngine.removeRepeatInstance(withRepeat, itemRepeatPath, 1)
    val afterRemoveGroup = afterRemove.rootComponents[1] as ComponentState.RepeatGroupState
    assertEquals(0, afterRemoveGroup.instances.size)
  }

  @Test
  fun formSessionAcceptsNodePathOverloads() {
    val titlePath = NodePath.of("data", "title")
    val itemRepeatPath = NodePath.of("data", "item")
    val session = FormSession(sampleFormDef())

    session.updateString(titlePath, "Plot A")
    assertEquals(
      "Plot A",
      session.state.findFieldState(titlePath)?.value?.scalar_value?.string_value,
    )
    session.updateField(titlePath, FieldValue(scalar_value = TypedValue(string_value = "Plot B")))
    assertEquals(
      "Plot B",
      session.state.findFieldState(titlePath)?.value?.scalar_value?.string_value,
    )
    session.clearField(titlePath)
    assertTrue(assertNotNull(session.state.findFieldState(titlePath)).isEmpty)

    session.addRepeatInstance(itemRepeatPath)
    assertEquals(
      1,
      (session.state.rootComponents[1] as ComponentState.RepeatGroupState).instances.size,
    )
    session.removeRepeatInstance(itemRepeatPath, 1)
    assertEquals(
      0,
      (session.state.rootComponents[1] as ComponentState.RepeatGroupState).instances.size,
    )
  }
}
