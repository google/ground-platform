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

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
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
  fun tabTraversal_skipsQuestionHeadingsAndReadOnlyCards() = runComposeUiTest {
    val controller = formController(tabTraversalForm)
    showRunner(controller)

    val inputs = onAllNodes(hasSetTextAction())
    assertEquals(4, inputs.fetchSemanticsNodes().size)

    // Start inside the first question's text field and tab forward through every editable input.
    inputs[0].performClick()
    waitForIdle()
    inputs[0].assertIsFocused()

    inputs[0].performKeyInput { pressKey(Key.Tab) }
    waitForIdle()
    inputs[1].assertIsFocused()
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

    // Reverse traversal (Shift+Tab) also skips every card heading and chevron.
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
          """
          form_id: "earth_tab"
          title: "Earth Plot Check"
          version: "1"
          model {
            primary_instance {
              record_schema {
                name: "data"
                title: "Earth Plot Check"
                fields { name: "observer" type: TYPE_STRING }
                fields { name: "canopy_photo" type: TYPE_BINARY }
                fields { name: "remarks" type: TYPE_STRING }
              }
            }
            bindings { field_path: "observer" type: TYPE_STRING required_expression: "true()" }
            bindings {
              field_path: "canopy_photo"
              type: TYPE_BINARY
              required_expression: "true()"
            }
            bindings { field_path: "remarks" type: TYPE_STRING required_expression: "true()" }
          }
          view {
            components {
              control {
                field_ref: "observer"
                type: CONTROL_INPUT
                label { text: "Observer name" }
              }
            }
            components {
              control {
                field_ref: "canopy_photo"
                type: CONTROL_UPLOAD
                label { text: "Canopy photo" }
                media_type: "image/*"
              }
            }
            components {
              control { field_ref: "remarks" type: CONTROL_INPUT label { text: "Remarks" } }
            }
          }
          """
            .trimIndent()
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
          """
          form_id: "toggle_tab"
          title: "Tree Survey"
          version: "1"
          model {
            primary_instance {
              record_schema {
                name: "data"
                title: "Tree Survey"
                fields { name: "first" type: TYPE_INT32 }
                fields { name: "second" type: TYPE_INT32 }
              }
            }
            bindings { field_path: "first" type: TYPE_INT32 required_expression: "true()" }
            bindings { field_path: "second" type: TYPE_INT32 required_expression: "true()" }
          }
          view {
            components {
              control { field_ref: "first" type: CONTROL_INPUT label { text: "First count" } }
            }
            components {
              control { field_ref: "second" type: CONTROL_INPUT label { text: "Second count" } }
            }
          }
          """
            .trimIndent()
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
          """
          form_id: "auto_collapse"
          title: "Plot Measurements"
          version: "1"
          model {
            primary_instance {
              record_schema {
                name: "data"
                title: "Plot Measurements"
                fields { name: "dbh" type: TYPE_INT32 }
                fields { name: "height" type: TYPE_INT32 }
              }
            }
            bindings { field_path: "dbh" type: TYPE_INT32 required_expression: "true()" }
            bindings { field_path: "height" type: TYPE_INT32 required_expression: "true()" }
          }
          view {
            components {
              control { field_ref: "dbh" type: CONTROL_INPUT label { text: "Diameter (cm)" } }
            }
            components {
              control { field_ref: "height" type: CONTROL_INPUT label { text: "Height (m)" } }
            }
          }
          """
            .trimIndent()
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
  fun tabTraversal_acrossTextSelectOneAndBoolean_skipsEveryQuestionHeading() = runComposeUiTest {
    val controller =
      formController(
        """
        form_id: "mixed_tab"
        title: "Mixed Controls Survey"
        version: "1"
        model {
          primary_instance {
            record_schema {
              name: "data"
              title: "Mixed Controls Survey"
              fields { name: "observer" type: TYPE_STRING }
              fields { name: "land_cover" type: TYPE_SELECT_ONE }
              fields { name: "verified" type: TYPE_BOOLEAN }
              fields { name: "remarks" type: TYPE_STRING }
            }
          }
          bindings { field_path: "observer" type: TYPE_STRING required_expression: "true()" }
          bindings {
            field_path: "land_cover"
            type: TYPE_SELECT_ONE
            required_expression: "true()"
          }
          bindings { field_path: "verified" type: TYPE_BOOLEAN required_expression: "true()" }
          bindings { field_path: "remarks" type: TYPE_STRING required_expression: "true()" }
        }
        view {
          components {
            control { field_ref: "observer" type: CONTROL_INPUT label { text: "Observer name" } }
          }
          components {
            control {
              field_ref: "land_cover"
              type: CONTROL_SELECT_ONE
              label { text: "Land cover" }
              choices { value: "forest" label { text: "Forest" } }
              choices { value: "cropland" label { text: "Cropland" } }
            }
          }
          components {
            control { field_ref: "verified" type: CONTROL_INPUT label { text: "Verified" } }
          }
          components {
            control { field_ref: "remarks" type: CONTROL_INPUT label { text: "Remarks" } }
          }
        }
        """
          .trimIndent()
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

private val tabTraversalForm =
  """
  form_id: "tab_test"
  title: "Plot Survey"
  version: "1"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Plot Survey"
        fields { name: "species" type: TYPE_STRING }
        fields { name: "soil" type: TYPE_STRING }
        fields { name: "slope" type: TYPE_STRING }
        fields { name: "note_item" type: TYPE_STRING }
        fields { name: "count" type: TYPE_INT32 }
      }
      default_values {
        fields {
          key: "note_item"
          value { scalar_value { string_value: "Measure from the center stake." } }
        }
      }
    }
    bindings { field_path: "species" type: TYPE_STRING required_expression: "true()" }
    bindings { field_path: "soil" type: TYPE_STRING required_expression: "true()" }
    bindings { field_path: "slope" type: TYPE_STRING required_expression: "true()" }
    bindings { field_path: "note_item" type: TYPE_STRING read_only: true }
    bindings { field_path: "count" type: TYPE_INT32 required_expression: "true()" }
  }
  view {
    components {
      control { field_ref: "species" type: CONTROL_INPUT label { text: "Tree species" } }
    }
    components {
      control { field_ref: "soil" type: CONTROL_INPUT label { text: "Soil type" } }
    }
    components {
      control { field_ref: "slope" type: CONTROL_INPUT label { text: "Slope grade" } }
    }
    components {
      control { field_ref: "note_item" type: CONTROL_INPUT label { text: "Field note" } }
    }
    components {
      control { field_ref: "count" type: CONTROL_INPUT label { text: "Tree count" } }
    }
  }
  """
    .trimIndent()
