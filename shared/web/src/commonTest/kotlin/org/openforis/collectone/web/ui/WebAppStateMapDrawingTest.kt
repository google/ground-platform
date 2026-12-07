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
package org.openforis.collectone.web.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import openforis.collectone.v1.forms.GeoPoint
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.ui.map.SurveyMap
import org.openforis.collectone.app.ui.map.SurveyMapIds
import org.openforis.collectone.app.ui.map.SurveyMarker
import org.openforis.collectone.app.ui.map.content.SurveyMapContent
import org.openforis.collectone.app.ui.map.mainSurveyMap
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.forms.ui.MapDrawingKind
import org.openforis.collectone.core.forms.ui.WorkbenchExampleForm
import org.openforis.collectone.core.forms.ui.mapDrawingVertices
import org.openforis.collectone.core.forms.ui.setMapDrawingVertices
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.MapFeature

/** Drawing a form's geometry answers on the web dashboard's main map. */
class WebAppStateMapDrawingTest {
  /** A web app whose forms launch with the all-field-types example XForms. */
  private fun webAppWithWorkbenchForms(): WebAppState =
    WebAppState(dataHolder = sampleDataHolder()).also { web ->
      web.viewModels.dataCollection.updateCustomFormDef(
        XFormsXmlSerializer.deserializeFormDef(WorkbenchExampleForm.ALL_FIELD_TYPES.xformsXml),
        isPreset = true,
      )
    }

  private fun SurveyMap.overlayIds() =
    content.sources.first { it.id == SurveyMapContent.OVERLAY_SOURCE }.features.map { it.id }

  @Test
  fun webMapDrawing_pointIsPlacedByOneClick_andDrawingStopsWithTheForm() {
    val state = webAppWithWorkbenchForms()
    val host = state.viewModels.dataCollection.webMapDrawing
    assertFalse(host.isDrawing)

    // Clicks do nothing until a question asks to be drawn.
    state.viewModels.dataCollection.addWebMapDrawingVertex(LatLng(-1.29, 36.82))
    assertNull(state.viewModels.dataCollection.uiState.value.webMapDraftGeometry)

    state.viewModels.dataCollection.launchFormForEntity(
      entityId = "0000000a-56d7-5c1d-9457-7457267120a3",
      formId = "form-shade-canopy-audit",
    )
    val controller =
      assertNotNull(
        state.viewModels.dataCollection.uiState.value.openForm.activeFormRunnerViewModel
      )
    val path = "/data/plot_center_gps"
    assertTrue(controller.formState.fieldStates.containsKey(path))

    host.startDrawing(path, MapDrawingKind.POINT)
    assertTrue(host.isDrawing)
    assertEquals(path, host.activeDrawingPath)
    assertEquals(MapDrawingKind.POINT, host.activeDrawingKind)
    assertEquals(
      MapDrawingKind.POINT,
      state.viewModels.dataCollection.uiState.value.webMapDraftGeometry?.kind,
    )

    state.viewModels.dataCollection.addWebMapDrawingVertex(LatLng(-1.29, 36.82))
    val placed =
      mapDrawingVertices(controller.formState.fieldStates.getValue(path), MapDrawingKind.POINT)
    assertEquals(1, placed.size)
    assertEquals(-1.29, placed.single().latitude)
    assertEquals(36.82, placed.single().longitude)
    // One click places a point and ends the drawing.
    assertFalse(host.isDrawing)
    assertNull(state.viewModels.dataCollection.uiState.value.webMapDraftGeometry)

    // Closing the form while a line is being drawn cancels the drawing.
    host.startDrawing("/data/riparian_transect", MapDrawingKind.LINE)
    assertTrue(host.isDrawing)
    state.viewModels.dataCollection.closeActiveFormRunner()
    assertFalse(host.isDrawing)
    assertNull(state.viewModels.dataCollection.uiState.value.webMapDraftGeometry)
  }

