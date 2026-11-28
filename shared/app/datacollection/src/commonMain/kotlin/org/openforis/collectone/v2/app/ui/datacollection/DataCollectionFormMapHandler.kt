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
package org.openforis.collectone.v2.app.ui.datacollection

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.map.LatLng as MapLatLng
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * How the form being filled in and the map work together: drawing geometry, framing, and focusing
 * questions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DataCollectionFormMapHandler(private val core: DataCollectionState) :
  FormMapInteraction {
  private var focusToken
    get() = core.focusToken
    set(value) {
      core.focusToken = value
    }

  private fun frameWebMap(bounds: LngLatBounds, maxZoom: Double) = core.frameWebMap(bounds, maxZoom)

  private val session
    get() = core.session

  private val webMapDrawing
    get() = core.webMapDrawing

  // --- Web dashboard: draw on map, framing, focus ---

  override fun addWebMapDrawingVertex(latLng: MapLatLng) = webMapDrawing.addVertex(latLng)

  override fun focusWebFormQuestion(path: String) {
    focusToken += 1
    session.update { it.copy(webFormFocusRequest = FormFocusRequest(path, focusToken)) }
  }

  override fun consumeWebFormFocusRequest() {
    session.update { it.copy(webFormFocusRequest = null) }
  }

  override fun requestWebMapFraming(bounds: LngLatBounds, maxZoom: Double) =
    frameWebMap(bounds, maxZoom)
}
