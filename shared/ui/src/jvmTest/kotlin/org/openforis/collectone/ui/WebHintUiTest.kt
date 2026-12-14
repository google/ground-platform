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

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test

/**
 * Which wording of a question's hint each runner shows: the mobile runner always shows the hint,
 * the web runner shows the question's web hint (`collectone:webHint`) when it has one.
 */
@OptIn(ExperimentalTestApi::class)
class WebHintUiTest {

  @Test
  fun mobileRunner_showsTheHint_notItsWebWording() = runComposeUiTest {
    showMobileRunner(boundaryForm(webHint = WEB_HINT))

    onNodeWithText(HINT).assertExists()
    onNodeWithText(WEB_HINT).assertDoesNotExist()
  }

  @Test
  fun webRunner_showsTheWebWording_notTheHint() = runComposeUiTest {
    showWebRunner(boundaryForm(webHint = WEB_HINT))

    onNodeWithText(WEB_HINT).assertExists()
    onNodeWithText(HINT).assertDoesNotExist()
  }

  @Test
  fun mobileRunner_showsAHintWithoutWebWordingUnchanged() = runComposeUiTest {
    showMobileRunner(boundaryForm(webHint = null))

    onNodeWithText(HINT).assertExists()
  }

  @Test
  fun webRunner_showsAHintWithoutWebWordingUnchanged() = runComposeUiTest {
    showWebRunner(boundaryForm(webHint = null))

    onNodeWithText(HINT).assertExists()
  }

  private fun ComposeUiTest.showMobileRunner(controller: FormRunnerViewModel) = setContent {
    AppTheme { MobileFormRunner(controller) }
  }

  private fun ComposeUiTest.showWebRunner(controller: FormRunnerViewModel) = setContent {
    AppTheme {
      CompactFormRunner(controller, modifier = Modifier.verticalScroll(rememberScrollState()))
    }
  }

  /** A one-question form whose hint is [HINT], reworded for web as [webHint] when given. */
  private fun boundaryForm(webHint: String?): FormRunnerViewModel {
    val webHintAttribute =
      webHint
        ?.let {
          """
          foreign_attributes {
            namespace_uri: "http://openforis.org/collect-one/xforms"
            qualified_name: "collectone:webHint"
            value: "$it"
          }
          """
        }
        .orEmpty()
    return formController(
      """
      form_id: "plots"
      title: "Plots"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Plots"
            fields { name: "boundary_note" type: TYPE_STRING }
          }
        }
        bindings {
          field_path: "boundary_note"
          type: TYPE_STRING
          $webHintAttribute
        }
      }
      view {
        components {
          control {
            field_ref: "boundary_note"
            type: CONTROL_INPUT
            label { text: "Boundary" }
            hint { text: "$HINT" }
          }
        }
      }
      """
    )
  }

  private companion object {
    const val HINT = "Walk or draw the plot boundary."
    const val WEB_HINT = "Draw the plot boundary."
  }
}
