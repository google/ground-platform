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
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_review_and_submit
import org.openforis.collectone.ui.resources.forms_this_question

/** The titles [FormRunnerViewModel] gives steps and questions are translatable [FormUiText]. */
class FormRunnerViewModelTextTest {

  private val formTextProto =
    """
    form_id: "site"
    title: "Site Visit"
    version: "1"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "Site Visit"
          fields { name: "species" type: DATA_TYPE_STRING }
          fields { name: "unlabeled_note" type: DATA_TYPE_STRING }
          fields { name: "soil" type: DATA_TYPE_STRING }
          fields { name: "slope" type: DATA_TYPE_STRING }
        }
      }
      bindings { field_path: "species" type: DATA_TYPE_STRING }
      bindings { field_path: "unlabeled_note" type: DATA_TYPE_STRING }
      bindings { field_path: "soil" type: DATA_TYPE_STRING }
      bindings { field_path: "slope" type: DATA_TYPE_STRING }
    }
    view {
      components {
        control { field_ref: "species" type: CONTROL_TYPE_INPUT label { text: "Tree species" } }
      }
      components { control { field_ref: "unlabeled_note" type: CONTROL_TYPE_INPUT } }
      components { control { field_ref: "soil" type: CONTROL_TYPE_INPUT label { text: "Soil" } } }
      components { control { field_ref: "slope" type: CONTROL_TYPE_INPUT } }
    }
    """
      .trimIndent()

  private fun controller() =
    FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(formTextProto))

  @Test
  fun questionStep_titleIsTheQuestionLabel() {
    val step = assertIs<FormWizardStep.QuestionStep>(controller().steps[0])

    assertEquals(FormUiText.Verbatim("Tree species"), step.title)
  }

  @Test
  fun questionStep_withoutALabel_isTitledWithItsDataName() {
    val step = assertIs<FormWizardStep.QuestionStep>(controller().steps[1])

    assertEquals(FormUiText.Verbatim("unlabeled_note"), step.title)
  }

  @Test
  fun summaryStep_titleIsLocalized() {
    val step = assertIs<FormWizardStep.SummaryStep>(controller().steps.last())

    assertEquals(FormUiText.Resource(Res.string.forms_review_and_submit), step.title)
  }

  @Test
  fun questionTitleFor_aLabeledQuestion_isItsLabel() {
    assertEquals(
      FormUiText.Verbatim("Tree species"),
      controller().questionTitleFor("/data/species"),
    )
  }

  @Test
  fun questionTitleFor_anUnknownPath_isTheLocalizedStandIn() {
    assertEquals(
      FormUiText.Resource(Res.string.forms_this_question),
      controller().questionTitleFor("/data/missing"),
    )
  }
}
