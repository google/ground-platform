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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.openforis.collectone.ui.choice.SELECTED_CHOICE_CHECK_TAG
import org.openforis.collectone.ui.datetime.TIME_FIELD_TAG
import org.openforis.collectone.ui.datetime.TIME_PICKER_CONFIRM_TAG
import org.openforis.collectone.ui.datetime.TIME_PICKER_DIALOG_TAG
import org.openforis.collectone.ui.media.MEDIA_CAPTURE_ONLY_BADGE_TAG

/** How the individual question widgets render and behave: time, text, choice and media. */
@OptIn(ExperimentalTestApi::class)
class FormInputWidgetsUiTest {

  /** Every question of [controller], following its answers, in a phone-width column. */
  @Composable
  private fun Questions(controller: FormRunnerViewModel) {
    val uiState by controller.uiState.collectAsState()
    AppTheme {
      Column(modifier = Modifier.width(360.dp).verticalScroll(rememberScrollState())) {
        uiState.steps.filterIsInstance<FormWizardStep.QuestionStep>().forEach { step ->
          QuestionControlCard(step.control, controller, showValidationErrors = false)
        }
      }
    }
  }

  private fun timeForm() =
    formController(
      """
      form_id: "arrival"
      title: "Arrival"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Arrival"
            fields { name: "arrival_time" type: DATA_TYPE_TIME }
          }
        }
        bindings { field_path: "arrival_time" type: DATA_TYPE_TIME }
      }
      view {
        components {
          control { field_ref: "arrival_time" type: CONTROL_TYPE_INPUT label { text: "Arrival time" } }
        }
      }
      """
        .trimIndent()
    )

  private fun FormRunnerViewModel.time(path: String = "/data/arrival_time") =
    formState.findFieldState(path)?.value?.scalar_value?.time_value

  @Test
  fun timeQuestion_isPickedInTheTimePickerNotTyped() = runComposeUiTest {
    val controller = timeForm()
    setContent { Questions(controller) }

    // No text field to type colons into: the field opens the picker.
    onAllNodes(hasSetTextAction()).assertCountEquals(0)
    onNodeWithText("Select time").assertExists()
    onNodeWithTag(TIME_PICKER_DIALOG_TAG).assertDoesNotExist()

    onNodeWithTag(TIME_FIELD_TAG).performClick()
    onNodeWithTag(TIME_PICKER_DIALOG_TAG).assertExists()
    onNodeWithTag(TIME_PICKER_CONFIRM_TAG).performClick()

    onNodeWithTag(TIME_PICKER_DIALOG_TAG).assertDoesNotExist()
    val picked = assertNotNull(controller.time())
    assertEquals(0, picked.seconds)
    assertEquals(0, picked.nanos)
  }

  @Test
  fun timeQuestion_cancellingThePickerKeepsTheAnswer() = runComposeUiTest {
    val controller = timeForm()
    setContent { Questions(controller) }

    onNodeWithTag(TIME_FIELD_TAG).performClick()
    onNodeWithText("Cancel").performClick()

    onNodeWithTag(TIME_PICKER_DIALOG_TAG).assertDoesNotExist()
    assertNull(controller.time())
  }

  @Test
  fun timeQuestion_showsHoursAndMinutesAndKeepsExistingSecondsReadable() = runComposeUiTest {
    val controller = timeForm()
    setContent { Questions(controller) }

    controller.updateTime("/data/arrival_time", hours = 8, minutes = 5)
    onNodeWithText("08:05").assertExists()

    controller.updateTime("/data/arrival_time", hours = 7, minutes = 5, seconds = 9)
    onNodeWithText("07:05:09").assertExists()

    onNodeWithContentDescription("Clear time").performClick()
    onNodeWithText("Select time").assertExists()
    assertNull(controller.time())
  }

  @Test
  fun timeQuestion_nowRecordsTheTimeToTheMinute() = runComposeUiTest {
    val controller = timeForm()
    setContent { Questions(controller) }

    onNodeWithText("Now").performClick()

    assertEquals(0, assertNotNull(controller.time()).seconds)
  }

