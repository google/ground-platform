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

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer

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
    val webHintAttribute = webHint?.let { "collectone:webHint=\"$it\"" }.orEmpty()
    return FormRunnerViewModel(
      formDef =
        XFormsXmlSerializer.deserializeFormDef(
          """
          <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml"
                  xmlns:collectone="http://openforis.org/collect-one/xforms">
            <h:head>
              <h:title>Plots</h:title>
              <model>
                <instance><data id="plots" version="1"><boundary_note/></data></instance>
                <bind nodeset="/data/boundary_note" type="string" $webHintAttribute/>
              </model>
            </h:head>
            <h:body>
              <input ref="/data/boundary_note"><label>Boundary</label><hint>$HINT</hint></input>
            </h:body>
          </h:html>
          """
            .trimIndent()
        )
    )
  }

  private companion object {
    const val HINT = "Walk or draw the plot boundary."
    const val WEB_HINT = "Draw the plot boundary."
  }
}
