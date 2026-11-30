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

import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.labelPositionOr
import org.openforis.collectone.v2.app.ui.map.SurveyMapStore.Companion.ZOOM_STEP
import org.openforis.collectone.v2.map.CameraPosition
import org.openforis.collectone.v2.map.LatLng as MapLatLng

/** Moving and zooming the map. */
internal class SurveyMapCameraHandler(private val core: SurveyMapStore) : SurveyMapCameraActions {
  private val data
    get() = core.data

  private val session
    get() = core.session

  // --- Camera ---

  override fun panMap(deltaNormalizedX: Float, deltaNormalizedY: Float) {
    if (deltaNormalizedX == 0f && deltaNormalizedY == 0f) return
    core.update { it.pannedBy(deltaNormalizedX, deltaNormalizedY) }
  }

  override fun recenterMapOnUser() {
    core.update { it.recentered() }
  }

  override fun recenterMapOnEntity(entity: GeospatialEntityItem, targetScreenY: Float) {
    val (lng, lat) = resolveEntityLngLat(entity)
    val (nx, ny) = data.value.anchor.toNormalized(MapLatLng(lat, lng))
    core.update { it.pannedTo(nx.toFloat(), ny.toFloat(), targetScreenY) }
  }

  override fun recenterMapOnEntity(entityId: String, targetScreenY: Float) {
    val entity = data.value.entities.firstOrNull { it.id == entityId } ?: return
    recenterMapOnEntity(entity, targetScreenY)
  }

  /**
   * The geographic coordinates `(lng, lat)` of [entity]: where its name is drawn
   * ([EntityGeometry.labelPosition]), or its survey's center for a record without geometry.
   */
  fun resolveEntityLngLat(entity: GeospatialEntityItem): Pair<Double, Double> {
    val position = entity.labelPositionOr(data.value.anchor.center)
    return position.longitude to position.latitude
  }

  override fun desiredMapCamera(): CameraPosition = session.value.desiredCamera(data.value.anchor)

  override fun syncMapCamera(camera: CameraPosition) {
    val anchor = data.value.anchor
    core.update { it.syncedTo(camera, anchor) }
  }

  override fun syncMapZoomDelta(zoomDelta: Float) {
    if (zoomDelta.isNaN()) return
    core.update { it.zoomedTo(zoomDelta, SurveyMapSession.SYNC_ZOOM_RANGE) }
  }

  override fun zoomMapBy(deltaZoom: Float) {
    if (deltaZoom == 0f) return
    core.update { it.zoomedTo(it.mapZoomDelta + deltaZoom, SurveyMapSession.STEP_ZOOM_RANGE) }
  }

  override fun zoomInMap() = zoomMapBy(ZOOM_STEP)

  override fun zoomOutMap() = zoomMapBy(-ZOOM_STEP)

  override fun resetMapZoom() {
    core.update { it.copy(mapZoomDelta = 0f, selectedClusterId = null) }
  }
}
