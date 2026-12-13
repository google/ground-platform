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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.ui.datacollection.formGeometryOverlays
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.LngLatBounds
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.MapDrawingKind
import org.openforis.collectone.ui.UnfinishedMapDrawing
import org.openforis.collectone.ui.mapDrawingVertices
import org.openforis.collectone.ui.setMapDrawingVertices
import org.openforis.collectone.ui.undoMapDrawingVertex
import org.openforis.collectone.ui.unfinishedMapDrawing

/** The web dashboard's draw-on-map host and the form geometry helpers around it. */
class WebMapDrawingHostTest {
  private val formXml =
    """
    <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
      <h:head>
        <h:title>Geometry Survey</h:title>
        <model>
          <instance>
            <data id="geometry_survey" version="1">
              <plot_center/>
              <field_boundary/>
              <notes/>
            </data>
          </instance>
          <bind nodeset="/data/plot_center" type="geopoint"/>
          <bind nodeset="/data/field_boundary" type="geoshape"/>
          <bind nodeset="/data/notes" type="string"/>
        </model>
      </h:head>
      <h:body>
        <input ref="/data/plot_center"><label>Plot Center</label></input>
        <input ref="/data/field_boundary"><label>Field Boundary</label></input>
        <input ref="/data/notes"><label>Notes</label></input>
      </h:body>
    </h:html>
    """
      .trimIndent()

  private val point = "/data/plot_center"
  private val polygon = "/data/field_boundary"

  private val controller =
    FormRunnerViewModel(formDef = XFormsXmlSerializer.deserializeFormDef(formXml))
  private val framed = mutableListOf<Pair<LngLatBounds, Double>>()
  private val host =
    WebMapDrawingHost(controller = { controller }, onFrame = { b, zoom -> framed += b to zoom })

  @Test
  fun clicks_areIgnoredWhileNothingIsBeingDrawn() {
    host.addVertex(LatLng(-1.0, 36.0))
    assertFalse(host.undoDrawingStep())
    host.cancelDrawing()

    assertFalse(host.isDrawing)
    assertNull(host.draftGeometry)
    assertTrue(formGeometryOverlays(controller).isEmpty())
  }

  @Test
  fun aPoint_isPlacedByItsFirstClick_whichStopsTheDrawing() {
    host.startDrawing(point, MapDrawingKind.POINT)
    assertTrue(host.isDrawing)
    assertEquals(MapDrawingKind.POINT, host.activeDrawingKind)

    host.addVertex(LatLng(-1.29, 36.82))

    assertFalse(host.isDrawing)
    val overlay = formGeometryOverlays(controller).single()
    assertEquals(point, overlay.path)
    assertEquals("Plot Center", overlay.title)
    assertEquals(listOf(LatLng(-1.29, 36.82)), overlay.vertices)
  }

  private val a = LatLng(-1.0, 36.0)
  private val b = LatLng(-1.0, 36.1)
  private val c = LatLng(-1.1, 36.1)

  private fun polygonVertices() =
    mapDrawingVertices(controller.formState.fieldStates.getValue(polygon), MapDrawingKind.POLYGON)

  /** Draws the triangle a-b-c and closes it by clicking `a` again. */
  private fun drawClosedTriangle() {
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    listOf(a, b, c, a).forEach(host::addVertex)
  }

  @Test
  fun aPolygon_collectsVerticesUntilDone_andItsDraftIsLeftOutOfTheOverlays() {
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    host.addVertex(a)
    host.addVertex(b)
    host.addVertex(c)
    controller.undoMapDrawingVertex(polygon, MapDrawingKind.POLYGON)

    assertTrue(host.isDrawing)
    assertEquals(MapDrawingKind.POLYGON, host.draftGeometry?.kind)
    assertEquals(listOf(a, b), host.draftGeometry?.vertices)
    assertTrue(formGeometryOverlays(controller, excludePath = host.activeDrawingPath).isEmpty())

    host.addVertex(c)
    host.addVertex(a)
    host.stopDrawing()

    assertNull(host.draftGeometry)
    val overlay = formGeometryOverlays(controller).single()
    assertEquals(polygon, overlay.path)
    assertEquals(listOf(a, b, c), overlay.vertices)
  }

