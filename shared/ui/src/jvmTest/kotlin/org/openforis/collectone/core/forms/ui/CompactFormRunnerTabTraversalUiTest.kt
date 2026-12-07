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
package org.openforis.collectone.core.forms.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.core.forms.model.FinalizationResult

/** Keyboard Tab / Shift+Tab focus traversal tests for [CompactFormRunner]. */
@OptIn(ExperimentalTestApi::class)
class CompactFormRunnerTabTraversalUiTest {

  private fun ComposeUiTest.showRunner(
    controller: FormRunnerViewModel,
    onSubmitted: (FinalizationResult.Success) -> Unit = {},
  ) = setContent {
    AppTheme {
      CompactFormRunner(
        controller,
        modifier = Modifier.verticalScroll(rememberScrollState()),
        onSubmitted = onSubmitted,
      )
    }
  }

  @Test
  fun tabTraversal_skipsQuestionAndSectionHeadingsAndReadOnlyCards() = runComposeUiTest {
    val controller =
      formController(
        title = "Plot Survey",
        model =
          """
          <instance>
            <data id="tab_test" version="1">
              <species/>
              <site><soil/><slope/></site>
              <note_item>Measure from the center stake.</note_item>
              <count/>
            </data>
          </instance>
          <bind nodeset="/data/species" type="string" required="true()"/>
          <bind nodeset="/data/site/soil" type="string" required="true()"/>
          <bind nodeset="/data/site/slope" type="string" required="true()"/>
          <bind nodeset="/data/note_item" type="string" readonly="true()"/>
          <bind nodeset="/data/count" type="int" required="true()"/>
          """,
        body =
          """
          <input ref="/data/species"><label>Tree species</label></input>
          <group ref="/data/site" appearance="field-list">
            <label>Site details</label>
            <input ref="/data/site/soil"><label>Soil type</label></input>
            <input ref="/data/site/slope"><label>Slope grade</label></input>
          </group>
          <input ref="/data/note_item"><label>Field note</label></input>
          <input ref="/data/count"><label>Tree count</label></input>
          """,
      )
    showRunner(controller)

    // Section heading keeps accessibility heading semantics (separate from question card eyebrows).
    onNode(hasText("Site details") and isHeading()).assertExists()

    val inputs = onAllNodes(hasSetTextAction())
    assertEquals(4, inputs.fetchSemanticsNodes().size)

    // Start inside the first question's text field and tab forward through every editable input.
    inputs[0].performClick()
    waitForIdle()
    inputs[0].assertIsFocused()

    inputs[0].performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    inputs[1].assertIsFocused()
    onNode(hasText("Site details") and isHeading())
      .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Focused))
    onNodeWithText("Soil type *").assertIsNotFocused()

    inputs[1].performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    inputs[2].assertIsFocused()
    onNodeWithText("Slope grade *").assertIsNotFocused()

    // Read-only note card (and its heading + chevron) is skipped completely.
    inputs[2].performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    inputs[3].assertIsFocused()
    onNodeWithText("Field note").assertIsNotFocused()
    onNodeWithText("Tree count *").assertIsNotFocused()

    // Forward tab from the last input goes straight to the Review & submit action button.
    inputs[3].performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    onNodeWithText("Review & submit").assertIsFocused()

    // Reverse traversal (Shift+Tab) also skips every card heading, chevron, and section heading.
    onNodeWithText("Review & submit").performKeyInput {
      withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) }
    }
    waitForIdle()
    inputs[3].assertIsFocused()

    inputs[3].performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
    waitForIdle()
    inputs[2].assertIsFocused()

    inputs[2].performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
    waitForIdle()
    inputs[1].assertIsFocused()

    inputs[1].performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
    waitForIdle()
    inputs[0].assertIsFocused()
  }

  @Test
  fun tabTraversal_googleEarthVariant_skipsIncompatibleCardHeadingsAndChevrons() =
    runComposeUiTest {
      val baseController =
        formController(
          title = "Earth Plot Check",
          model =
            """
          <instance>
            <data id="earth_tab" version="1">
              <observer/>
              <canopy_photo/>
              <remarks/>
            </data>
          </instance>
          <bind nodeset="/data/observer" type="string" required="true()"/>
          <bind nodeset="/data/canopy_photo" type="binary" required="true()"/>
          <bind nodeset="/data/remarks" type="string" required="true()"/>
          """,
          body =
            """
          <input ref="/data/observer"><label>Observer name</label></input>
          <upload ref="/data/canopy_photo" mediatype="image/*"><label>Canopy photo</label></upload>
          <input ref="/data/remarks"><label>Remarks</label></input>
          """,
        )
      val controller =
        FormRunnerViewModel(
          formDef = baseController.session.compiledForm.formDef,
          variant = FormVariant.GOOGLE_EARTH,
        )
      setContent {
        AppTheme {
          CompactFormRunner(
            controller,
            showHeader = false,
            variant = FormVariant.GOOGLE_EARTH,
            modifier = Modifier.verticalScroll(rememberScrollState()),
          )
        }
      }

      val inputs = onAllNodes(hasSetTextAction())
      assertEquals(2, inputs.fetchSemanticsNodes().size)

      inputs[0].performClick()
      waitForIdle()
      inputs[0].assertIsFocused()

      // Tab jumps from Observer directly to Remarks, skipping the incompatible photo card and the
      // Remarks heading row / chevron button.
      inputs[0].performKeyInput { pressKey(Key.Tab) }
      waitForIdle()
      inputs[1].assertIsFocused()

      inputs[1].performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
      waitForIdle()
      inputs[0].assertIsFocused()
    }

  @Test
  fun questionCardHeaderAndChevron_remainClickableToCollapseAndExpand_andCollapsedHeadersAreSkipped() =
    runComposeUiTest {
      val controller =
        formController(
          title = "Tree Survey",
          model =
            """
            <instance><data id="toggle_tab" version="1"><first/><second/></data></instance>
            <bind nodeset="/data/first" type="int" required="true()"/>
            <bind nodeset="/data/second" type="int" required="true()"/>
            """,
          body =
            """
            <input ref="/data/first"><label>First count</label></input>
            <input ref="/data/second"><label>Second count</label></input>
            """,
        )
      showRunner(controller)

      assertEquals(2, onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)

      // Clicking the header row collapses the first card.
      onNodeWithText("First count *").performClick()
      waitForIdle()
      assertEquals(1, onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
      onNodeWithContentDescription("Expand question").assertExists()

      // Clicking inside the second input and pressing Shift+Tab skips the collapsed card's heading
      // and chevron (landing on Collapse all in the form header, never the collapsed card header).
      onAllNodes(hasSetTextAction())[0].performClick()
      waitForIdle()
      onAllNodes(hasSetTextAction())[0].assertIsFocused()
      onAllNodes(hasSetTextAction())[0].performKeyInput {
        withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) }
      }
      waitForIdle()
      onNodeWithText("Collapse all").assertIsFocused()
      onNodeWithText("First count *").assertIsNotFocused()
      onNodeWithContentDescription("Expand question").assertIsNotFocused()

      // Clicking the chevron re-expands the first card.
      onNodeWithContentDescription("Expand question").performClick()
      waitForIdle()
      assertEquals(2, onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
      assertEquals(
        2,
        onAllNodesWithContentDescription("Collapse question").fetchSemanticsNodes().size,
      )
    }

  @Test
  fun tabTraversal_answeringFirstIntegerInput_autoCollapsesAndMovesDirectlyToSecondInput() =
    runComposeUiTest {
      val controller =
        formController(
          title = "Plot Measurements",
          model =
            """
            <instance><data id="auto_collapse" version="1"><dbh/><height/></data></instance>
            <bind nodeset="/data/dbh" type="int" required="true()"/>
            <bind nodeset="/data/height" type="int" required="true()"/>
            """,
          body =
            """
            <input ref="/data/dbh"><label>Diameter (cm)</label></input>
            <input ref="/data/height"><label>Height (m)</label></input>
            """,
        )
      showRunner(controller)

      val inputs = onAllNodes(hasSetTextAction())
      inputs[0].performClick()
      inputs[0].performTextInput("42")
      waitForIdle()

      // While typing, the first card remains open. Tabbing out moves focus directly to the second
      // card's input and auto-collapses the first card.
      inputs[0].performKeyInput { pressKey(Key.Tab) }
      waitForIdle()

      assertEquals(1, onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
      onAllNodes(hasSetTextAction())[0].assertIsFocused()
      onNodeWithText("42").assertExists()
    }

  @Test
  fun tabTraversal_repeatSection_preservesHeadingSemanticsAndSkipsCardHeaders() = runComposeUiTest {
    val controller = RunnerTestForms.branchRepeat()
    controller.addRepeatInstanceAndOpen("/data/branch")
    showRunner(controller)

    onNode(hasText("Branch") and isHeading()).assertExists()
    onNode(hasText("Branch #1") and isHeading()).assertExists()

    val input = onNode(hasSetTextAction())
    input.performClick()
    waitForIdle()
    input.assertIsFocused()

    // Shift+Tab skips the "Branch length (m)" card heading and chevron and moves straight to the
    // entry's delete action button.
    input.performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
    waitForIdle()
    onNodeWithText("Branch length (m)").assertIsNotFocused()
    onNodeWithContentDescription("Collapse question").assertIsNotFocused()
    onNodeWithContentDescription("Delete Branch #1").assertIsFocused()
  }

  @Test
  fun tabTraversal_acrossTextSelectOneAndBoolean_skipsEveryQuestionHeading() = runComposeUiTest {
    val controller =
      formController(
        title = "Mixed Controls Survey",
        model =
          """
          <instance>
            <data id="mixed_tab" version="1">
              <observer/>
              <land_cover/>
              <verified/>
              <remarks/>
            </data>
          </instance>
          <bind nodeset="/data/observer" type="string" required="true()"/>
          <bind nodeset="/data/land_cover" type="string" required="true()"/>
          <bind nodeset="/data/verified" type="boolean" required="true()"/>
          <bind nodeset="/data/remarks" type="string" required="true()"/>
          """,
        body =
          """
          <input ref="/data/observer"><label>Observer name</label></input>
          <select1 ref="/data/land_cover">
            <label>Land cover</label>
            <item><label>Forest</label><value>forest</value></item>
            <item><label>Cropland</label><value>cropland</value></item>
          </select1>
          <input ref="/data/verified"><label>Verified</label></input>
          <input ref="/data/remarks"><label>Remarks</label></input>
          """,
      )
    showRunner(controller)

    val textInputs = onAllNodes(hasSetTextAction())
    textInputs[0].performClick()
    waitForIdle()
    textInputs[0].assertIsFocused()

    // Text → first select1 option (skips "Land cover *" heading row and chevron).
    textInputs[0].performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    onNodeWithText("Land cover *").assertIsNotFocused()
    onNodeWithText("Forest").assertIsFocused()

    // Select1 first option → second option.
    onNodeWithText("Forest").performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    onNodeWithText("Cropland").assertIsFocused()

    // Select1 last option → boolean "Yes" button (skips "Verified *" heading row and chevron).
    onNodeWithText("Cropland").performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    onNodeWithText("Verified *").assertIsNotFocused()
    onNodeWithText("Yes").assertIsFocused()

    // Boolean "Yes" → "No" → next text input (skips "Remarks *" heading row and chevron).
    onNodeWithText("Yes").performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    onNodeWithText("No").assertIsFocused()

    onNodeWithText("No").performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    onNodeWithText("Remarks *").assertIsNotFocused()
    textInputs[1].assertIsFocused()
  }
}
