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
package org.openforis.collectone.app.ui.datacollection

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.forms.ui.AppTheme
import org.openforis.collectone.core.forms.ui.CompactFormRunner
import org.openforis.collectone.core.forms.ui.CompactGeometryInput
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.MapDrawingKind
import org.openforis.collectone.core.forms.ui.mapDrawingVertices
import org.openforis.collectone.map.LatLng

/**
 * Submitting the web form runner while a geometry is being drawn on the dashboard's map
 * ([WebMapDrawingHost]): an unfinished drawing holds the submit back and keeps what was drawn, and
 * a finished one is submitted.
 */
@OptIn(ExperimentalTestApi::class)
class WebMapDrawingSubmitUiTest {
  private val formXml =
    """
    <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
      <h:head>
        <h:title>Geometry Survey</h:title>
        <model>
          <instance>
            <data id="geometry_survey" version="1">
              <field_boundary/>
              <trail_path/>
            </data>
          </instance>
          <bind nodeset="/data/field_boundary" type="geoshape" required="true()"/>
          <bind nodeset="/data/trail_path" type="geotrace"/>
        </model>
      </h:head>
      <h:body>
        <input ref="/data/field_boundary"><label>Field Boundary</label></input>
        <input ref="/data/trail_path"><label>Trail Path</label></input>
      </h:body>
    </h:html>
    """
      .trimIndent()

  private val polygon = "/data/field_boundary"
  private val line = "/data/trail_path"
  private val a = LatLng(-1.0, 36.0)
  private val b = LatLng(-1.0, 36.1)
  private val c = LatLng(-1.1, 36.1)

  private val polygonMessage =
    "Finish this shape before submitting: click the first corner again to close it, " +
      "or cancel the drawing."
  private val lineMessage =
    "Finish this line before submitting: add at least 2 vertices, or cancel the drawing."

  private val controller =
    FormRunnerViewModel(formDef = XFormsXmlSerializer.deserializeFormDef(formXml))
  private val host = WebMapDrawingHost(controller = { controller })
  private var submitted: FinalizationResult.Success? = null

  private fun vertices(path: String, kind: MapDrawingKind) =
    mapDrawingVertices(controller.formState.fieldStates.getValue(path), kind).map {
      LatLng(it.latitude, it.longitude)
    }

  private fun ComposeUiTest.showRunner() {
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

  /** Clicks the footer's submit button, whatever it is labelled for the form's validity. */
  private fun ComposeUiTest.clickSubmit() {
    onNode(hasText("Submit") or hasText("Review & submit")).performClick()
    waitForIdle()
  }

  private fun ComposeUiTest.draw(vararg clicks: LatLng) {
    clicks.forEach(host::addVertex)
    waitForIdle()
  }

  @Test
  fun submit_withAnOpenPolygon_isHeldBack_keepsTheVertices_andAsksToFinishOrCancel() =
    runComposeUiTest {
      showRunner()
      host.startDrawing(polygon, MapDrawingKind.POLYGON)
      draw(a, b, c)
      onNodeWithText(polygonMessage).assertDoesNotExist()

      clickSubmit()

      assertNull(submitted)
      onNodeWithText(polygonMessage).assertExists()
      assertEquals(listOf(a, b, c), vertices(polygon, MapDrawingKind.POLYGON))
      assertEquals(polygon, host.activeDrawingPath)
      // Nothing was finalized, so no validation errors are shown either.
      onNodeWithText("is required", substring = true).assertDoesNotExist()
    }

  @Test
  fun closingTheRing_clearsTheMessage_andTheNextSubmitSucceeds() = runComposeUiTest {
    showRunner()
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    draw(a, b, c)
    clickSubmit()
    onNodeWithText(polygonMessage).assertExists()

    draw(a)
    onNodeWithText(polygonMessage).assertDoesNotExist()
    assertNull(submitted)

    clickSubmit()

    assertNotNull(submitted)
    assertFalse(host.isDrawing)
    assertEquals(listOf(a, b, c), vertices(polygon, MapDrawingKind.POLYGON))
  }

  @Test
  fun cancellingTheDrawing_clearsTheMessage_andTheNextSubmitIsValidatedAsUsual() =
    runComposeUiTest {
      showRunner()
      host.startDrawing(polygon, MapDrawingKind.POLYGON)
      draw(a, b, c)
      clickSubmit()
      onNodeWithText(polygonMessage).assertExists()

      onNodeWithText("Cancel").performClick()
      waitForIdle()
      onNodeWithText(polygonMessage).assertDoesNotExist()
      assertFalse(host.isDrawing)
      assertTrue(vertices(polygon, MapDrawingKind.POLYGON).isEmpty())

      clickSubmit()

      // The required polygon is unanswered again, which is an ordinary validation failure.
      assertNull(submitted)
      onNodeWithText("is required", substring = true).assertExists()
      onNodeWithText(polygonMessage).assertDoesNotExist()
    }

  @Test
  fun aClosedPolygon_stillBeingDrawn_isSubmittedLikeClickingDone() = runComposeUiTest {
    showRunner()
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    draw(a, b, c, a)
    assertTrue(host.isDrawing)

    clickSubmit()

    assertNotNull(submitted)
    assertFalse(host.isDrawing)
    assertEquals(listOf(a, b, c), vertices(polygon, MapDrawingKind.POLYGON))
    onNodeWithText(polygonMessage).assertDoesNotExist()
  }

  @Test
  fun submit_withALineOfOneVertex_isHeldBack_untilItHasTwo() = runComposeUiTest {
    showRunner()
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    draw(a, b, c, a)
    host.stopDrawing()
    host.startDrawing(line, MapDrawingKind.LINE)
    draw(a)

    clickSubmit()

    assertNull(submitted)
    onNodeWithText(lineMessage).assertExists()
    assertEquals(listOf(a), vertices(line, MapDrawingKind.LINE))
    assertEquals(line, host.activeDrawingPath)

    draw(b)
    onNodeWithText(lineMessage).assertDoesNotExist()
    clickSubmit()

    assertNotNull(submitted)
    assertEquals(listOf(a, b), vertices(line, MapDrawingKind.LINE))
  }
}
