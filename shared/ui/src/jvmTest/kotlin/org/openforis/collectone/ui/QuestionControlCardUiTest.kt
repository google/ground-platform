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

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test

/**
 * When [QuestionControlCard] shows a question's validation errors: on blur or when the runner asks
 * for them (Next / Submit), never while the collector is still typing.
 */
@OptIn(ExperimentalTestApi::class)
class QuestionControlCardUiTest {

  private fun heightAndNotesForm() =
    formController(
      """
      form_id: "trees"
      title: "Tree Survey"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Tree Survey"
            fields { name: "height_m" type: DATA_TYPE_DOUBLE }
            fields { name: "notes" type: DATA_TYPE_STRING }
          }
        }
        bindings {
          field_path: "height_m"
          type: DATA_TYPE_DOUBLE
          constraint_expression: ". > 0"
          constraint_message: "Height must be positive"
        }
        bindings { field_path: "notes" type: DATA_TYPE_STRING }
      }
      view {
        components {
          control { field_ref: "height_m" type: CONTROL_TYPE_INPUT label { text: "Height (meters)" } }
        }
        components { control { field_ref: "notes" type: CONTROL_TYPE_INPUT label { text: "Notes" } } }
      }
      """
        .trimIndent()
    )

  @Test
  fun invalidAnswer_isHiddenWhileTheFieldHasFocus() = runComposeUiTest {
    val controller = heightAndNotesForm()
    setContent {
      AppTheme {
        QuestionControlCard(controller.currentQuestion(), controller, showValidationErrors = false)
      }
    }

    onAllNodes(hasSetTextAction())[0].performTextInput("-5")

    onNodeWithText("Height must be positive").assertDoesNotExist()
  }

  @Test
  fun invalidAnswer_isShownOnceFocusLeavesTheQuestion() = runComposeUiTest {
    val controller = heightAndNotesForm()
    setContent {
      val uiState by controller.uiState.collectAsState()
      AppTheme {
        Column {
          uiState.steps.filterIsInstance<FormWizardStep.QuestionStep>().forEach { step ->
            QuestionControlCard(step.control, controller, showValidationErrors = false)
          }
        }
      }
    }

    onAllNodes(hasSetTextAction())[0].performTextInput("-5")
    onAllNodes(hasSetTextAction())[1].performClick()

    onNodeWithText("Height must be positive").assertExists()
  }

  @Test
  fun invalidAnswer_isShownWithoutInteractionWhenTheRunnerAsks() = runComposeUiTest {
    val controller = heightAndNotesForm()
    controller.updateDouble("/data/height_m", -5.0)
    setContent {
      AppTheme {
        QuestionControlCard(controller.currentQuestion(), controller, showValidationErrors = true)
      }
    }

    onNodeWithText("Height must be positive").assertExists()
  }

  @Test
  fun untouchedInvalidAnswer_isHiddenUntilTheRunnerAsks() = runComposeUiTest {
    val controller = heightAndNotesForm()
    controller.updateDouble("/data/height_m", -5.0)
    setContent {
      AppTheme {
        QuestionControlCard(controller.currentQuestion(), controller, showValidationErrors = false)
      }
    }

    onNodeWithText("Height must be positive").assertDoesNotExist()
  }

  @Test
  fun mobileVariant_rendersGpsControlNormally_whileWebVariantRendersFallbackWarning() =
    runComposeUiTest {
      val controller =
        formController(
          """
          form_id: "trees"
          title: "Tree GPS"
          version: "1"
          model {
            primary_instance {
              record_schema {
                name: "data"
                title: "Tree GPS"
                fields { name: "tree_gps" type: DATA_TYPE_GEOPOINT }
              }
            }
            bindings { field_path: "tree_gps" type: DATA_TYPE_GEOPOINT required_expression: "true()" }
          }
          view {
            components {
              control {
                field_ref: "tree_gps"
                type: CONTROL_TYPE_INPUT
                label { text: "Tree GPS location" }
                hint { text: "Walk to the base of the trunk" }
              }
            }
          }
          """
            .trimIndent()
        )

      // Default variant is MOBILE: renders normally without fallback warning.
      setContent {
        AppTheme {
          QuestionControlCard(
            controller.currentQuestion(),
            controller,
            showValidationErrors = false,
          )
        }
      }
      onNodeWithText("Tree GPS location *").assertExists()
      onNodeWithText("Walk to the base of the trunk").assertExists()
      onNodeWithTag("variant_incompatible_warning_/data/tree_gps").assertDoesNotExist()

      // Under WEB variant, GPS-only geometry is compatible (no compatibility warning).
      setContent {
        AppTheme {
          CompositionLocalProvider(LocalFormVariant provides FormVariant.WEB) {
            QuestionControlCard(
              controller.currentQuestion(),
              controller,
              showValidationErrors = false,
            )
          }
        }
      }
      onNodeWithText("Tree GPS location *").assertExists()
      onNodeWithText("Walk to the base of the trunk").assertExists()
      onNodeWithTag("variant_incompatible_warning_/data/tree_gps").assertDoesNotExist()

      // Under GOOGLE_EARTH variant, renders title, hint, and fallback warning without the input
      // widget.
      setContent {
        AppTheme {
          CompositionLocalProvider(LocalFormVariant provides FormVariant.GOOGLE_EARTH) {
            QuestionControlCard(
              controller.currentQuestion(),
              controller,
              showValidationErrors = false,
            )
          }
        }
      }
      onNodeWithText("Tree GPS location").assertExists()
      onNodeWithText("Walk to the base of the trunk").assertExists()
      onNodeWithTag("variant_incompatible_warning_/data/tree_gps").assertExists()
      onNodeWithText(
          "Location questions aren't available on Google Earth. This question will be skipped. Contact the survey organizer to resolve this."
        )
        .assertExists()
    }
}
