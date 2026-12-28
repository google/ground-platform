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
import okio.ByteString.Companion.toByteString
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

class TextProtoUnitTest {

  @Test
  fun testFormDefTextProtoRoundTrip() {
    val sample =
      """
      form_id: "tree_survey"
      title: "Tree Survey"
      version: "2026091701"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Tree Survey"
            fields { name: "species" type: DATA_TYPE_STRING }
            fields { name: "height_m" type: DATA_TYPE_DOUBLE }
          }
        }
        bindings { field_path: "species" type: DATA_TYPE_STRING required_expression: "true()" }
        bindings { field_path: "height_m" type: DATA_TYPE_DOUBLE }
      }
      view {
        components {
          control { field_ref: "species" type: CONTROL_TYPE_INPUT label { text: "Tree Species" } }
        }
        components {
          control { field_ref: "height_m" type: CONTROL_TYPE_INPUT label { text: "Height (meters)" } }
        }
      }
      """
        .trimIndent()

    val formDef = TextProtoSerializer.deserializeFormDef(sample)
    val textProto = TextProtoSerializer.serializeFormDef(formDef)
    val decodedFormDef = TextProtoSerializer.deserializeFormDef(textProto)

    assertEquals(formDef.form_id, decodedFormDef.form_id)
    assertEquals(formDef.title, decodedFormDef.title)
    assertEquals(formDef.version, decodedFormDef.version)
    assertEquals(formDef, decodedFormDef)
  }

  @Test
  fun testRecordInstanceTextProtoRoundTrip() {
    val sample =
      """
      form_id: "tree_survey"
      form_version: "2026091701"
      metadata { instance_id: "uuid:8f7e6d5c-4b3a-2109-8765-4321fedcba98" }
      data {
        fields { key: "species" value { scalar_value { string_value: "Quercus robur" } } }
        fields { key: "height_m" value { scalar_value { double_value: 18.5 } } }
      }
      """
        .trimIndent()

    val record = TextProtoSerializer.deserializeRecordInstance(sample)
    val textProto = TextProtoSerializer.serializeRecordInstance(record)
    val decodedRecord = TextProtoSerializer.deserializeRecordInstance(textProto)

    assertEquals(record, decodedRecord)
  }

  @Test
  fun testBinaryValueSurvivesTextProtoRoundTrip() {
    // Regression: `binary_value` used to be written with `ByteString.utf8()`, which replaces every
    // invalid UTF-8 sequence with U+FFFD. Any real payload (a PNG header, encrypted bytes, a lone
    // 0xFF) was silently corrupted on the way out and unrecoverable on the way back in.
    val payload =
      byteArrayOf(
          0x89.toByte(),
          0x50,
          0x4E,
          0x47,
          0x0D,
          0x0A,
          0x1A,
          0x0A,
          0x00,
          0xFF.toByte(),
          0xFE.toByte(),
          0xC0.toByte(),
          0x22,
          0x5C,
        )
        .toByteString()

    val record =
      RecordInstance(
        form_id = "binary_form",
        data_ =
          RecordNode(
            fields = mapOf("photo" to FieldValue(scalar_value = TypedValue(binary_value = payload)))
          ),
      )

    val textProto = TextProtoSerializer.serializeRecordInstance(record)
    val decoded = TextProtoSerializer.deserializeRecordInstance(textProto)

    assertEquals(
      payload,
      decoded.data_?.fields?.get("photo")?.scalar_value?.binary_value,
      "binary_value must round-trip byte-for-byte",
    )
    assertEquals(record, decoded)
  }

  @Test
  fun formDef_cascadingSelect_keepsParentsAndOrder() {
    val formDef = cascadingSelectForm()

    val decoded =
      TextProtoSerializer.deserializeFormDef(TextProtoSerializer.serializeFormDef(formDef))

    assertEquals(formDef, decoded)
  }

  private fun cascadingSelectForm(): FormDef =
    FormDef(
      form_id = "cascade",
      view =
        ViewDef(
          components =
            listOf(
              ViewComponent(
                id = "district",
                sort_order = 1,
                control =
                  ControlDef(
                    field_ref = "/data/district",
                    parent_question_key = "region",
                    choices =
                      listOf(
                        ChoiceItem(value_ = "d1", parent_value = "r1", id = "d1", sort_order = 2)
                      ),
                  ),
              )
            )
        ),
    )
}