  @Test
  fun webMapDrawing_anUnfinishedDrawing_keepsTheSubmissionFromBeingRecorded() {
    val drawing = PolygonDrawing()
    val dataCollection = drawing.dataCollection
    val corners = listOf(LatLng(-1.29, 36.82), LatLng(-1.29, 36.83), LatLng(-1.30, 36.83))
    corners.forEach(dataCollection::addWebMapDrawingVertex)
    assertTrue(drawing.host.isDrawingUnfinished)

    dataCollection.completeActiveFormSubmission(drawing.controller.formState.recordInstance)

    val heldBack = dataCollection.uiState.value
    assertTrue(heldBack.isDataCollectionFormOpen)
    assertFalse(heldBack.openForm.isSubmissionConfirmationShown)
    assertTrue(drawing.host.isDrawing)
    assertEquals(
      corners.size,
      mapDrawingVertices(
          drawing.controller.formState.fieldStates.getValue(drawing.path),
          MapDrawingKind.POLYGON,
        )
        .size,
    )

    // Once the ring is closed the drawing is finished and the submission is recorded.
    dataCollection.addWebMapDrawingVertex(corners.first())
    assertFalse(drawing.host.isDrawingUnfinished)
    dataCollection.completeActiveFormSubmission(drawing.controller.formState.recordInstance)

    val recorded = dataCollection.uiState.value
    assertTrue(
      recorded.openForm.isSubmissionConfirmationShown || !recorded.isDataCollectionFormOpen
    )
  }

  /**
   * The polygon question of an open form, being redrawn from scratch: drawing starts from the
   * stored answer, and Clear in the widget empties it first.
   */
  private inner class PolygonDrawing {
    val state = webAppWithWorkbenchForms()
    val dataCollection = state.viewModels.dataCollection
    val path = "/data/plot_boundary"
    val host = dataCollection.webMapDrawing

    init {
      dataCollection.launchFormForEntity(
        entityId = "0000000a-56d7-5c1d-9457-7457267120a3",
        formId = "form-shade-canopy-audit",
      )
    }

    val controller = assertNotNull(dataCollection.uiState.value.openForm.activeFormRunnerViewModel)

    /** The answer stored before drawing started. */
    val before = answer()

    init {
      restart()
    }

    fun restart() {
      host.startDrawing(path, MapDrawingKind.POLYGON)
      controller.setMapDrawingVertices(path, MapDrawingKind.POLYGON, emptyList())
    }

    fun answer() =
      mapDrawingVertices(controller.formState.fieldStates.getValue(path), MapDrawingKind.POLYGON)

    fun draft() = dataCollection.uiState.value.webMapDraftGeometry

    fun click(latitude: Double, longitude: Double) =
      dataCollection.addWebMapDrawingVertex(LatLng(latitude, longitude))

    fun overlayIds() = state.viewModels.mainSurveyMap(showNavigation = false).overlayIds()
  }

  private fun kindOf(features: List<MapFeature>, id: String) =
    features.first { it.id == id }.properties[SurveyMapContent.PROP_KIND]

  @Test
  fun webMapDrawing_polygonCollectsVertices_asAnOpenOutlineUntilTheRingIsClosed() {
    val drawing = PolygonDrawing()
    assertEquals(0, drawing.draft()?.vertices?.size)

    drawing.click(0.0, 0.0)
    drawing.click(0.0, 1.0)
    assertTrue(drawing.host.isDrawing)
    val twoVertices = assertNotNull(drawing.draft())
    assertEquals(2, twoVertices.vertices.size)
    assertFalse(twoVertices.isComplete)
    // Two vertices draw as a line, not a polygon.
    assertTrue(SurveyMapContent.DRAFT_SHAPE_ID in drawing.overlayIds())
    assertEquals(
      SurveyMapContent.KIND_DRAFT_LINE,
      kindOf(SurveyMapContent.draftFeatures(twoVertices), SurveyMapContent.DRAFT_SHAPE_ID),
    )

    drawing.click(1.0, 1.0)
    val threeVertices = assertNotNull(drawing.draft())
    // Three vertices are still an open outline: the ring has to be closed on the first vertex,
    // which is marked as the one to click.
    assertFalse(threeVertices.isComplete)
    assertTrue(threeVertices.canCloseRing)
    val openDraft = SurveyMapContent.draftFeatures(threeVertices)
    assertEquals(
      SurveyMapContent.KIND_DRAFT_LINE,
      kindOf(openDraft, SurveyMapContent.DRAFT_SHAPE_ID),
    )
    assertEquals(
      SurveyMapContent.KIND_DRAFT_CLOSING_VERTEX,
      kindOf(openDraft, SurveyMapContent.draftVertexId(0)),
    )
  }

