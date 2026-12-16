/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.engine

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import okio.Buffer
import okio.ByteString
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * A form or record saved while question groups and repeats existed still decodes: the removed
 * fields arrive as Wire unknown fields. The engine must run such a form on its top-level questions
 * instead of failing.
 */
class LegacyGroupFormTest {

  @Test
  fun initialize_legacyGroupAndRepeat_keepsOnlyTopLevelControls() {
    val state = FormEngine.initialize(legacyForm)

    assertEquals(listOf("/data/name"), state.controls.map { it.canonicalPath })
  }

  @Test
  fun updateFieldValue_onLegacyForm_setsTheTopLevelAnswer() {
    val state =
      FormEngine.updateFieldValue(FormEngine.initialize(legacyForm), "/data/name", text("Ana"))

    assertEquals(text("Ana"), state.findFieldState("/data/name")?.value)
  }

  @Test
  fun finalize_onLegacyForm_succeeds() {
    val state =
      FormEngine.updateFieldValue(FormEngine.initialize(legacyForm), "/data/name", text("Ana"))

    assertIs<FinalizationResult.Success>(FormEngine.finalize(state))
  }

  @Test
  fun evaluate_recordWithLegacyRepeatValue_keepsOnlyTopLevelControls() {
    val state = FormEngine.evaluate(legacyForm, legacyRecord)

    assertEquals(listOf("/data/name"), state.controls.map { it.canonicalPath })
  }

  @Test
  fun evaluate_recordWithLegacyRepeatValue_readsTheTopLevelAnswer() {
    val state = FormEngine.evaluate(legacyForm, legacyRecord)

    assertEquals(text("Ana"), state.findFieldState("/data/name")?.value)
  }

  @Test
  fun finalize_recordWithLegacyRepeatValue_succeeds() {
    val state = FormEngine.initialize(legacyForm, existingRecord = legacyRecord)

    assertIs<FinalizationResult.Success>(FormEngine.finalize(state))
  }

  private fun text(value: String) = FieldValue(scalar_value = TypedValue(string_value = value))

  private fun input(fieldRef: String) =
    ViewComponent(control = ControlDef(field_ref = fieldRef, type = ControlType.CONTROL_TYPE_INPUT))

  private fun encoded(write: ProtoWriter.() -> Unit): ByteString {
    val buffer = Buffer()
    ProtoWriter(buffer).write()
    return buffer.readByteString()
  }

  /**
   * A `ViewComponent` holding a container the schema no longer has: a message at [componentTag]
   * with `field_ref` (tag 1) and its child components at [childrenTag].
   */
  private fun legacyContainer(
    componentTag: Int,
    fieldRef: String,
    childrenTag: Int,
    child: ViewComponent,
  ): ViewComponent {
    val container = encoded {
      ProtoAdapter.STRING.encodeWithTag(this, FIELD_REF_TAG, fieldRef)
      ViewComponent.ADAPTER.encodeWithTag(this, childrenTag, child)
    }
    return ViewComponent(
      unknownFields = encoded { ProtoAdapter.BYTES.encodeWithTag(this, componentTag, container) }
    )
  }

  /** A `FieldValue` holding the removed `repeat_value`: a list of nodes (tag 1). */
  private fun legacyRepeatValue(vararg nodes: RecordNode): FieldValue {
    val nodeList = encoded {
      nodes.forEach { RecordNode.ADAPTER.encodeWithTag(this, REPEAT_NODES_TAG, it) }
    }
    return FieldValue(
      unknownFields = encoded { ProtoAdapter.BYTES.encodeWithTag(this, REPEAT_VALUE_TAG, nodeList) }
    )
  }

  private val legacyForm: FormDef =
    FormDef(
      form_id = "legacy_groups",
      model =
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "data",
                  fields =
                    listOf(
                      FieldDefinition(name = "name", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(
                        name = "site",
                        type = DataType.DATA_TYPE_MESSAGE,
                        fields =
                          listOf(FieldDefinition(name = "slope", type = DataType.DATA_TYPE_STRING)),
                      ),
                      FieldDefinition(
                        name = "trees",
                        type = DataType.DATA_TYPE_MESSAGE,
                        fields =
                          listOf(
                            FieldDefinition(name = "species", type = DataType.DATA_TYPE_STRING)
                          ),
                      ),
                    ),
                )
            ),
          bindings =
            listOf(
              FieldBinding(field_path = "/data/name", type = DataType.DATA_TYPE_STRING),
              FieldBinding(field_path = "/data/site/slope", type = DataType.DATA_TYPE_STRING),
              FieldBinding(field_path = "/data/trees/species", type = DataType.DATA_TYPE_STRING),
            ),
        ),
      view =
        ViewDef(
          components =
            listOf(
              input("/data/name"),
              legacyContainer(GROUP_TAG, "site", GROUP_COMPONENTS_TAG, input("site/slope")),
              legacyContainer(REPEAT_TAG, "trees", REPEAT_COMPONENTS_TAG, input("trees/species")),
            )
        ),
    )

  private val legacyRecord: RecordInstance =
    RecordInstance(
      form_id = "legacy_groups",
      data_ =
        RecordNode(
          fields =
            mapOf(
              "name" to text("Ana"),
              "trees" to
                legacyRepeatValue(
                  RecordNode(fields = mapOf("species" to text("oak"))),
                  RecordNode(fields = mapOf("species" to text("pine"))),
                ),
            )
        ),
    )

  private companion object {
    const val FIELD_REF_TAG = 1
    const val GROUP_TAG = 2
    const val GROUP_COMPONENTS_TAG = 5
    const val REPEAT_TAG = 3
    const val REPEAT_COMPONENTS_TAG = 6
    const val REPEAT_VALUE_TAG = 4
    const val REPEAT_NODES_TAG = 1
  }
}
