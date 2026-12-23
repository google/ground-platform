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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Buffer
import okio.ByteString
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.LegacyControlType
import org.openforis.collectone.core.forms.model.ValidationStatus
import org.openforis.collectone.core.forms.model.legacyControlType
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
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * A form saved while the range, rank and file upload question types existed still decodes: the
 * removed `ControlType` values arrive as a Wire unknown field of their control. The engine must run
 * such a form, keep the questions it can no longer ask out of validation, and keep their answers.
 */
class LegacyControlTypeFormTest {

  @Test
  fun storedRangeControl_decodesWithoutATypeAndIsRecognized() {
    val control = stored(fieldRef = "cover", typeValue = CONTROL_RANGE_VALUE)

    assertEquals(ControlType.CONTROL_TYPE_UNSPECIFIED, control.type)
    assertEquals(LegacyControlType.RANGE, control.legacyControlType())
  }

  @Test
  fun storedRankControl_isRecognized() {
    val control = stored(fieldRef = "priorities", typeValue = CONTROL_RANK_VALUE)

    assertEquals(LegacyControlType.RANK, control.legacyControlType())
  }

  @Test
  fun uploadOfAnythingButPhotos_isALegacyFileControl() {
    for (mediaType in
      listOf("application/pdf", "*/*", "audio/*", "video/mp4", "image/*,text/csv")) {
      assertEquals(LegacyControlType.FILE, upload(mediaType).legacyControlType(), mediaType)
    }
  }

  @Test
  fun photoUploads_areNotLegacy() {
    for (mediaType in listOf("image/*", "image/png", "image/png, image/jpeg", "")) {
      assertNull(upload(mediaType).legacyControlType(), mediaType)
    }
  }

  @Test
  fun supportedControls_areNotLegacy() {
    for (type in ControlType.entries.filter { it != ControlType.CONTROL_TYPE_UPLOAD }) {
      assertNull(ControlDef(field_ref = "q", type = type).legacyControlType(), type.name)
    }
  }

  @Test
  fun controlWithAnotherUnknownType_isNotLegacy() {
    assertNull(stored(fieldRef = "q", typeValue = 99).legacyControlType())
  }

  @Test
  fun compiledForm_listsTheLegacyQuestions() {
    val compiled = FormEngine.compile(legacyForm)

    assertEquals(setOf("cover", "priorities", "report"), compiled.unsupportedRelativePaths)
  }

  @Test
  fun requiredLegacyQuestions_withoutAnAnswer_areValid() {
    val state = FormEngine.initialize(legacyForm)

    for (path in listOf("/data/cover", "/data/priorities", "/data/report")) {
      assertEquals(ValidationStatus.Valid, state.findFieldState(path)?.validationStatus, path)
    }
  }

  @Test
  fun finalize_withUnansweredRequiredLegacyQuestions_succeeds() {
    val state =
      FormEngine.updateFieldValue(FormEngine.initialize(legacyForm), "/data/name", text("Ana"))

    assertIs<FinalizationResult.Success>(FormEngine.finalize(state))
  }

  @Test
  fun finalize_stillRequiresTheSupportedQuestions() {
    val result = FormEngine.finalize(FormEngine.initialize(legacyForm))

    val failure = assertIs<FinalizationResult.ValidationFailure>(result)
    assertEquals(listOf("/data/name"), failure.errors.map { it.fieldPath })
  }

  @Test
  fun legacyQuestion_keepsAnAnswerThatBreaksItsConstraint() {
    val answered =
      FormEngine.updateFieldValue(
        FormEngine.updateFieldValue(FormEngine.initialize(legacyForm), "/data/name", text("Ana")),
        "/data/cover",
        FieldValue(scalar_value = TypedValue(int32_value = 250)),
      )

    assertEquals(250, answered.findFieldState("/data/cover")?.value?.scalar_value?.int32_value)
    assertTrue(answered.isValid)
  }

  private fun text(value: String) = FieldValue(scalar_value = TypedValue(string_value = value))

  private fun upload(mediaType: String) =
    ControlDef(field_ref = "report", type = ControlType.CONTROL_TYPE_UPLOAD, media_type = mediaType)

  /**
   * A control as it decodes when it was saved with a `type` (tag 2) the schema no longer has: the
   * value is kept as an unknown field, and the type reads as unspecified.
   */
  private fun stored(fieldRef: String, typeValue: Int): ControlDef {
    val buffer = Buffer()
    val writer = ProtoWriter(buffer)
    ProtoAdapter.STRING.encodeWithTag(writer, FIELD_REF_TAG, fieldRef)
    ProtoAdapter.INT32.encodeWithTag(writer, TYPE_TAG, typeValue)
    val bytes: ByteString = buffer.readByteString()
    return ControlDef.ADAPTER.decode(bytes)
  }

  private fun required(fieldPath: String, type: DataType, constraint: String = "") =
    FieldBinding(
      field_path = fieldPath,
      type = type,
      required_expression = "true()",
      constraint_expression = constraint,
    )

  private val legacyForm: FormDef =
    FormDef(
      form_id = "legacy_types",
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
                      FieldDefinition(name = "cover", type = DataType.DATA_TYPE_INT32),
                      FieldDefinition(
                        name = "priorities",
                        type = DataType.DATA_TYPE_SELECT_MULTIPLE,
                      ),
                      FieldDefinition(name = "report", type = DataType.DATA_TYPE_BINARY),
                    ),
                )
            ),
          bindings =
            listOf(
              required("name", DataType.DATA_TYPE_STRING),
              required("cover", DataType.DATA_TYPE_INT32, constraint = ". >= 0 and . <= 100"),
              required("priorities", DataType.DATA_TYPE_SELECT_MULTIPLE),
              required("report", DataType.DATA_TYPE_BINARY),
            ),
        ),
      view =
        ViewDef(
          components =
            listOf(
              ViewComponent(
                control = ControlDef(field_ref = "name", type = ControlType.CONTROL_TYPE_INPUT)
              ),
              ViewComponent(control = stored("cover", CONTROL_RANGE_VALUE)),
              ViewComponent(control = stored("priorities", CONTROL_RANK_VALUE)),
              ViewComponent(control = upload("application/pdf")),
            )
        ),
    )

  private companion object {
    const val FIELD_REF_TAG = 1
    const val TYPE_TAG = 2
    const val CONTROL_RANGE_VALUE = 4
    const val CONTROL_RANK_VALUE = 7
  }
}
