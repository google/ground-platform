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
package org.openforis.collectone.web.ui.datacollection

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.ui.datacollection.SurveyMainMap
import org.openforis.collectone.app.ui.map.rememberSurveyMapCamera
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.forms.ui.MapDrawingKind
import org.openforis.collectone.core.forms.ui.WorkbenchExampleForm
import org.openforis.collectone.core.forms.ui.mapDrawingVertices
import org.openforis.collectone.core.forms.ui.setMapDrawingVertices
import org.openforis.collectone.web.ui.WebAppState

/**
 * Drawing a form's polygon on the main map with the mouse, the way the web dashboard hosts it: the
 * crosshair cursor, each clicked vertex reaching the map as it is placed, and closing the ring by
 * clicking the first vertex again.
 */
@OptIn(ExperimentalTestApi::class)
class WebMapDrawingOnMapUiTest {
  private val polygonPath = "/data/plot_boundary"
  private val crosshair =
    Modifier.pointerHoverIcon(PointerIcon.Crosshair, overrideDescendants = true)

  /** A web session with the all-field-types example form open on a seeded map feature. */
  private fun sessionWithOpenForm(): WebAppState =
    WebAppState(dataHolder = sampleDataHolder()).also { state ->
      state.viewModels.dataCollection.updateCustomFormDef(
        XFormsXmlSerializer.deserializeFormDef(WorkbenchExampleForm.ALL_FIELD_TYPES.xformsXml),
        isPreset = true,
      )
      state.viewModels.dataCollection.launchFormForEntity(
        entityId = "0000000a-56d7-5c1d-9457-7457267120a3",
        formId = "form-shade-canopy-audit",
      )
    }

  private fun DesktopComposeUiTest.showMainMap(state: WebAppState) {
    setContent {
      val uiState by state.viewModels.surveyMap.uiState.collectAsState()
      val dataCollection by state.viewModels.dataCollection.uiState.collectAsState()
      val drawingHost = state.formMap.drawingHost
      SurveyMainMap(
        uiState = uiState,
        imagery = state.viewModels.surveyMapImagery.uiState.value,
        actions = state.viewModels.surveyMap,
        pendingIds = emptySet(),
        camera = rememberSurveyMapCamera(uiState = uiState, actions = state.viewModels.surveyMap),
        modifier = Modifier.size(MAP_SIZE.dp).testTag(MAP_TAG),
        collapseSheetOnBackgroundTap = false,
        showNavigationOverlay = false,
        followsMousePointer = true,
        draftGeometry = drawingHost.draftGeometry,
        formGeometries =
          drawingHost.settledFormGeometries(dataCollection.openForm.formGeometryOverlays),
        onDrawingTap =
          if (drawingHost.isDrawing) {
            { at, draftVertexIndex ->
              state.formMap.addDrawingVertex(
                snappedToFirstDraftVertex(drawingHost.draftGeometry, at, draftVertexIndex)
              )
            }
          } else {
            null
          },
        onFormGeometryTap =
          if (dataCollection.isDataCollectionFormOpen) {
            { path -> state.formMap.focusFormQuestion(path) }
          } else {
            null
          },
      )
    }
    waitForIdle()
  }

  private fun DesktopComposeUiTest.mapModifiers(): List<Modifier> =
    onNodeWithTag(MAP_TAG).fetchSemanticsNode().layoutInfo.getModifierInfo().map { it.modifier }

  /** Clicks the map at [at] and lets the tap (which waits out a possible double click) land. */
  private fun DesktopComposeUiTest.clickMap(at: Offset) {
    onNodeWithTag(MAP_TAG).performMouseInput { click(at) }
    mainClock.advanceTimeBy(1_000)
    waitForIdle()
  }

  @Test
  fun drawing_showsTheCrosshairCursor_andRevertsItAfterwards() =
    runDesktopComposeUiTest(width = MAP_SIZE, height = MAP_SIZE) {
      val state = sessionWithOpenForm()
      val host = state.formMap.drawingHost
      showMainMap(state)
      assertFalse(crosshair in mapModifiers(), "no crosshair before drawing")

      host.startDrawing(polygonPath, MapDrawingKind.POLYGON)
      waitForIdle()
      assertTrue(crosshair in mapModifiers(), "crosshair while drawing: ${mapModifiers()}")

      host.cancelDrawing()
      waitForIdle()
      assertFalse(crosshair in mapModifiers(), "no crosshair after drawing")
    }

  @Test
  fun eachClickedVertex_reachesTheMap_soClickingTheFirstOneClosesThePolygon() =
    runDesktopComposeUiTest(width = MAP_SIZE, height = MAP_SIZE) {
      val state = sessionWithOpenForm()
      val host = state.formMap.drawingHost
      val controller = assertNotNull(state.viewModels.dataCollection.activeFormRunner.value)
      fun vertices() =
        mapDrawingVertices(
          controller.formState.fieldStates.getValue(polygonPath),
          MapDrawingKind.POLYGON,
        )
      showMainMap(state)

      host.startDrawing(polygonPath, MapDrawingKind.POLYGON)
      controller.setMapDrawingVertices(polygonPath, MapDrawingKind.POLYGON, emptyList())
      waitForIdle()

      val first = Offset(150f, 150f)
      clickMap(first)
      clickMap(Offset(450f, 150f))
      clickMap(Offset(450f, 450f))
      assertEquals(3, vertices().size)
      assertFalse(host.isRingClosed)
      assertFalse(host.canFinishDrawing(MapDrawingKind.POLYGON, vertices()))

      // The click lands on the first vertex only if the map drew the vertices placed so far: it is
      // hit-tested against the map's current content.
      clickMap(first)
      assertEquals(3, vertices().size, "closing adds no vertex")
      assertTrue(host.isRingClosed, "clicking the first vertex closes the ring")
      assertTrue(host.canFinishDrawing(MapDrawingKind.POLYGON, vertices()))

      host.stopDrawing()
      waitForIdle()
      assertEquals(3, vertices().size, "the closed polygon is kept")
    }

  private companion object {
    const val MAP_TAG = "main_map"
    const val MAP_SIZE = 600
  }
}
