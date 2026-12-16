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
import kotlin.test.assertTrue
import okio.Buffer
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.core.forms.model.legacyControlType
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
 * Forms saved before the range, rank and file upload question types were removed (and the audio and
 * video ones before them): a range or rank control still carries its removed `ControlType` as an
 * unknown field, and a file, audio or video question is an upload of a type that isn't an image.
 * [FormImport] opens each as the closest type the editor has and says so in a note.
 */
class LegacyQuestionTypeImportTest {

  @Test
  fun rangeQuestion_isImportedAsANumberWithItsConstraint() {
    val imported =
      import(
        storedForm(
          legacyControl("cover", "Canopy cover", CONTROL_RANGE_VALUE),
          bindings =
            listOf(
              FieldBinding(
                field_path = "cover",
                type = DataType.DATA_TYPE_INT32,
                constraint_expression = ". >= 0 and . <= 100",
              )
            ),
        )
      )

    val question = imported.question("cover")
    assertEquals(EditorQuestionType.NUMBER, question.type)
    assertEquals("Canopy cover", question.label)
    assertEquals("0" to "100", question.validation?.let { it.min to it.max })
    assertEquals(
      listOf("\"Canopy cover\" is a range slider, which isn't supported; imported as a number."),
      imported.notes,
    )
  }

  @Test
  fun rankQuestion_isImportedAsSelectMultipleWithItsChoices() {
    val imported =
      import(
        storedForm(
          legacyControl(
            "priorities",
            "Priorities",
            CONTROL_RANK_VALUE,
            choices = listOf("soil" to "Soil", "water" to "Water"),
          ),
          bindings =
            listOf(
              FieldBinding(field_path = "priorities", type = DataType.DATA_TYPE_SELECT_MULTIPLE)
            ),
        )
      )

    val question = imported.question("priorities")
    assertEquals(EditorQuestionType.SELECT_MULTIPLE, question.type)
    assertEquals(
      listOf("soil" to "Soil", "water" to "Water"),
      question.choices.map { it.value to it.label },
    )
    assertEquals(
      listOf(
        "\"Priorities\" ranks its choices, which isn't supported; imported as Select multiple."
      ),
      imported.notes,
    )
  }

  @Test
  fun fileAudioAndVideoQuestions_areImportedAsPhotos() {
    val mediaTypes = listOf("application/pdf", "*/*", "audio/*", "video/*")
    val uploads = mediaTypes.mapIndexed { index, mediaType -> upload("upload_$index", mediaType) }
    val imported =
      import(
        storedForm(
          *uploads.toTypedArray(),
          bindings =
            uploads.indices.map {
              FieldBinding(field_path = "upload_$it", type = DataType.DATA_TYPE_BINARY)
            },
        )
      )

    assertEquals(
      List(mediaTypes.size) { EditorQuestionType.PHOTO },
      imported.form.questions.map { it.type },
    )
    assertEquals(
      mediaTypes.mapIndexed { index, mediaType ->
        "\"upload_$index\" uploads \"$mediaType\", which isn't supported; imported as Photo."
      },
      imported.notes,
    )
  }

  @Test
  fun photoQuestion_isImportedWithoutANote() {
    val imported =
      import(
        storedForm(
          upload("leaf", "image/*"),
          bindings = listOf(FieldBinding(field_path = "leaf", type = DataType.DATA_TYPE_BINARY)),
        )
      )

    assertEquals(EditorQuestionType.PHOTO, imported.question("leaf").type)
    assertTrue(imported.notes.isEmpty(), imported.notes.toString())
  }

  @Test
  fun importedLegacyQuestions_areSavedAsSupportedTypes() {
    val imported =
      import(
        storedForm(
          legacyControl("cover", "Canopy cover", CONTROL_RANGE_VALUE),
          legacyControl("priorities", "Priorities", CONTROL_RANK_VALUE, listOf("soil" to "Soil")),
          upload("report", "application/pdf"),
          bindings =
            listOf(
              FieldBinding(field_path = "cover", type = DataType.DATA_TYPE_INT32),
              FieldBinding(field_path = "priorities", type = DataType.DATA_TYPE_SELECT_MULTIPLE),
              FieldBinding(field_path = "report", type = DataType.DATA_TYPE_BINARY),
            ),
        )
      )

    val saved = EditorXFormsGenerator.compile(imported.form).proto
    val controls = saved.view?.components.orEmpty().mapNotNull { it.control }

    assertEquals(
      listOf(
        ControlType.CONTROL_TYPE_INPUT,
        ControlType.CONTROL_TYPE_SELECT_MULTIPLE,
        ControlType.CONTROL_TYPE_UPLOAD,
      ),
      controls.map { it.type },
    )
    assertEquals("image/*", controls.last().media_type)
    assertTrue(controls.all { it.legacyControlType() == null })
  }

  /**
   * A component whose control was saved with a `type` (tag 2) the schema no longer has, holding
   * [typeValue] there.
   */
  private fun legacyControl(
    ref: String,
    label: String,
    typeValue: Int,
    choices: List<Pair<String, String>> = emptyList(),
  ): ViewComponent {
    val type = Buffer()
    ProtoAdapter.INT32.encodeWithTag(ProtoWriter(type), TYPE_TAG, typeValue)
    return ViewComponent(
      control =
        ControlDef(
          field_ref = ref,
          label = LabelDef(text = label),
          choices =
            choices.map { (value, text) ->
              ChoiceItem(value_ = value, label = LabelDef(text = text))
            },
          unknownFields = type.readByteString(),
        )
    )
  }

  private fun upload(ref: String, mediaType: String) =
    ViewComponent(
      control =
        ControlDef(
          field_ref = ref,
          type = ControlType.CONTROL_TYPE_UPLOAD,
          label = LabelDef(text = ref),
          media_type = mediaType,
        )
    )

  /**
   * A stored Form with [components] and [bindings], encoded and decoded again as it is when read
   * from storage.
   */
  private fun storedForm(vararg components: ViewComponent, bindings: List<FieldBinding>): FormDef {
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

  private fun ImportedForm.question(name: String): EditorQuestion =
    assertNotNull(form.questions.firstOrNull { it.name == name }, name)

  private companion object {
    const val TYPE_TAG = 2
    const val CONTROL_RANGE_VALUE = 4
    const val CONTROL_RANK_VALUE = 7
  }
}
