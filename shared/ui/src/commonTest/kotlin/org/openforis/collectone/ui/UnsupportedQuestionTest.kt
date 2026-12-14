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
package org.openforis.collectone.ui

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Buffer
import org.openforis.collectone.core.forms.model.ControlState
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef
import org.openforis.collectone.ui.compact.CompactQuestionStatus
import org.openforis.collectone.ui.compact.compactQuestionStatus

/**
 * Questions saved before their type was removed (a range slider, a ranking, and an upload of
 * anything other than a photo, which covers the earlier audio and video questions): every form
 * runner still lists them, shows them as unsupported instead of an input, and lets the form be
 * submitted without them, even when they are required.
 */
class UnsupportedQuestionTest {

  private val legacyPaths = listOf("/data/cover", "/data/priorities", "/data/report", "/data/memo")

  private fun FormRunnerViewModel.control(path: String): ControlState =
    steps.filterIsInstance<FormWizardStep.QuestionStep>().first { it.stepKey == path }.control

  @Test
  fun legacyQuestions_areUnsupportedOnEveryVariant() {
    for (variant in FormVariant.entries) {
      val controller = FormRunnerViewModel(formDef = legacyForm, variant = variant)
      for (path in legacyPaths) {
        assertEquals(
          IncompatibleQuestionType.UNSUPPORTED,
          incompatibleQuestionTypeForVariant(controller.control(path), variant),
          "$path on $variant",
        )
      }
    }
  }

  @Test
  fun supportedQuestions_stayAnswerableOnMobileAndWeb() {
    for (variant in listOf(FormVariant.MOBILE, FormVariant.WEB)) {
      val controller = FormRunnerViewModel(formDef = legacyForm, variant = variant)
      for (path in listOf("/data/name", "/data/leaf")) {
        assertNull(incompatibleQuestionTypeForVariant(controller.control(path), variant), path)
      }
    }
  }

  @Test
  fun legacyQuestions_areStillListedAsSteps() {
    val controller = FormRunnerViewModel(formDef = legacyForm)

    assertEquals(
      listOf("/data/name", "/data/cover", "/data/priorities", "/data/report", "/data/memo") +
        "/data/leaf",
      controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().map { it.stepKey },
    )
  }

  @Test
  fun legacyFileQuestion_hasNoCaptureConfiguration() {
    val controller = FormRunnerViewModel(formDef = legacyForm)

    assertNull(controller.control("/data/report").mediaCapture)
    assertNull(controller.control("/data/memo").mediaCapture)
  }

  @Test
  fun legacyQuestions_countAsSkippedInTheCompactRunner() {
    val controller = FormRunnerViewModel(formDef = legacyForm, variant = FormVariant.WEB)

    for (path in legacyPaths) {
      assertEquals(
        CompactQuestionStatus.SKIPPED,
        compactQuestionStatus(controller.control(path), isSkipped = false, FormVariant.WEB),
        path,
      )
    }
  }

  @Test
  fun requiredLegacyQuestions_doNotHoldBackSubmission() {
    for (variant in listOf(FormVariant.MOBILE, FormVariant.WEB)) {
      val controller = FormRunnerViewModel(formDef = legacyForm, variant = variant)
      controller.updateString("/data/name", "Ana")

      assertIs<FinalizationResult.Success>(controller.finalizeForm(), variant.name)
    }
  }

  @Test
  fun requiredSupportedQuestion_stillHoldsBackSubmission() {
    val controller = FormRunnerViewModel(formDef = legacyForm)

    val failure = assertIs<FinalizationResult.ValidationFailure>(controller.finalizeForm())
    assertEquals(listOf("/data/name"), failure.errors.map { it.fieldPath })
  }

  @Test
  fun mobileRunner_movesPastARequiredLegacyQuestion() {
    val controller = FormRunnerViewModel(formDef = legacyForm)
    controller.updateString("/data/name", "Ana")

    assertTrue(controller.nextStep())
    assertEquals("/data/cover", controller.currentStep.stepKey)
    assertTrue(controller.nextStep())
    assertEquals("/data/priorities", controller.currentStep.stepKey)
  }

  /** A control saved with a `type` (tag 2) the schema no longer has, holding [typeValue] there. */
  private fun legacyControl(ref: String, typeValue: Int): ControlDef {
    val type = Buffer()
    ProtoAdapter.INT32.encodeWithTag(ProtoWriter(type), TYPE_TAG, typeValue)
    return ControlDef(
      field_ref = ref,
      label = LabelDef(text = ref),
      unknownFields = type.readByteString(),
    )
  }

  private fun upload(ref: String, mediaType: String) =
    ControlDef(
      field_ref = ref,
      type = ControlType.CONTROL_UPLOAD,
      label = LabelDef(text = ref),
      media_type = mediaType,
    )

  private fun field(name: String, type: DataType) = FieldDefinition(name = name, type = type)

  private fun binding(name: String, type: DataType, isRequired: Boolean = true) =
    FieldBinding(
      field_path = name,
      type = type,
      required_expression = if (isRequired) "true()" else "",
    )

  /** The form as it is read from storage: encoded, then decoded with today's schema. */
  private val legacyForm: FormDef =
    FormDef.ADAPTER.decode(
      FormDef.ADAPTER.encode(
        FormDef(
          form_id = "legacy_types",
          title = "Legacy types",
          model =
            ModelDef(
              primary_instance =
                PrimaryInstance(
                  record_schema =
                    RecordSchema(
                      name = "data",
                      fields =
                        listOf(
                          field("name", DataType.TYPE_STRING),
                          field("cover", DataType.TYPE_INT32),
                          field("priorities", DataType.TYPE_SELECT_MULTIPLE),
                          field("report", DataType.TYPE_BINARY),
                          field("memo", DataType.TYPE_BINARY),
                          field("leaf", DataType.TYPE_BINARY),
                        ),
                    )
                ),
              bindings =
                listOf(
                  binding("name", DataType.TYPE_STRING),
                  binding("cover", DataType.TYPE_INT32),
                  binding("priorities", DataType.TYPE_SELECT_MULTIPLE),
                  binding("report", DataType.TYPE_BINARY),
                  binding("memo", DataType.TYPE_BINARY),
                  binding("leaf", DataType.TYPE_BINARY, isRequired = false),
                ),
            ),
          view =
            ViewDef(
              components =
                listOf(
                    ControlDef(
                      field_ref = "name",
                      type = ControlType.CONTROL_INPUT,
                      label = LabelDef(text = "name"),
                    ),
                    legacyControl("cover", CONTROL_RANGE_VALUE),
                    legacyControl("priorities", CONTROL_RANK_VALUE),
                    upload("report", "application/pdf"),
                    upload("memo", "audio/*"),
                    upload("leaf", "image/*"),
                  )
                  .map { ViewComponent(control = it) }
            ),
        )
      )
    )

  private companion object {
    const val TYPE_TAG = 2
    const val CONTROL_RANGE_VALUE = 4
    const val CONTROL_RANK_VALUE = 7
  }
}