  @Test
  fun webMapDrawing_clickingTheFirstVertexClosesThePolygon_andUndoReopensIt() {
    val drawing = PolygonDrawing()
    drawing.click(0.0, 0.0)
    drawing.click(0.0, 1.0)
    drawing.click(1.0, 1.0)

    // Clicking the first vertex again closes the ring without adding a vertex.
    drawing.click(0.0, 0.0)
    val closed = assertNotNull(drawing.draft())
    assertEquals(3, closed.vertices.size)
    assertTrue(closed.isRingClosed)
    assertTrue(closed.isComplete)
    val draft = SurveyMapContent.draftFeatures(closed)
    assertEquals(
      SurveyMapContent.KIND_DRAFT_POLYGON,
      kindOf(draft, SurveyMapContent.DRAFT_SHAPE_ID),
    )
    assertEquals(
      3,
      draft.count {
        it.properties[SurveyMapContent.PROP_KIND] == SurveyMapContent.KIND_DRAFT_VERTEX
      },
    )
    assertTrue(SurveyMapContent.draftVertexId(2) in drawing.overlayIds())

    // Undo first reopens the ring, then removes the last vertex.
    drawing.host.undoVertex()
    assertEquals(false, drawing.draft()?.isRingClosed)
    assertEquals(3, drawing.draft()?.vertices?.size)
    drawing.host.undoVertex()
    assertEquals(2, drawing.draft()?.vertices?.size)
  }

  @Test
  fun webMapDrawing_cancelOrStop_keepsOnlyAClosedPolygon() {
    val drawing = PolygonDrawing()
    drawing.click(0.0, 0.0)
    drawing.click(0.0, 1.0)

    // Cancelling puts the question back the way it was before drawing started.
    drawing.host.cancelDrawing()
    assertFalse(drawing.host.isDrawing)
    assertEquals(drawing.before, drawing.answer())

    // Stopping with the polygon still open doesn't keep it: the earlier answer comes back.
    drawing.host.startDrawing(drawing.path, MapDrawingKind.POLYGON)
    drawing.click(5.0, 5.0)
    drawing.host.stopDrawing()
    assertFalse(drawing.host.isDrawing)
    assertEquals(drawing.before, drawing.answer())

    // Done keeps a polygon that was closed.
    drawing.restart()
    listOf(5.0 to 5.0, 5.0 to 6.0, 6.0 to 6.0, 5.0 to 5.0).forEach { (latitude, longitude) ->
      drawing.click(latitude, longitude)
    }
    drawing.host.stopDrawing()
    assertFalse(drawing.host.isDrawing)
    assertEquals(
      listOf(5.0 to 5.0, 5.0 to 6.0, 6.0 to 6.0),
      drawing.answer().map { it.latitude to it.longitude },
    )
  }

