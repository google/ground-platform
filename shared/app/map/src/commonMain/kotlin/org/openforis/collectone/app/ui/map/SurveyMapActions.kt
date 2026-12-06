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
package org.openforis.collectone.app.ui.map

import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.OfflineImageryType
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.map.CameraPosition

/** Moving and zooming the map. */
interface SurveyMapCameraActions {
  /** Pans the map by normalized deltas; dragging disengages GPS camera following. */
  fun panMap(deltaNormalizedX: Float, deltaNormalizedY: Float)

  /** Recenters the camera on the user's GPS location and re-enables following. */
  fun recenterMapOnUser()

  /**
   * Recenters the camera on [entity], placing it at normalized screen height [targetScreenY] (to
   * account for a bottom sheet or table covering part of the viewport).
   */
  fun recenterMapOnEntity(entity: GeospatialEntityItem, targetScreenY: Float = 0.50f)

  fun recenterMapOnEntity(entityId: String, targetScreenY: Float = 0.50f)

  /** The camera the map should show for the current GPS position, pan offset, and zoom. */
  fun desiredMapCamera(): CameraPosition

  /** Records where the map camera settled after a gesture or an explicit camera move. */
  fun syncMapCamera(camera: CameraPosition)

  /** Records that the user started moving the map camera by gesture. */
  fun onCameraGestureStarted() {}

  /** Records a zoom the map camera applied itself (e.g. fitting a selected feature). */
  fun syncMapZoomDelta(zoomDelta: Float)

  fun zoomMapBy(deltaZoom: Float)

  fun zoomInMap()

  fun zoomOutMap()

  fun resetMapZoom()
}

/** The layers sheet, which Map layers show, and the areas the map frames. */
interface SurveyMapLayerActions {
  fun updateLayersSheetOpen(open: Boolean)

  /** Records that the map framed [SurveyMapOfflineState.framedBounds], so it isn't framed again. */
  fun clearFramedBounds()

  /** Toggles a survey map layer; hiding the selected feature's layer clears the selection. */
  fun toggleLayerVisibility(layerId: String)
}

/** The device's location on the map. */
interface SurveyMapGpsActions {
  /** Moves the simulated GPS location; the camera follows it unless the map was panned. */
  fun updateUserGpsLocation(
    newNormalizedX: Float,
    newNormalizedY: Float,
    coordinatesLabel: String? = null,
  )

  /** Updates the user's real device GPS location; the camera follows it unless panned. */
  fun updateDeviceLocation(
    latitude: Double,
    longitude: Double,
    accuracyMeters: Double?,
    altitudeMeters: Double? = null,
  ) {}
}

/** Selecting map features, clusters, and places. */
interface SurveyMapSelectionActions {
  /** Selects a map feature on the map (collapsed bottom sheet), or clears it when `null`. */
  fun selectEntity(entityId: String?)

  fun updateEntityBottomSheetExpanded(expanded: Boolean)

  fun toggleEntityBottomSheetExpanded()

  /**
   * Selects cluster balloon [clusterId] and zooms into it right away (see [zoomIntoCluster]),
   * emitting [SurveyMapEvent.ClusterSelected]; `null` or a cluster that no longer exists clears the
   * selection.
   */
  fun selectCluster(clusterId: String?)

  /**
   * Centers [clusterId] and zooms to where it splits. The cluster stays selected only if it still
   * exists with the same features at the new zoom; an unknown cluster just zooms in one step.
   */
  fun zoomIntoCluster(clusterId: String)

  /** Centers the map on [place] (from Place search) and shows its marker. */
  fun selectPlace(place: SurveyPlaceItem)

  fun clearSelectedPlace()
}

/** Straight-line navigation to a map feature, submission, or place. */
interface SurveyMapNavigationActions {
  fun startNavigationToEntity(entityId: String)

  fun startNavigationToSubmission(submissionId: String)

  fun startNavigationToPlace(place: SurveyPlaceItem)

  fun toggleNavigationToEntity(entityId: String)

  fun toggleNavigationToSubmission(submissionId: String)

  fun stopNavigation()

  /** Advances the simulated GPS location along the navigation line by [stepFraction]. */
  fun stepUserTowardNavigationTarget(stepFraction: Float = 0.40f)
}

/** User intents of the survey map viewport. Implemented by [SurveyMapViewModel]. */
interface SurveyMapActions :
  SurveyMapCameraActions, SurveyMapLayerActions, SurveyMapSelectionActions

/**
 * User intents for device GPS and straight-line wayfinding. Implemented by
 * [SurveyMapWayfindingViewModel].
 */
interface SurveyMapWayfindingActions : SurveyMapGpsActions, SurveyMapNavigationActions

/** The basemap and the imagery drawn over it. Implemented by [SurveyMapImageryViewModel]. */
interface SurveyMapImageryActions {
  fun selectBasemapType(type: BasemapType)

  fun toggleBasemapType()

  fun toggleImagerySource(sourceId: String)

  /** Shows or hides the saved layers of imagery [type] (mobile layers sheet). */
  fun toggleDownloadedImagery(type: OfflineImageryType)
}