  private fun textForm(constraint: String?, isMultiline: Boolean = false) =
    formController(
      """
      form_id: "field_notes"
      title: "Notes"
      version: "1"
      model {
        primary_instance {
          record_schema { name: "data" title: "Notes" fields { name: "notes" type: DATA_TYPE_STRING } }
        }
        bindings {
          field_path: "notes"
          type: DATA_TYPE_STRING
          constraint_expression: "${constraint.orEmpty()}"
        }
      }
      view {
        components {
          control {
            field_ref: "notes"
            type: CONTROL_TYPE_INPUT
            label { text: "Notes" }
            appearance: "${if (isMultiline) "multiline" else ""}"
          }
        }
      }
      """
        .trimIndent()
    )

  @Test
  fun textQuestion_countsCharactersAgainstTheLimitOfItsValidationRule() = runComposeUiTest {
    val controller = textForm("string-length(.) <= 10")
    setContent { Questions(controller) }

    // The room left shows before the collector types anything.
    onNodeWithTag(TEXT_CHAR_COUNT_TAG).assertTextEquals("0 / 10")

    onAllNodes(hasSetTextAction())[0].performTextInput("Acer")
    onNodeWithTag(TEXT_CHAR_COUNT_TAG).assertTextEquals("4 / 10")

    // Typing past the rule's limit isn't blocked (the rule reports it); the count shows by how
    // much.
    onAllNodes(hasSetTextAction())[0].performTextInput(" rubrum L.")
    onNodeWithTag(TEXT_CHAR_COUNT_TAG).assertTextEquals("14 / 10")
  }

  @Test
  fun textQuestion_countsAgainstAValidationRuleLimitOfAnySize() = runComposeUiTest {
    val controller = textForm("string-length(.) <= 5000")
    setContent { Questions(controller) }

    onNodeWithTag(TEXT_CHAR_COUNT_TAG).assertTextEquals("0 / 5000")
  }

  @Test
  fun textQuestion_withoutARuleCountsAgainst255AndTakesNoMore() = runComposeUiTest {
    val controller = textForm(constraint = null)
    setContent { Questions(controller) }

    onNodeWithTag(TEXT_CHAR_COUNT_TAG).assertTextEquals("0 / 255")

    onAllNodes(hasSetTextAction())[0].performTextInput("Acer")
    onNodeWithTag(TEXT_CHAR_COUNT_TAG).assertTextEquals("4 / 255")

    onAllNodes(hasSetTextAction())[0].performTextInput("x".repeat(300))
    onNodeWithTag(TEXT_CHAR_COUNT_TAG).assertTextEquals("255 / 255")
    onNodeWithText("Acer" + "x".repeat(251)).assertExists()
  }

  @Test
  fun longTextQuestion_withoutARuleCountsAgainst2000() = runComposeUiTest {
    val controller = textForm(constraint = null, isMultiline = true)
    setContent { Questions(controller) }

    onNodeWithTag(TEXT_CHAR_COUNT_TAG).assertTextEquals("0 / 2000")
  }

  @Test
  fun selectedOptions_showOneStandaloneCheckWithOrWithoutAChoiceColor() = runComposeUiTest {
    val controller = formController(selectedOptionsForm)
    setContent { Questions(controller) }

    onAllNodesWithTag(SELECTED_CHOICE_CHECK_TAG, useUnmergedTree = true).assertCountEquals(0)

    // A Likert option with a choice color: one check, as on every other option.
    onNodeWithText("Good").performClick()
    onAllNodesWithTag(SELECTED_CHOICE_CHECK_TAG, useUnmergedTree = true).assertCountEquals(1)

    // Multiple choice: one check per selected option, with a choice color (Fire) or without.
    onNodeWithText("Fire").performClick()
    onNodeWithText("Logging").performClick()
    onAllNodesWithTag(SELECTED_CHOICE_CHECK_TAG, useUnmergedTree = true).assertCountEquals(3)

    onNodeWithText("Fire").performClick()
    onAllNodesWithTag(SELECTED_CHOICE_CHECK_TAG, useUnmergedTree = true).assertCountEquals(2)
  }

  private fun mediaForm(appearance: String?, mediaType: String = "image/*") =
    formController(
      """
      form_id: "voucher"
      title: "Voucher"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Voucher"
            fields { name: "leaf_photo" type: DATA_TYPE_BINARY }
          }
        }
        bindings { field_path: "leaf_photo" type: DATA_TYPE_BINARY }
      }
      view {
        components {
          control {
            field_ref: "leaf_photo"
            type: CONTROL_TYPE_UPLOAD
            label { text: "Leaf photo" }
            appearance: "${appearance.orEmpty()}"
            media_type: "$mediaType"
          }
        }
      }
      """
        .trimIndent()
    )

