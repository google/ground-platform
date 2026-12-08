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

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.app.ui.map.DraftGeometry
import org.openforis.collectone.app.ui.map.FormGeometryOverlay
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.LngLatBounds

/**
 * Pure immutable requests between the web dashboard's main map and its open form panel: framing a
 * question's geometry (**Zoom to fit**) and scrolling to a clicked geometry's question.
 */
data class WebFormMapUiState(
  /** Bounds the dashboard's main map should frame next (**Zoom to fit**), or `null`. */
  val framingRequest: MapFramingRequest? = null,
  /** The question the web form panel should scroll to and highlight, or `null`. */
  val focusRequest: FormFocusRequest? = null,
)

/**
 * The web dashboard map's hooks into the open form: drawing vertices on map clicks, focusing a
 * question when its geometry overlay is clicked, and framing a question's geometry.
 */
interface WebFormMapActions {
  /**
   * Adds a main-map click at [latLng] to the geometry question being drawn (no-op when nothing is
   * being drawn). A `geopoint` is placed by its first click, which also stops the drawing.
   */
  fun addDrawingVertex(latLng: LatLng)

  /** Asks the web form panel to bring the question at [path] into view and highlight it. */
  fun focusFormQuestion(path: String)

  /** Clears [WebFormMapUiState.focusRequest] once the form panel has handled it. */
  fun consumeFormFocusRequest()

  /** Asks the main map to centre [bounds] in its visible area, zooming in at most to [maxZoom]. */
  fun requestMapFraming(bounds: LngLatBounds, maxZoom: Double)
}

/**
 * Coordinates the web dashboard's main map with the open form runner: owns [drawingHost] for
 * clicking vertices on the map and publishes one-shot framing and question-focus requests in
 * [uiState]. Automatically stops drawing and drops any pending focus request whenever
 * [activeFormRunner] changes or closes.
 */
class WebDataCollectionMapController(
  private val activeFormRunner: StateFlow<FormRunnerViewModel?>,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : WebFormMapActions, AutoCloseable {
  private val scope = CoroutineScope(SupervisorJob() + dispatcher)
  private val mutableUiState = MutableStateFlow(WebFormMapUiState())

  /** Framing and question-focus requests for the web dashboard's map and form panel. */
  val uiState: StateFlow<WebFormMapUiState> = mutableUiState.asStateFlow()

  private var framingToken: Long = 0L
  private var focusToken: Long = 0L

  /** Draw-on-map host for the open form's geometry questions. */
  val drawingHost =
    WebMapDrawingHost(
      controller = { activeFormRunner.value },
      onFrame = { bounds, maxZoom -> requestMapFraming(bounds, maxZoom) },
    )

  /** True while the dashboard's main map is turning clicks into a geometry answer. */
  val isDrawing: Boolean
    get() = drawingHost.isDrawing

  /** The geometry being drawn on the main map, for its overlay, or `null` when not drawing. */
  val draftGeometry: DraftGeometry?
    get() = drawingHost.draftGeometry

  /**
   * Filters [overlays] (from `OpenFormState.formGeometryOverlays`) to exclude the question
   * currently being drawn, which is shown by the draft overlay instead.
   */
  fun formGeometries(overlays: List<FormGeometryOverlay>): List<FormGeometryOverlay> =
    drawingHost.settledFormGeometries(overlays)

  init {
    var previousRunner = activeFormRunner.value
    scope.launch {
      activeFormRunner.collect { runner ->
        if (runner !== previousRunner) {
          previousRunner = runner
          drawingHost.stopDrawing()
          mutableUiState.update { it.copy(focusRequest = null) }
        }
      }
    }
  }

  override fun addDrawingVertex(latLng: LatLng) = drawingHost.addVertex(latLng)

  override fun focusFormQuestion(path: String) {
    val token = ++focusToken
    mutableUiState.update { it.copy(focusRequest = FormFocusRequest(path, token)) }
  }

  override fun consumeFormFocusRequest() {
    mutableUiState.update { it.copy(focusRequest = null) }
  }

  override fun requestMapFraming(bounds: LngLatBounds, maxZoom: Double) {
    val token = ++framingToken
    mutableUiState.update {
      it.copy(framingRequest = MapFramingRequest(bounds, maxZoom, token))
    }
  }

  /** Stops any active drawing and clears pending requests while keeping tokens monotonic. */
  fun reset() {
    drawingHost.stopDrawing()
    mutableUiState.value = WebFormMapUiState()
  }

  override fun close() = scope.cancel()
}
