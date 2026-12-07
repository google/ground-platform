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
package org.openforis.collectone.app.ui.datacollection

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import openforis.collectone.v1.forms.GeoPoint
import org.openforis.collectone.app.ui.map.DraftGeometry
import org.openforis.collectone.app.ui.map.FormGeometryOverlay
import org.openforis.collectone.core.forms.ui.CompactMapDrawingHost
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.MapDrawingKind
import org.openforis.collectone.core.forms.ui.addMapDrawingVertex
import org.openforis.collectone.core.forms.ui.closesMapDrawingRing
import org.openforis.collectone.core.forms.ui.distinctMapDrawingVertexCount
import org.openforis.collectone.core.forms.ui.isMapDrawingComplete
import org.openforis.collectone.core.forms.ui.mapDrawingKindOf
import org.openforis.collectone.core.forms.ui.mapDrawingVertices
import org.openforis.collectone.core.forms.ui.setMapDrawingVertices
import org.openforis.collectone.core.forms.ui.undoMapDrawingVertex
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.LngLatBounds

/**
 * A request to bring the question at [path] into view in the web form panel; [token] increases with
 * every request so the same question can be requested twice in a row.
 */
data class FormFocusRequest(val path: String, val token: Long)

/**
 * A request to frame [bounds] in the web dashboard's main map, zooming in no further than
 * [maxZoom]; [token] increases with every request so the same bounds can be requested twice.
 */
data class MapFramingRequest(val bounds: LngLatBounds, val maxZoom: Double, val token: Long)

/**
 * The geometry answers held by [controller]'s form, in field order: every `geopoint` / `geotrace` /
 * `geoshape` field with at least one vertex, except [excludePath] (the question being drawn, which
 * the draft overlay shows instead).
 */
fun formGeometryOverlays(
  controller: FormRunnerViewModel,
  excludePath: String? = null,
): List<FormGeometryOverlay> =
  controller.formState.fieldStates.mapNotNull { (path, fieldState) ->
    if (path == excludePath) return@mapNotNull null
    val kind = mapDrawingKindOf(fieldState.dataType) ?: return@mapNotNull null
    val vertices = mapDrawingVertices(fieldState, kind)
    if (vertices.isEmpty()) return@mapNotNull null
    FormGeometryOverlay(
      path = path,
      title = controller.questionTitleOrNull(path).orEmpty(),
      kind = kind,
      vertices = vertices.map { LatLng(it.latitude, it.longitude) },
    )
  }

/**
 * How far in the map may zoom when framing a form geometry of this kind: a point has no extent and
 * a small line or polygon shouldn't fill the screen (matches the entity framing zooms).
 */
val MapDrawingKind.maxFramingZoom: Double
  get() =
    when (this) {
      MapDrawingKind.POINT -> 16.0
      MapDrawingKind.LINE,
      MapDrawingKind.POLYGON -> 17.0
    }

/** The bounds of a geometry answer's [vertices], or `null` when nothing has been drawn. */
fun formGeometryBounds(vertices: List<GeoPoint>): LngLatBounds? =
  if (vertices.isEmpty()) null
  else LngLatBounds.of(vertices.map { LatLng(it.latitude, it.longitude) })

/**
 * The web dashboard's "draw on the map" host ([CompactMapDrawingHost]) for the compact form
 * runner's geometry questions: a browser has no field GPS, so every `geopoint`, `geotrace`, and
 * `geoshape` question is answered by clicking the dashboard's main map.
 *
 * While [activeDrawingPath] is set, the main map routes its clicks to [addVertex], which writes the
 * vertex into the question through [controller]; a point is finished by its first click, lines and
 * polygons keep collecting vertices until the collector clicks **Done** ([stopDrawing]). A polygon
 * must be closed first, by clicking its first vertex again once it has 3 ([isRingClosed]); one left
 * open is never kept as the answer, and the form isn't submitted while a drawing is unfinished
 * ([isDrawingUnfinished]). The in-progress geometry is read back from the form as [draftGeometry]
 * for the map overlay. **Zoom to fit** ([frameGeometry]) asks the main map to frame a question's
 * geometry through [onFrame].
 *
 * Like [FormRunnerViewModel], this is UI infrastructure from `shared/ui` held in the data
 * collection UI state: its drawing fields are Compose snapshot state so the shared runner's cards
 * and the map overlay recompose as drawing starts, stops, and a ring closes. The vertices
 * themselves live in the form, whose changes the map follows through the form runner's state (see
 * `observeOpenFormAnswers`). `DataCollectionViewModel` owns one instance for the open form.
 */