  @Test
  fun aPolygon_isNotCompleteUntilItsRingIsClosedOnTheFirstVertex() {
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    host.addVertex(a)
    host.addVertex(b)
    // Too few vertices to close: clicking the first one does nothing.
    host.addVertex(a)
    assertEquals(listOf(a, b), host.draftGeometry?.vertices)
    assertFalse(host.isRingClosed)

    host.addVertex(c)
    // Three vertices are enough for a polygon, but its ring is still open.
    assertFalse(host.isRingClosed)
    assertFalse(host.canFinishDrawing(MapDrawingKind.POLYGON, polygonVertices()))
    assertEquals(false, host.draftGeometry?.isComplete)
    assertEquals(true, host.draftGeometry?.canCloseRing)

    // Clicking the first vertex again closes the ring without adding a vertex.
    host.addVertex(a)
    assertTrue(host.isRingClosed)
    assertTrue(host.canFinishDrawing(MapDrawingKind.POLYGON, polygonVertices()))
    assertEquals(listOf(a, b, c), host.draftGeometry?.vertices)
    assertEquals(true, host.draftGeometry?.isRingClosed)
    assertEquals(true, host.draftGeometry?.isComplete)
  }

  @Test
  fun aClosedPolygon_takesNoMoreVertices_untilItsClosingIsUndone() {
    drawClosedTriangle()

    host.addVertex(LatLng(-1.2, 36.2))
    assertEquals(listOf(a, b, c), host.draftGeometry?.vertices)
    assertTrue(host.isRingClosed)

    // Undo reopens the ring first and leaves the vertices alone; only then does it remove one.
    assertTrue(host.undoDrawingStep())
    assertFalse(host.isRingClosed)
    assertEquals(listOf(a, b, c), host.draftGeometry?.vertices)
    assertFalse(host.undoDrawingStep())
    controller.undoMapDrawingVertex(polygon, MapDrawingKind.POLYGON)
    assertEquals(listOf(a, b), host.draftGeometry?.vertices)
  }

  @Test
  fun changingAClosedPolygonsVertices_reopensIt() {
    drawClosedTriangle()

    // Clear in the question card writes to the form directly.
    controller.setMapDrawingVertices(polygon, MapDrawingKind.POLYGON, emptyList())
    assertFalse(host.isRingClosed)
    assertFalse(host.canFinishDrawing(MapDrawingKind.POLYGON, polygonVertices()))

    listOf(a, b, c).forEach(host::addVertex)
    assertFalse(host.isRingClosed)
    assertEquals(listOf(a, b, c), host.draftGeometry?.vertices)
  }

  @Test
  fun stopDrawing_keepsAClosedPolygon_andDropsOneLeftOpen() {
    drawClosedTriangle()
    host.stopDrawing()
    assertFalse(host.isDrawing)
    assertEquals(listOf(a, b, c), formGeometryOverlays(controller).single().vertices)

    // Redrawing takes the answer up as an open outline; adding to it and stopping without closing
    // the ring puts the closed triangle back.
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    assertFalse(host.isRingClosed)
    host.addVertex(LatLng(-1.2, 36.0))
    assertEquals(4, host.draftGeometry?.vertices?.size)
    host.stopDrawing()
    assertFalse(host.isDrawing)
    assertEquals(listOf(a, b, c), formGeometryOverlays(controller).single().vertices)

    // A first polygon left open leaves the question unanswered.
    controller.setMapDrawingVertices(polygon, MapDrawingKind.POLYGON, emptyList())
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    listOf(a, b, c).forEach(host::addVertex)
    host.stopDrawing()
    assertTrue(formGeometryOverlays(controller).isEmpty())
  }

  @Test
  fun linesAndPoints_needNoClosing() {
    val p = GeoPoint(latitude = -1.0, longitude = 36.0)
    val q = GeoPoint(latitude = -1.0, longitude = 36.1)

    assertFalse(host.canFinishDrawing(MapDrawingKind.LINE, listOf(p)))
    assertTrue(host.canFinishDrawing(MapDrawingKind.LINE, listOf(p, q)))
    assertTrue(host.canFinishDrawing(MapDrawingKind.POINT, listOf(p)))
    assertFalse(host.isRingClosed)
    assertFalse(host.undoDrawingStep())
  }

  @Test
  fun cancelDrawing_putsBackTheAnswerFromBeforeTheDrawingStarted() {
    drawClosedTriangle()
    host.stopDrawing()

    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    host.addVertex(LatLng(-2.0, 37.0))
    host.cancelDrawing()

    assertFalse(host.isDrawing)
    assertEquals(listOf(a, b, c), formGeometryOverlays(controller).single().vertices)
  }