  @Test
  fun mediaQuestion_thatAllowsCaptureAndUploadHasNoSourceChip() = runComposeUiTest {
    val controller = mediaForm(appearance = null)
    setContent { Questions(controller) }

    onNodeWithTag(MEDIA_CAPTURE_ONLY_BADGE_TAG, useUnmergedTree = true).assertDoesNotExist()
    onNodeWithText("Capture only").assertDoesNotExist()
    onNodeWithText("Capture or upload").assertDoesNotExist()
    // Both sources are still offered as actions.
    onNodeWithText("Take photo").assertExists()
    onNodeWithText("Choose from device").assertExists()
  }

  @Test
  fun mediaQuestion_restrictedToCaptureKeepsTheCaptureOnlyChip() = runComposeUiTest {
    val controller = mediaForm(appearance = "new")
    setContent { Questions(controller) }

    onNodeWithTag(MEDIA_CAPTURE_ONLY_BADGE_TAG, useUnmergedTree = true).assertExists()
    // Once, as the chip; not repeated in the constraints line.
    onAllNodes(androidx.compose.ui.test.hasText("Capture only"), useUnmergedTree = true)
      .assertCountEquals(1)
    onNodeWithText("Take photo").assertExists()
    onNodeWithText("Choose from device").assertDoesNotExist()
  }

  @Test
  fun fileQuestion_savedBeforeFileUploadsWereRemovedIsShownAsUnsupported() = runComposeUiTest {
    val controller = mediaForm(appearance = null, mediaType = "application/pdf")
    setContent { Questions(controller) }

    onNodeWithText("Leaf photo").assertExists()
    onNodeWithTag(VARIANT_INCOMPATIBLE_WARNING_TAG_PREFIX + "/data/leaf_photo").assertExists()
    onNodeWithText("This question type is no longer supported", substring = true).assertExists()
    // Nothing to answer it with.
    onNodeWithText("Take photo").assertDoesNotExist()
    onNodeWithText("Choose from device").assertDoesNotExist()
    onNodeWithText("Choose file").assertDoesNotExist()
  }
}

private val selectedOptionsForm =
  """
  form_id: "canopy"
  title: "Canopy"
  version: "1"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Canopy"
        fields { name: "health" type: DATA_TYPE_SELECT_ONE }
        fields { name: "drivers" type: DATA_TYPE_SELECT_MULTIPLE }
      }
    }
    secondary_instances {
      id: "health"
      rows {
        fields { key: "name" value { scalar_value { string_value: "poor" } } }
        fields { key: "label" value { scalar_value { string_value: "1 - Poor" } } }
        fields { key: "color" value { scalar_value { string_value: "#C62828" } } }
      }
      rows {
        fields { key: "name" value { scalar_value { string_value: "good" } } }
        fields { key: "label" value { scalar_value { string_value: "2 - Good" } } }
        fields { key: "color" value { scalar_value { string_value: "#1B5E20" } } }
      }
    }
    secondary_instances {
      id: "drivers"
      rows {
        fields { key: "name" value { scalar_value { string_value: "fire" } } }
        fields { key: "label" value { scalar_value { string_value: "Fire" } } }
        fields { key: "color" value { scalar_value { string_value: "#EF6C00" } } }
      }
      rows {
        fields { key: "name" value { scalar_value { string_value: "logging" } } }
        fields { key: "label" value { scalar_value { string_value: "Logging" } } }
      }
      rows {
        fields { key: "name" value { scalar_value { string_value: "grazing" } } }
        fields { key: "label" value { scalar_value { string_value: "Grazing" } } }
      }
    }
    bindings { field_path: "health" type: DATA_TYPE_SELECT_ONE }
    bindings { field_path: "drivers" type: DATA_TYPE_SELECT_MULTIPLE }
  }
  view {
    components {
      control {
        field_ref: "health"
        type: CONTROL_TYPE_SELECT_ONE
        label { text: "Canopy health" }
        appearance: "likert"
        itemset { instance_id: "health" value_ref: "name" label_ref: "label" }
      }
    }
    components {
      control {
        field_ref: "drivers"
        type: CONTROL_TYPE_SELECT_MULTIPLE
        label { text: "Disturbance drivers" }
        itemset { instance_id: "drivers" value_ref: "name" label_ref: "label" }
      }
    }
  }
  """
    .trimIndent()