class WebMapDrawingHost(
  private val controller: () -> FormRunnerViewModel?,
  private val onFrame: (bounds: LngLatBounds, maxZoom: Double) -> Unit = { _, _ -> },
) : CompactMapDrawingHost {

  override var activeDrawingPath by mutableStateOf<String?>(null)
    private set

  /** Geometry kind of the question at [activeDrawingPath], or `null` when not drawing. */
  var activeDrawingKind by mutableStateOf<MapDrawingKind?>(null)
    private set

  /** True while map clicks are being turned into vertices. */
  val isDrawing: Boolean
    get() = activeDrawingPath != null

  /** The question's vertices when drawing started, restored by [cancelDrawing]. */
  private var verticesAtStart: List<GeoPoint> = emptyList()

  /**
   * The polygon's vertices at the moment its ring was closed. The ring only counts as closed while
   * the question still holds exactly these, so clearing or changing them reopens it.
   */
  private var closedRing by mutableStateOf<List<GeoPoint>?>(null)

  /** The vertices the form holds for the question being drawn; empty when not drawing. */
  private fun activeVertices(): List<GeoPoint> {
    val path = activeDrawingPath ?: return emptyList()
    val kind = activeDrawingKind ?: return emptyList()
    return controller()
      ?.formState
      ?.fieldStates
      ?.get(path)
      ?.let { mapDrawingVertices(it, kind) }
      .orEmpty()
  }

  /** True once the polygon being drawn has been closed back on its first vertex. */
  val isRingClosed: Boolean
    get() = activeDrawingKind == MapDrawingKind.POLYGON && isClosedRing(activeVertices())

  private fun isClosedRing(vertices: List<GeoPoint>): Boolean =
    vertices.isNotEmpty() && closedRing == vertices

  /** A polygon is finished once its ring is closed; a line or point once it has enough vertices. */
  override fun canFinishDrawing(kind: MapDrawingKind, vertices: List<GeoPoint>): Boolean =
    isMapDrawingComplete(
      kind,
      distinctMapDrawingVertexCount(vertices),
      isRingClosed = isClosedRing(vertices),
    )

  /**
   * [stopDrawing] drops a polygon left open, so submitting waits for the collector to finish or
   * cancel a drawing instead of ending it.
   */
  override val blocksSubmitWhileUnfinished: Boolean
    get() = true

  /**
   * True while a drawing is going on that isn't a finished shape yet ([canFinishDrawing]): an open
   * polygon, or too few distinct vertices. The form isn't submitted in this state.
   */
  val isDrawingUnfinished: Boolean
    get() {
      val kind = activeDrawingKind ?: return false
      return isDrawing && !canFinishDrawing(kind, activeVertices())
    }

  /**
   * Starts drawing the question at [path]. An answer it already holds is taken up where it was left
   * and, for a polygon, as an open outline that has to be closed again.
   */
  override fun startDrawing(path: String, kind: MapDrawingKind) {
    closedRing = null
    verticesAtStart =
      controller()
        ?.formState
        ?.fieldStates
        ?.get(path)
        ?.let { mapDrawingVertices(it, kind) }
        .orEmpty()
    activeDrawingPath = path
    activeDrawingKind = kind
  }

  /**
   * Stops drawing and keeps what was drawn, except a polygon whose ring wasn't closed: that one
   * isn't a shape yet, so the question gets back what it held before [startDrawing]. This is the
   * only way out of drawing besides [cancelDrawing], so an open polygon is never left as the
   * answer, whether the collector clicks **Done** or closes the form. Submitting doesn't get here
   * with an unfinished drawing: the form runner holds it back ([blocksSubmitWhileUnfinished]).
   */
  override fun stopDrawing() {
    val path = activeDrawingPath
    if (path != null && activeDrawingKind == MapDrawingKind.POLYGON) {
      val vertices = activeVertices()
      if (vertices != verticesAtStart && !canFinishDrawing(MapDrawingKind.POLYGON, vertices)) {
        controller()?.setMapDrawingVertices(path, MapDrawingKind.POLYGON, verticesAtStart)
      }
    }
    closedRing = null
    activeDrawingPath = null
    activeDrawingKind = null
    verticesAtStart = emptyList()
  }

  /** Stops drawing and puts back whatever the question held before [startDrawing]. */
  override fun cancelDrawing() {
    val path = activeDrawingPath ?: return
    val kind = activeDrawingKind ?: return
    controller()?.setMapDrawingVertices(path, kind, verticesAtStart)
    stopDrawing()
  }

  override val canFrameGeometry: Boolean
    get() = true

  /** Frames the question's geometry in the main map; nothing happens for an empty answer. */
  override fun frameGeometry(path: String, kind: MapDrawingKind) {
    val fieldState = controller()?.formState?.fieldStates?.get(path) ?: return
    val bounds = formGeometryBounds(mapDrawingVertices(fieldState, kind)) ?: return
    onFrame(bounds, kind.maxFramingZoom)
  }

  /**
   * Adds a map click at [latLng] to the question being drawn. Ignored when nothing is being drawn
   * or no form is open. Placing a [MapDrawingKind.POINT] finishes the drawing, so one click is
   * enough.
   *
   * A click exactly on a polygon's first vertex (the map snaps a click on that vertex to it) closes
   * the ring once there are 3 distinct vertices, and does nothing before that. A closed polygon
   * takes no more vertices until its closing is undone ([undoDrawingStep]).
   */
  fun addVertex(latLng: LatLng) {
    val path = activeDrawingPath ?: return
    val kind = activeDrawingKind ?: return
    val controller = controller() ?: return
    if (kind == MapDrawingKind.POLYGON) {
      val vertices = activeVertices()
      if (isClosedRing(vertices)) return
      // The vertices changed since the ring was closed (cleared or undone in the question card),
      // so that closing no longer stands, even if the same vertices are drawn again.
      closedRing = null
      if (closesMapDrawingRing(kind, vertices, latLng.latitude, latLng.longitude)) {
        closedRing = vertices
        return
      }
      val first = vertices.firstOrNull()
      if (first?.latitude == latLng.latitude && first.longitude == latLng.longitude) return
    }
    controller.addMapDrawingVertex(path, kind, latLng.latitude, latLng.longitude)
    if (kind == MapDrawingKind.POINT) stopDrawing()
  }

  /** Reopens a closed polygon, leaving its vertices as they are; `false` when none is closed. */
  override fun undoDrawingStep(): Boolean {
    if (!isRingClosed) return false
    closedRing = null
    return true
  }

  /** Undoes the last drawing step: reopens a closed polygon, or else removes the last vertex. */
  fun undoVertex() {
    val path = activeDrawingPath ?: return
    val kind = activeDrawingKind ?: return
    if (undoDrawingStep()) return
    controller()?.undoMapDrawingVertex(path, kind)
  }

  /** The vertices currently drawn for the active question, or `null` when not drawing. */
  val draftGeometry: DraftGeometry?
    get() {
      val path = activeDrawingPath ?: return null
      val kind = activeDrawingKind ?: return null
      val fieldState = controller()?.formState?.fieldStates?.get(path) ?: return null
      val vertices = mapDrawingVertices(fieldState, kind).map { LatLng(it.latitude, it.longitude) }
      return DraftGeometry(kind, vertices, isRingClosed = isRingClosed)
    }
}