  @Test
  fun snappedToFirstDraftVertex_snapsOnlyAClickOnTheFirstVertex() {
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    listOf(a, b, c).forEach(host::addVertex)
    val draft = host.draftGeometry
    val near = LatLng(-1.00001, 36.00001)

    assertEquals(a, snappedToFirstDraftVertex(draft, near, draftVertexIndex = 0))
    assertEquals(near, snappedToFirstDraftVertex(draft, near, draftVertexIndex = 1))
    assertEquals(near, snappedToFirstDraftVertex(draft, near, draftVertexIndex = null))
    assertEquals(near, snappedToFirstDraftVertex(null, near, draftVertexIndex = 0))

    // The snapped click is what closes the ring.
    host.addVertex(snappedToFirstDraftVertex(draft, near, draftVertexIndex = 0))
    assertTrue(host.isRingClosed)
  }

  @Test
  fun frameGeometry_framesDrawnAnswersOnly_withTheirKindsZoomLimit() {
    host.frameGeometry(polygon, MapDrawingKind.POLYGON)
    assertTrue(framed.isEmpty())

    host.startDrawing(point, MapDrawingKind.POINT)
    host.addVertex(LatLng(-1.29, 36.82))
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    host.addVertex(LatLng(-1.0, 36.0))
    host.addVertex(LatLng(-1.2, 36.3))
    host.frameGeometry(point, MapDrawingKind.POINT)
    host.frameGeometry(polygon, MapDrawingKind.POLYGON)

    assertEquals(listOf(16.0, 17.0), framed.map { it.second })
    assertEquals(
      LngLatBounds.of(listOf(LatLng(-1.0, 36.0), LatLng(-1.2, 36.3))),
      framed.last().first,
    )
    assertTrue(host.canFrameGeometry)
  }

  @Test
  fun anUnfinishedDrawing_holdsBackSubmitting_untilItIsFinishedOrCancelled() {
    fun unfinished() = unfinishedMapDrawing(host, controller.formState.fieldStates)
    assertTrue(host.blocksSubmitWhileUnfinished)
    assertFalse(host.isDrawingUnfinished)
    assertNull(unfinished())

    // An open polygon holds back submitting and stays as drawn.
    host.startDrawing(polygon, MapDrawingKind.POLYGON)
    assertTrue(host.isDrawingUnfinished, "nothing drawn yet")
    listOf(a, b, c).forEach(host::addVertex)
    assertTrue(host.isDrawingUnfinished)
    assertEquals(UnfinishedMapDrawing(polygon, MapDrawingKind.POLYGON), unfinished())
    assertEquals(3, polygonVertices().size)

    // Closing the ring finishes it, before Done is clicked.
    host.addVertex(a)
    assertTrue(host.isDrawing)
    assertFalse(host.isDrawingUnfinished)
    assertNull(unfinished())

    // Reopening it holds back submitting again; cancelling ends that.
    assertTrue(host.undoDrawingStep())
    assertEquals(UnfinishedMapDrawing(polygon, MapDrawingKind.POLYGON), unfinished())
    host.cancelDrawing()
    assertFalse(host.isDrawingUnfinished)
    assertNull(unfinished())
    assertTrue(polygonVertices().isEmpty())

    // A point that is still to be placed.
    host.startDrawing(point, MapDrawingKind.POINT)
    assertEquals(UnfinishedMapDrawing(point, MapDrawingKind.POINT), unfinished())
    host.addVertex(a)
    assertNull(unfinished())
  }

  @Test
  fun withoutAnOpenForm_drawingWritesNothing() {
    val closed = WebMapDrawingHost(controller = { null })

    closed.startDrawing(polygon, MapDrawingKind.POLYGON)
    closed.addVertex(LatLng(-1.0, 36.0))
    closed.frameGeometry(polygon, MapDrawingKind.POLYGON)

    assertTrue(closed.isDrawing)
    assertNull(closed.draftGeometry)
    assertNull(formGeometryBounds(emptyList()))
  }

  @Test
  fun formGeometryBounds_coverAllVertices_andAreNullWhenEmpty() {
    assertNull(formGeometryBounds(emptyList()))
    val bounds =
      assertNotNull(
        formGeometryBounds(
          listOf(
            GeoPoint(latitude = 1.0, longitude = 10.0),
            GeoPoint(latitude = -2.0, longitude = 12.0),
            GeoPoint(latitude = 0.5, longitude = 8.0),
          )
        )
      )
    assertEquals(LngLatBounds(west = 8.0, south = -2.0, east = 12.0, north = 1.0), bounds)
    assertEquals(16.0, MapDrawingKind.POINT.maxFramingZoom)
    assertEquals(17.0, MapDrawingKind.LINE.maxFramingZoom)
    assertEquals(17.0, MapDrawingKind.POLYGON.maxFramingZoom)
  }
}