  @Test
  fun webFormGeometries_followTheOpenForm_andSkipTheOneBeingDrawn() {
    val state = webAppWithWorkbenchForms()
    assertTrue(state.viewModels.dataCollection.uiState.value.webFormGeometries.isEmpty())

    // Launching a new form starts with empty geometry answers until populated.
    state.viewModels.dataCollection.launchFormForEntity(
      entityId = "0000000a-56d7-5c1d-9457-7457267120a3",
      formId = "form-shade-canopy-audit",
    )
    val controller =
      assertNotNull(
        state.viewModels.dataCollection.uiState.value.openForm.activeFormRunnerViewModel
      )
    assertTrue(state.viewModels.dataCollection.uiState.value.webFormGeometries.isEmpty())

    // Populate a point, a line, and a polygon.
    populateSampleFormGeometries(controller)

    val byPath =
      state.viewModels.dataCollection.uiState.value.webFormGeometries.associateBy { it.path }
    val point = assertNotNull(byPath["/data/plot_center_gps"])
    val line = assertNotNull(byPath["/data/riparian_transect"])
    val polygon = assertNotNull(byPath["/data/plot_boundary"])
    assertEquals(MapDrawingKind.POINT, point.kind)
    assertEquals(MapDrawingKind.LINE, line.kind)
    assertEquals(MapDrawingKind.POLYGON, polygon.kind)
    assertEquals(1, point.vertices.size)
    assertEquals(LatLng(-1.292066, 36.821946), point.vertices.single())
    assertEquals(2, line.vertices.size)
    assertTrue(polygon.vertices.size >= 3)
    assertEquals(controller.questionTitleOrNull("/data/plot_boundary"), polygon.title)
    assertTrue(polygon.title.isNotBlank())

    // Only geometry fields with a value are listed.
    controller.setMapDrawingVertices("/data/riparian_transect", MapDrawingKind.LINE, emptyList())
    assertEquals(
      setOf("/data/plot_center_gps", "/data/plot_boundary"),
      state.viewModels.dataCollection.uiState.value.webFormGeometries.map { it.path }.toSet(),
    )

    // The question being drawn is left to the draft overlay, and comes back after Done.
    state.viewModels.dataCollection.webMapDrawing.startDrawing(
      "/data/plot_boundary",
      MapDrawingKind.POLYGON,
    )
    assertEquals(
      listOf("/data/plot_center_gps"),
      state.viewModels.dataCollection.uiState.value.webFormGeometries.map { it.path },
    )
    state.viewModels.dataCollection.webMapDrawing.stopDrawing()
    assertEquals(
      setOf("/data/plot_center_gps", "/data/plot_boundary"),
      state.viewModels.dataCollection.uiState.value.webFormGeometries.map { it.path }.toSet(),
    )

    assertFormGeometriesOnMainMap(state, polygon.title)

    // Closing the form clears the overlay.
    state.viewModels.dataCollection.closeActiveFormRunner()
    assertTrue(state.viewModels.dataCollection.uiState.value.webFormGeometries.isEmpty())
  }

  private fun populateSampleFormGeometries(
    controller: org.openforis.collectone.core.forms.ui.FormRunnerViewModel
  ) {
    controller.setMapDrawingVertices(
      "/data/plot_center_gps",
      MapDrawingKind.POINT,
      listOf(GeoPoint(latitude = -1.292066, longitude = 36.821946)),
    )
    controller.setMapDrawingVertices(
      "/data/riparian_transect",
      MapDrawingKind.LINE,
      listOf(
        GeoPoint(latitude = -1.2921, longitude = 36.8219),
        GeoPoint(latitude = -1.2924, longitude = 36.8222),
      ),
    )
    controller.setMapDrawingVertices(
      "/data/plot_boundary",
      MapDrawingKind.POLYGON,
      listOf(
        GeoPoint(latitude = -1.2921, longitude = 36.8219),
        GeoPoint(latitude = -1.2925, longitude = 36.8224),
        GeoPoint(latitude = -1.2918, longitude = 36.8228),
      ),
    )
  }

  private fun assertFormGeometriesOnMainMap(state: WebAppState, polygonTitle: String) {
    // The main map shows them as form-geometry features (above entities) with a title label.
    val map = state.viewModels.mainSurveyMap(showNavigation = false)
    val overlay =
      map.content.sources
        .first { it.id == SurveyMapContent.OVERLAY_SOURCE }
        .features
        .associateBy { it.id }
    val pointFeature = assertNotNull(overlay[SurveyMapIds.formGeometry("/data/plot_center_gps")])
    assertEquals(
      SurveyMapContent.KIND_FORM_POINT,
      pointFeature.properties[SurveyMapContent.PROP_KIND],
    )
    val polygonFeature = assertNotNull(overlay[SurveyMapIds.formGeometry("/data/plot_boundary")])
    assertEquals(
      SurveyMapContent.KIND_FORM_POLYGON,
      polygonFeature.properties[SurveyMapContent.PROP_KIND],
    )
    assertNotNull(overlay[SurveyMapIds.formGeometryVertex("/data/plot_boundary", 0)])
    val label = map.markers[SurveyMapIds.formGeometry("/data/plot_boundary")]
    assertEquals(SurveyMarker.FormQuestion(polygonTitle, MapDrawingKind.POLYGON), label)
    val layerIds = map.content.layers.map { it.id }
    assertTrue(layerIds.indexOf("form-geometry-outline") > layerIds.indexOf("entity-pins"))
    assertTrue(layerIds.indexOf("form-geometry-outline") < layerIds.indexOf("draft-outline"))
  }

