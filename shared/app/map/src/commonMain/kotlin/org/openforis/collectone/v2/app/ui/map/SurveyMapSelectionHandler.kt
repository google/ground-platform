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
import org.openforis.collectone.v2.app.domain.model.LocationLockState
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.v2.app.ui.map.SurveyMapState.Companion.ZOOM_STEP

/** Selecting map features, clusters, and places. */
internal class SurveyMapSelectionHandler(private val core: SurveyMapState) :
  SurveyMapSelectionActions {
  private val clusterMapFeatures
    get() = core.clusterMapFeatures

  private val data
    get() = core.data

  private val mutableEvents
    get() = core.mutableEvents

  private val session
    get() = core.session

  private val uiStateBuilder
    get() = core.uiStateBuilder

  // --- Selection ---

  override fun selectEntity(entityId: String?) {
    session.update {
      it
        .withoutPlace()
        .copy(
          selectedEntityId = entityId,
          isEntityBottomSheetExpanded = false,
          isLayersSheetOpen = if (entityId != null) false else it.isLayersSheetOpen,
          entitySelectionEpoch =
            if (entityId != null) it.entitySelectionEpoch + 1 else it.entitySelectionEpoch,
        )
    }
    mutableEvents.tryEmit(SurveyMapEvent.EntitySelected(entityId))
  }

  /**
   * Shows [entityId] as the selected map feature without the side effects of [selectEntity], for
   * selections made from a list, a submission, or a form. Bumping the selection epoch makes the map
   * frame the feature again.
   */
  fun setSelectedEntity(entityId: String?, bumpSelectionEpoch: Boolean = false) {
    session.update {
      it.copy(
        selectedEntityId = entityId,
        entitySelectionEpoch =
          if (bumpSelectionEpoch) it.entitySelectionEpoch + 1 else it.entitySelectionEpoch,
      )
    }
  }

  override fun updateEntityBottomSheetExpanded(expanded: Boolean) {
    session.update { it.copy(isEntityBottomSheetExpanded = expanded) }
  }

  override fun toggleEntityBottomSheetExpanded() {
    session.update { it.copy(isEntityBottomSheetExpanded = !it.isEntityBottomSheetExpanded) }
  }

  override fun selectCluster(clusterId: String?) {
    if (clusterId == null) {
      session.update { it.copy(selectedClusterId = null) }
      return
    }
    val target =
      uiStateBuilder.clustersFor(data.value, session.value).firstOrNull { it.id == clusterId }
    if (target != null) {
      mutableEvents.tryEmit(SurveyMapEvent.ClusterSelected(target))
      zoomIntoCluster(clusterId)
    } else {
      session.update { it.copy(selectedClusterId = null) }
    }
  }

  override fun zoomIntoCluster(clusterId: String) {
    val current = data.value
    val before = session.value
    val clusters = uiStateBuilder.clustersFor(current, before)
    val target = clusters.firstOrNull { it.id == clusterId }
    if (target == null) {
      session.value =
        before
          .zoomedTo(before.mapZoomDelta + ZOOM_STEP, SurveyMapSession.STEP_ZOOM_RANGE)
          .copy(selectedClusterId = null)
      return
    }
    val visibleCount = clusters.sumOf { it.totalCount }
    val targetZoom =
      clusterMapFeatures.expansionZoomDelta(
        cluster = target,
        currentZoomDelta = before.mapZoomDelta,
        featureCount = visibleCount,
      )
    val next =
      before
        .pannedTo(target.normalizedX, target.normalizedY)
        .zoomedTo(targetZoom, SurveyMapSession.STEP_ZOOM_RANGE)
    val refreshed =
      uiStateBuilder.clustersFor(current, next).firstOrNull {
        it.id == target.id && it.totalCount == target.totalCount
      }
    session.value = next.copy(selectedClusterId = refreshed?.id, selectedEntityId = null)
  }

  override fun selectPlace(place: SurveyPlaceItem) {
    val resolved = place.resolvedForSelection()
    val anchor = data.value.anchor
    val (placeNx, placeNy) = anchor.toNormalized(resolved.position)
    session.update {
      it.copy(
        lastSelectedPlace = resolved,
        selectedPlaceId = resolved.id,
        selectedEntityId = null,
        isCameraFollowingUser = false,
        locationLockState = LocationLockState.PANNED,
        mapPanOffsetX = (it.userGpsNormalizedX - placeNx).toFloat(),
        mapPanOffsetY = (it.userGpsNormalizedY - placeNy).toFloat(),
        mapZoomDelta =
          (resolved.targetZoom - anchor.zoom.toFloat()).coerceIn(SurveyMapSession.PLACE_ZOOM_RANGE),
        isEntityBottomSheetExpanded = false,
        isLayersSheetOpen = false,
      )
    }
    mutableEvents.tryEmit(SurveyMapEvent.PlaceSelected(resolved))
  }

  override fun clearSelectedPlace() {
    session.update { it.withoutPlace() }
  }
}
