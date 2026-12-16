/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer

/** Which steps the mobile runner shows filling the screen ([isImmersiveQuestionStep]). */
class ImmersiveQuestionLayoutTest {

  private fun singleQuestion(type: String, isReadOnly: Boolean = false): FormRunnerViewModel =
    FormRunnerViewModel(
      formDef =
        TextProtoSerializer.deserializeFormDef(
          """
          form_id: "plots"
          title: "Plot Survey"
          version: "1"
          model {
            primary_instance {
              record_schema {
                name: "data"
                title: "Plot Survey"
                fields { name: "a" type: $type }
                fields { name: "b" type: DATA_TYPE_STRING }
              }
            }
            bindings { field_path: "a" type: $type read_only: $isReadOnly }
          }
          view { components { control { field_ref: "a" type: CONTROL_TYPE_INPUT label { text: "A" } } } }
          """
            .trimIndent()
        )
    )

  @Test
  fun geometryQuestions_areImmersive() {
    listOf("DATA_TYPE_GEOPOINT", "DATA_TYPE_GEOTRACE", "DATA_TYPE_GEOSHAPE").forEach { type ->
      assertTrue(isImmersiveQuestionStep(singleQuestion(type).currentStep), type)
    }
  }

  @Test
  fun otherQuestions_areNot() {
    assertFalse(isImmersiveQuestionStep(singleQuestion("DATA_TYPE_STRING").currentStep))
  }

  @Test
  fun readOnlyGeometryQuestion_showsNoMap_soItIsNot() {
    val step = singleQuestion("DATA_TYPE_GEOPOINT", isReadOnly = true).currentStep

    assertFalse(isImmersiveQuestionStep(step))
  }

  @Test
  fun geometryQuestionTheVariantCannotCollect_isNot() {
    val step = singleQuestion("DATA_TYPE_GEOPOINT").currentStep
    val incompatibleVariant =
      FormVariant.entries.firstOrNull {
        incompatibleQuestionTypeForVariant((step as FormWizardStep.QuestionStep).control, it) !=
          null
      } ?: return

    assertFalse(isImmersiveQuestionStep(step, incompatibleVariant))
  }

  @Test
  fun summaryStep_isNot() {
    val controller = singleQuestion("DATA_TYPE_GEOPOINT")

    assertFalse(isImmersiveQuestionStep(controller.steps.last()))
  }
}
