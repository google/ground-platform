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
package org.openforis.collectone.core.forms.ui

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
import androidx.compose.ui.test.assertWidthIsEqualTo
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
import org.openforis.collectone.core.forms.ui.choice.RANK_ITEM_TAG_PREFIX
import org.openforis.collectone.core.forms.ui.choice.SELECTED_CHOICE_CHECK_TAG
import org.openforis.collectone.core.forms.ui.controls.SLIDER_THUMB_TAG
import org.openforis.collectone.core.forms.ui.datetime.TIME_FIELD_TAG
import org.openforis.collectone.core.forms.ui.datetime.TIME_PICKER_CONFIRM_TAG
import org.openforis.collectone.core.forms.ui.datetime.TIME_PICKER_DIALOG_TAG
import org.openforis.collectone.core.forms.ui.media.MEDIA_CAPTURE_ONLY_BADGE_TAG

/** How the individual question widgets render and behave: time, text, choice, rank and media. */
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
      title = "Arrival",
      model =
        """
        <instance><data id="arrival" version="1"><arrival_time/></data></instance>
        <bind nodeset="/data/arrival_time" type="time"/>
        """,
      body = """<input ref="/data/arrival_time"><label>Arrival time</label></input>""",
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
      title = "Notes",
      model =
        """
        <instance><data id="field_notes" version="1"><notes/></data></instance>
        <bind nodeset="/data/notes" type="string"${constraint?.let { " constraint=\"$it\"" }.orEmpty()}/>
        """,
      body =
        """<input ref="/data/notes"${if (isMultiline) " appearance=\"multiline\"" else ""}><label>Notes</label></input>""",
    )

  @Test
  fun textQuestion_countsCharactersAgainstTheLimitOfItsValidationRule() = runComposeUiTest {
    val controller = textForm("string-length(.) &lt;= 10")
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
    val controller = textForm("string-length(.) &lt;= 5000")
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
  fun rangeQuestion_hasAWideHandle() = runComposeUiTest {
    val controller =
      formController(
        title = "Canopy",
        model =
          """
          <instance><data id="canopy" version="1"><cover/></data></instance>
          <bind nodeset="/data/cover" type="int"/>
          """,
        body =
          """<range ref="/data/cover" start="0" end="100" step="5"><label>Cover</label></range>""",
      )
    setContent { Questions(controller) }

    onNodeWithTag(SLIDER_THUMB_TAG, useUnmergedTree = true).assertWidthIsEqualTo(12.dp)
  }

  @Test
  fun selectedOptions_showOneStandaloneCheckWithOrWithoutAChoiceColor() = runComposeUiTest {
    val controller =
      formController(
        title = "Canopy",
        model =
          """
          <instance><data id="canopy" version="1"><health/><drivers/></data></instance>
          <instance id="health">
            <root>
              <item><name>poor</name><label>1 - Poor</label><color>#C62828</color></item>
              <item><name>good</name><label>2 - Good</label><color>#1B5E20</color></item>
            </root>
          </instance>
          <instance id="drivers">
            <root>
              <item><name>fire</name><label>Fire</label><color>#EF6C00</color></item>
              <item><name>logging</name><label>Logging</label></item>
              <item><name>grazing</name><label>Grazing</label></item>
            </root>
          </instance>
          <bind nodeset="/data/health" type="select1"/>
          <bind nodeset="/data/drivers" type="select"/>
          """,
        body =
          """
          <select1 ref="/data/health" appearance="likert">
            <label>Canopy health</label>
            <itemset nodeset="instance('health')/root/item">
              <value ref="name"/><label ref="label"/>
            </itemset>
          </select1>
          <select ref="/data/drivers">
            <label>Disturbance drivers</label>
            <itemset nodeset="instance('drivers')/root/item">
              <value ref="name"/><label ref="label"/>
            </itemset>
          </select>
          """,
      )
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

  @Test
  fun rankRows_haveOneHeightWhateverTheLabelLength() = runComposeUiTest {
    val longLabel =
      "Restore the riparian buffer along every seasonal stream, replant native canopy species " +
        "on the upper slopes, and keep organic mulch on the soil through the dry season"
    val controller =
      formController(
        title = "Priorities",
        model =
          """
          <instance><data id="priorities" version="1"><priority_rank/></data></instance>
          <bind nodeset="/data/priority_rank" type="rank"/>
          """,
        body =
          """
          <rank ref="/data/priority_rank">
            <label>Rank the interventions</label>
            <item><label>Mulch</label><value>short</value></item>
            <item><label>Indigenous shade tree enrichment planting</label><value>medium</value></item>
            <item><label>$longLabel</label><value>long</value></item>
          </rank>
          """,
      )
    setContent { Questions(controller) }

    val heights =
      listOf("short", "medium", "long").map { value ->
        onNodeWithTag(RANK_ITEM_TAG_PREFIX + value).fetchSemanticsNode().size.height
      }

    assertEquals(heights[0], heights[1], "one-line and two-line rows")
    assertEquals(heights[0], heights[2], "one-line and truncated rows")
    // The long label is still there in full for assistive technology; only its display is cut.
    onNodeWithText(longLabel).assertExists()
  }

  private fun mediaForm(appearance: String?) =
    formController(
      title = "Voucher",
      model =
        """
        <instance><data id="voucher" version="1"><leaf_photo/></data></instance>
        <bind nodeset="/data/leaf_photo" type="binary"/>
        """,
      body =
        """
        <upload ref="/data/leaf_photo" mediatype="image/*"${appearance?.let { " appearance=\"$it\"" }.orEmpty()}>
          <label>Leaf photo</label>
        </upload>
        """,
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
}