  @Test
  fun frameGeometry_requestsBoundsContainingEveryVertex_withIncreasingTokens() {
    val state = webAppWithWorkbenchForms()
    val host = state.viewModels.dataCollection.webMapDrawing
    assertTrue(host.canFrameGeometry)
    assertNull(state.viewModels.dataCollection.uiState.value.webMap.webMapFramingRequest)

    // No form open: nothing to frame.
    host.frameGeometry("/data/plot_boundary", MapDrawingKind.POLYGON)
    assertNull(state.viewModels.dataCollection.uiState.value.webMap.webMapFramingRequest)

    state.viewModels.dataCollection.launchFormForEntity(
      entityId = "0000000a-56d7-5c1d-9457-7457267120a3",
      formId = "form-shade-canopy-audit",
    )
    val controller =
      assertNotNull(
        state.viewModels.dataCollection.uiState.value.openForm.activeFormRunnerViewModel
      )
    controller.setMapDrawingVertices(
      "/data/plot_center_gps",
      MapDrawingKind.POINT,
      listOf(GeoPoint(latitude = -1.292066, longitude = 36.821946)),
    )
    controller.setMapDrawingVertices(
      "/data/plot_boundary",
      MapDrawingKind.POLYGON,
      listOf(
        GeoPoint(latitude = -1.2921, longitude = 36.8219),
        GeoPoint(latitude = -1.2925, longitude = 36.8224),
        GeoPoint(latitude = -1.2918, longitude = 36.8228),
      ),
    )
    val polygonVertices =
      mapDrawingVertices(
        controller.formState.fieldStates.getValue("/data/plot_boundary"),
        MapDrawingKind.POLYGON,
      )
    assertTrue(polygonVertices.size >= 3)

    host.frameGeometry("/data/plot_boundary", MapDrawingKind.POLYGON)
    val polygonRequest =
      assertNotNull(state.viewModels.dataCollection.uiState.value.webMap.webMapFramingRequest)
    polygonVertices.forEach { vertex ->
      assertTrue(LatLng(vertex.latitude, vertex.longitude) in polygonRequest.bounds, "$vertex")
    }
    assertEquals(17.0, polygonRequest.maxZoom)
    assertTrue(polygonRequest.bounds.north > polygonRequest.bounds.south)

    // A point frames as zero-size bounds at the point, zoomed in less far.
    host.frameGeometry("/data/plot_center_gps", MapDrawingKind.POINT)
    val pointRequest =
      assertNotNull(state.viewModels.dataCollection.uiState.value.webMap.webMapFramingRequest)
    assertTrue(pointRequest.token > polygonRequest.token)
    assertEquals(LatLng(-1.292066, 36.821946), pointRequest.bounds.center)
    assertEquals(16.0, pointRequest.maxZoom)

    // Framing the same geometry again re-fires with a new token.
    host.frameGeometry("/data/plot_center_gps", MapDrawingKind.POINT)
    val again =
      assertNotNull(state.viewModels.dataCollection.uiState.value.webMap.webMapFramingRequest)
    assertTrue(again.token > pointRequest.token)
    assertEquals(pointRequest.bounds, again.bounds)

    // An empty answer has nothing to frame and leaves the last request alone.
    controller.setMapDrawingVertices("/data/riparian_transect", MapDrawingKind.LINE, emptyList())
    host.frameGeometry("/data/riparian_transect", MapDrawingKind.LINE)
    assertEquals(again, state.viewModels.dataCollection.uiState.value.webMap.webMapFramingRequest)
  }
}
