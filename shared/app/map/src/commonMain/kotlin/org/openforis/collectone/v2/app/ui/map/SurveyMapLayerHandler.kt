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
package org.openforis.collectone.v2.app.ui.map

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.BasemapType
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.ImagerySource
import org.openforis.collectone.v2.app.domain.model.LocationLockState
import org.openforis.collectone.v2.app.domain.model.MapLayerItem
import org.openforis.collectone.v2.app.domain.model.OfflineImageryType
import org.openforis.collectone.v2.map.LngLatBounds

/** The basemap, imagery sources, framed areas, and which Map layers show. */
internal class SurveyMapLayerHandler(private val core: SurveyMapState) : SurveyMapLayerActions {
  private val data
    get() = core.data

  private val mutableEvents
    get() = core.mutableEvents

  private val session
    get() = core.session

  private val surveyRepository
    get() = core.surveyRepository

  private val viewModelScope
    get() = core.scope

  // --- Basemap, imagery & layers ---

  override fun updateLayersSheetOpen(open: Boolean) {
    session.update { it.copy(isLayersSheetOpen = open) }
  }

  override fun selectBasemapType(type: BasemapType) {
    session.update { it.copy(selectedBasemapType = type) }
  }

  override fun toggleBasemapType() {
    selectBasemapType(
      if (session.value.selectedBasemapType == BasemapType.SATELLITE) BasemapType.NORMAL
      else BasemapType.SATELLITE
    )
  }

  override fun toggleDownloadedImagery(type: OfflineImageryType) {
    session.update {
      val hidden = it.hiddenDownloadedImagery
      it.copy(hiddenDownloadedImagery = if (type in hidden) hidden - type else hidden + type)
    }
  }

  /**
   * Turns the area selection mode on or off: while on, the map outlines every saved area and the
   * layers sheet closes.
   */
  fun setOfflineAreaSelectionActive(active: Boolean) {
    session.update {
      it.copy(
        isSelectingOfflineArea = active,
        isLayersSheetOpen = if (active) false else it.isLayersSheetOpen,
      )
    }
  }

  /** Asks the map to frame [bounds] (e.g. a saved area shown from Offline maps). */
  fun frameBounds(bounds: LngLatBounds) {
    session.update {
      it.copy(
        framedBounds = bounds,
        framingEpoch = it.framingEpoch + 1,
        isCameraFollowingUser = false,
        locationLockState = LocationLockState.PANNED,
      )
    }
  }

  override fun clearFramedBounds() {
    session.update { it.copy(framedBounds = null) }
  }

  /**
   * Shows [overlay] (an XYZ tile source, e.g. a historical scene from the web dashboard's time
   * series) above every other imagery layer, replacing the previous one; `null` removes it.
   */
  fun showPinnedScene(overlay: ImagerySource?) {
    session.update { it.copy(pinnedSceneOverlay = overlay) }
  }

  override fun toggleImagerySource(sourceId: String) {
    session.update {
      val ids = it.enabledImagerySourceIds
      it.copy(enabledImagerySourceIds = if (sourceId in ids) ids - sourceId else ids + sourceId)
    }
  }

  override fun toggleLayerVisibility(layerId: String) {
    val current = data.value
    val layers = current.mapLayers
    val layer = layers.firstOrNull { it.id == layerId } ?: return
    val nextVisible = !layer.isVisible
    val selectedEntity =
      session.value.selectedEntityId?.let { id ->
        current.entities.firstOrNull { it.id == id && it.layerId in current.visibleLayerIds }
      }
    if (!nextVisible && selectedEntity?.layerId == layerId) {
      session.update { it.copy(selectedEntityId = null, isEntityBottomSheetExpanded = false) }
      mutableEvents.tryEmit(SurveyMapEvent.SelectionCleared)
    }
    storeMapLayers(layers.map { if (it.id == layerId) it.copy(isVisible = nextVisible) else it })
  }

  /**
   * Writes the active survey's [layers] to the local data store; [uiState] picks the change up from
   * the store, so layer visibility has a single source of truth.
   */
  private fun storeMapLayers(layers: List<MapLayerItem>) {
    viewModelScope.launch { surveyRepository.setMapLayers(layers) }
  }

  /** Makes the layer of map feature [entity] visible, so a navigation target is on the map. */
  fun showLayerOf(entity: GeospatialEntityItem?) {
    storeMapLayers(
      data.value.mapLayers.map { layer ->
        if (entity != null && layer.id == entity.layerId) layer.copy(isVisible = true) else layer
      }
    )
  }
}
