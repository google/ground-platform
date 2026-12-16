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
import kotlin.test.assertIs
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer

/** The wizard screens [FormRunnerViewModel.buildSteps] derives from a form's state. */
class FormRunnerViewModelBuildStepsTest {

  private val formTextProto =
    """
    form_id: "plot"
    title: "Plot"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "Plot"
          fields { name: "slope" type: DATA_TYPE_DOUBLE }
          fields { name: "aspect" type: DATA_TYPE_STRING }
          fields { name: "species" type: DATA_TYPE_SELECT_ONE }
          fields { name: "dbh" type: DATA_TYPE_DOUBLE }
          fields { name: "alive" type: DATA_TYPE_BOOLEAN }
          fields { name: "notes" type: DATA_TYPE_STRING }
        }
      }
      bindings { field_path: "slope" type: DATA_TYPE_DOUBLE }
      bindings { field_path: "aspect" type: DATA_TYPE_STRING }
      bindings { field_path: "species" type: DATA_TYPE_SELECT_ONE }
      bindings { field_path: "dbh" type: DATA_TYPE_DOUBLE }
      bindings { field_path: "alive" type: DATA_TYPE_BOOLEAN }
      bindings {
        field_path: "notes"
        type: DATA_TYPE_STRING
        relevant_expression: "/data/alive = 'false'"
      }
    }
    view {
      components { control { field_ref: "slope" type: CONTROL_TYPE_INPUT label { text: "Slope" } } }
      components { control { field_ref: "aspect" type: CONTROL_TYPE_INPUT label { text: "Aspect" } } }
      components {
        control {
          field_ref: "species"
          type: CONTROL_TYPE_SELECT_ONE
          label { text: "Species" }
          choices { value: "baobab" label { text: "Baobab" } }
        }
      }
      components { control { field_ref: "dbh" type: CONTROL_TYPE_INPUT label { text: "DBH" } } }
      components { control { field_ref: "alive" type: CONTROL_TYPE_INPUT label { text: "Alive" } } }
      components { control { field_ref: "notes" type: CONTROL_TYPE_INPUT label { text: "Notes" } } }
    }
    """
      .trimIndent()

  private fun session() =
    FormSession(formDef = TextProtoSerializer.deserializeFormDef(formTextProto))

  private fun questionPaths(steps: List<FormWizardStep>) =
    steps.filterIsInstance<FormWizardStep.QuestionStep>().map { it.control.canonicalPath }

  @Test
  fun stepsAlwaysEndWithTheSummary() {
    val steps = FormRunnerViewModel.buildSteps(session().state)

    assertIs<FormWizardStep.SummaryStep>(steps.last())
    assertEquals(1, steps.count { it is FormWizardStep.SummaryStep })
  }

  @Test
  fun everyRelevantQuestion_becomesOneStepInFormOrder() {
    val steps = FormRunnerViewModel.buildSteps(session().state)

    assertEquals(
      listOf("/data/slope", "/data/aspect", "/data/species", "/data/dbh", "/data/alive"),
      questionPaths(steps),
    )
    assertEquals(questionPaths(steps), steps.dropLast(1).map { it.stepKey })
    assertEquals(FormUiText.Verbatim("Slope"), steps.first().title)
  }

  @Test
  fun nonRelevantQuestion_producesNoStep_untilItBecomesRelevant() {
    val session = session()
    assertEquals(
      false,
      "/data/notes" in questionPaths(FormRunnerViewModel.buildSteps(session.state)),
    )

    session.updateBoolean("/data/alive", false)

    val steps = FormRunnerViewModel.buildSteps(session.state)
    assertEquals("/data/notes", questionPaths(steps).last())
    assertIs<FormWizardStep.SummaryStep>(steps.last())
  }

  @Test
  fun viewModelSteps_areBuiltFromItsFormState() {
    val controller =
      FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(formTextProto))

    assertEquals(FormRunnerViewModel.buildSteps(controller.formState), controller.steps)
  }
}
