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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer
import org.openforis.collectone.ui.choice.formatLikertOptionLabel

class LikertScaleWidgetTest {

  @Test
  fun formatLikertOptionLabel_stripsMatchingOrdinalPrefixes() {
    assertEquals("Severe Dieback", formatLikertOptionLabel("1 - Severe Dieback", stepNumber = 1))
    assertEquals("Moderate Stress", formatLikertOptionLabel("2 – Moderate Stress", stepNumber = 2))
    assertEquals("Acceptable", formatLikertOptionLabel("3 — Acceptable", stepNumber = 3))
    assertEquals("Vigorous Crown", formatLikertOptionLabel("4. Vigorous Crown", stepNumber = 4))
    assertEquals(
      "Optimal Closed Canopy",
      formatLikertOptionLabel("5: Optimal Closed Canopy", stepNumber = 5),
    )
    assertEquals("Strongly Agree", formatLikertOptionLabel("5) Strongly Agree", stepNumber = 5))
    assertEquals("Strongly Agree", formatLikertOptionLabel("(5) Strongly Agree", stepNumber = 5))
  }

  @Test
  fun formatLikertOptionLabel_preservesUnprefixedRangesAndMismatchedNumbers() {
    assertEquals(
      "Strongly Disagree",
      formatLikertOptionLabel("Strongly Disagree", stepNumber = 1),
    )
    assertEquals("1-5 saplings", formatLikertOptionLabel("1-5 saplings", stepNumber = 1))
    assertEquals("1", formatLikertOptionLabel("1", stepNumber = 1))
    assertEquals(
      "2 - Moderate Stress",
      formatLikertOptionLabel("2 - Moderate Stress", stepNumber = 1),
    )
    assertEquals("10 - Ten", formatLikertOptionLabel("10 - Ten", stepNumber = 1))
  }

  @Test
  fun likertSelectOneControl_updatesSelectionAndFormatsLabels() {
    val formDef =
      org.openforis.collectone.core.forms.serialization.TextProtoSerializer.deserializeFormDef(
        """
        form_id: "likert_test"
        title: "Likert Test"
        version: "1"
        model {
          primary_instance {
            record_schema {
              name: "data"
              fields { name: "canopy_health_rating" type: DATA_TYPE_SELECT_ONE }
            }
          }
          bindings { field_path: "/data/canopy_health_rating" type: DATA_TYPE_SELECT_ONE }
        }
        view {
          components {
            control {
              field_ref: "/data/canopy_health_rating"
              type: CONTROL_TYPE_SELECT_ONE
              appearance: "likert"
              label { text: "Canopy Health" }
              choices { value: "1" label { text: "1 - Severe Dieback" } }
              choices { value: "2" label { text: "2 - Moderate Stress" } }
              choices { value: "3" label { text: "3 - Acceptable" } }
              choices { value: "4" label { text: "4 - Vigorous Crown" } }
              choices { value: "5" label { text: "5 - Optimal Closed Canopy" } }
            }
          }
        }
        """
      )
    val controller = FormRunnerViewModel(formDef = formDef)
    val likertStep =
      controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().first {
        it.control.canonicalPath == "/data/canopy_health_rating"
      }

    assertTrue(likertStep.control.appearance.split(' ').contains("likert"))
    val formattedLabels =
      likertStep.control.options.mapIndexed { index, option ->
        formatLikertOptionLabel(option.label.text, index + 1)
      }
    assertEquals(
      listOf(
        "Severe Dieback",
        "Moderate Stress",
        "Acceptable",
        "Vigorous Crown",
        "Optimal Closed Canopy",
      ),
      formattedLabels,
    )

    controller.updateString("/data/canopy_health_rating", "excellent")
    val updatedStep =
      controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().first {
        it.control.canonicalPath == "/data/canopy_health_rating"
      }
    assertEquals("excellent", updatedStep.control.fieldState.value?.scalar_value?.string_value)
  }

  @Test
  fun likertQuickAppearance_advancesToNextStepOnSelect() {
    val formTextProto =
      """
      form_id: "likert_form"
      title: "Likert Form"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Likert Form"
            fields { name: "rating" type: DATA_TYPE_SELECT_ONE }
            fields { name: "follow_up" type: DATA_TYPE_STRING }
          }
        }
        bindings { field_path: "rating" type: DATA_TYPE_SELECT_ONE }
        bindings { field_path: "follow_up" type: DATA_TYPE_STRING }
      }
      view {
        components {
          control {
            field_ref: "rating"
            type: CONTROL_TYPE_SELECT_ONE
            label { text: "Rate canopy health" }
            appearance: "likert quick"
            choices { value: "poor" label { text: "1 - Poor" } }
            choices { value: "good" label { text: "2 - Good" } }
          }
        }
        components {
          control { field_ref: "follow_up" type: CONTROL_TYPE_INPUT label { text: "Follow-up note" } }
        }
      }
      """
        .trimIndent()

    val controller =
      FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(formTextProto))
    assertEquals(0, controller.currentStepIndex)
    controller.updateString("/data/rating", "good")
    controller.nextStep()
    assertEquals(1, controller.currentStepIndex)
  }
}
