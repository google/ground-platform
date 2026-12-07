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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer

/** Submitting the stacked (web) form runner while a geometry is being drawn on the host's map. */
@OptIn(ExperimentalTestApi::class)
class CompactFormRunnerMapDrawingUiTest {
  private val formXml =
    """
    <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
      <h:head>
        <h:title>Trail Survey</h:title>
        <model>
          <instance>
            <data id="trail_survey" version="1">
              <trail_path/>
            </data>
          </instance>
          <bind nodeset="/data/trail_path" type="geotrace"/>
        </model>
      </h:head>
      <h:body>
        <input ref="/data/trail_path"><label>Trail Path</label></input>
      </h:body>
    </h:html>
    """
      .trimIndent()

  private val line = "/data/trail_path"
  private val lineMessage =
    "Finish this line before submitting: add at least 2 vertices, or cancel the drawing."

  private val controller =
    FormRunnerViewModel(formDef = XFormsXmlSerializer.deserializeFormDef(formXml))
  private var submitted: FinalizationResult.Success? = null

  /** A host that is drawing [line], holding back submitting or not as [blocksSubmit] says. */
  private class DrawingHost(path: String, private val blocksSubmit: Boolean) :
    CompactMapDrawingHost {
    override var activeDrawingPath by mutableStateOf<String?>(path)
      private set

    override val blocksSubmitWhileUnfinished: Boolean
      get() = blocksSubmit

    override fun startDrawing(path: String, kind: MapDrawingKind) {
      activeDrawingPath = path
    }

    override fun stopDrawing() {
      activeDrawingPath = null
    }
  }

  private fun ComposeUiTest.showRunner(host: CompactMapDrawingHost) {
    setContent {
      AppTheme {
        CompactFormRunner(
          controller,
          modifier = Modifier.verticalScroll(rememberScrollState()),
          onSubmitted = { submitted = it },
          geometryInput = CompactGeometryInput.MapDrawing(host = host),
        )
      }
    }
    waitForIdle()
  }

  @Test
  fun submit_withAHostThatDoesNotHoldItBack_endsAnUnfinishedDrawingAndSubmits() = runComposeUiTest {
    val host = DrawingHost(line, blocksSubmit = false)
    controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 0.0, 0.0)
    showRunner(host)

    onNodeWithText("Submit").performClick()
    waitForIdle()

    assertNotNull(submitted)
    assertNull(host.activeDrawingPath)
    onNodeWithText(lineMessage).assertDoesNotExist()
  }

  @Test
  fun submit_withAHostThatHoldsItBack_keepsDrawingAndShowsTheMessageOnTheQuestion() =
    runComposeUiTest {
      val host = DrawingHost(line, blocksSubmit = true)
      controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 0.0, 0.0)
      showRunner(host)

      onNodeWithText("Submit").performClick()
      waitForIdle()

      assertNull(submitted)
      assertEquals(line, host.activeDrawingPath)
      onNodeWithText(lineMessage).assertExists()

      // A second vertex finishes the line: the message goes and submitting ends the drawing.
      controller.addMapDrawingVertex(line, MapDrawingKind.LINE, 1.0, 1.0)
      waitForIdle()
      onNodeWithText(lineMessage).assertDoesNotExist()
      onNodeWithText("Submit").performClick()
      waitForIdle()

      assertNotNull(submitted)
      assertNull(host.activeDrawingPath)
    }
}
