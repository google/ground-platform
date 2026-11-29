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

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.model.BasemapType
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.ImagerySource
import org.openforis.collectone.v2.app.domain.model.OfflineImageryType
import org.openforis.collectone.v2.app.domain.model.StraightLineVector
import org.openforis.collectone.v2.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.v2.app.domain.model.SubmissionGeometryPolygon
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.v2.app.domain.repository.ConnectivityRepository
import org.openforis.collectone.v2.app.domain.repository.LocationRepository
import org.openforis.collectone.v2.app.domain.repository.OfflineMapRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.OverlayTileUrlRepository
import org.openforis.collectone.v2.app.domain.repository.PlaceRepository
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ClusterMapFeaturesUseCase
import org.openforis.collectone.v2.app.domain.usecase.ComputeWayfindingNavigationUseCase
import org.openforis.collectone.v2.app.ui.text.UiText
import org.openforis.collectone.v2.app.ui.text.wayfindingBadgeText
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.map.CameraPosition
import org.openforis.collectone.v2.map.LngLatBounds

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

  /** Records a zoom the map camera applied itself (e.g. fitting a selected feature). */
  fun syncMapZoomDelta(zoomDelta: Float)

  fun zoomMapBy(deltaZoom: Float)

  fun zoomInMap()

  fun zoomOutMap()

  fun resetMapZoom()
}

/** The basemap, imagery sources, and which Map layers show. */
interface SurveyMapLayerActions {
  fun updateLayersSheetOpen(open: Boolean)

  fun selectBasemapType(type: BasemapType)

  fun toggleBasemapType()

  fun toggleImagerySource(sourceId: String)

  /** Shows or hides the saved layers of imagery [type] (mobile layers sheet). */
  fun toggleDownloadedImagery(type: OfflineImageryType)

  /** Records that the map framed [SurveyMapUiState.framedBounds], so it isn't framed again. */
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
  fun updateDeviceLocation(latitude: Double, longitude: Double, accuracyMeters: Double?) {}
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
  SurveyMapCameraActions,
  SurveyMapLayerActions,
  SurveyMapGpsActions,
  SurveyMapSelectionActions,
  SurveyMapNavigationActions

/**
 * ViewModel of the survey map: camera, basemap and layers, the device's location, selection, and
 * straight-line navigation.
 *
 * This class only assembles the map's logic and exposes it. The screen state is [SurveyMapStore]'s;
 * each group of user intents in [SurveyMapActions] is implemented by its own handler:
 * [SurveyMapCameraHandler], [SurveyMapLayerHandler], [SurveyMapGpsHandler],
 * [SurveyMapSelectionHandler], and [SurveyMapNavigationHandler] (which also answers
 * [WayfindingBadges]). Side effects outside the map are published as [SurveyMapEvent]s for the app
 * shell.
 */
class SurveyMapViewModel private constructor(private val parts: SurveyMapParts) :
  ViewModel(parts.core.scope),
  SurveyMapActions,
  SurveyMapCameraActions by parts.camera,
  SurveyMapLayerActions by parts.layers,
  SurveyMapGpsActions by parts.gps,
  SurveyMapSelectionActions by parts.selection,
  SurveyMapNavigationActions by parts.navigation,
  WayfindingBadges by parts.navigation {

  constructor(
    surveyRepository: SurveyRepository,
    organizationRepository: OrganizationRepository,
    settingsRepository: SettingsRepository,
    locationRepository: LocationRepository,
    placeRepository: PlaceRepository,
    dispatcher: CoroutineDispatcher = ViewModelDispatcher,
    connectivityRepository: ConnectivityRepository,
    clusterMapFeatures: ClusterMapFeaturesUseCase,
    computeWayfindingNavigation: ComputeWayfindingNavigationUseCase,
    overlayTileUrls: OverlayTileUrlRepository? = null,
    offlineMapRepository: OfflineMapRepository? = null,
  ) : this(
    SurveyMapStore(
        scope = viewModelScopeOn(dispatcher),
        surveyRepository = surveyRepository,
        organizationRepository = organizationRepository,
        settingsRepository = settingsRepository,
        locationRepository = locationRepository,
        placeRepository = placeRepository,
        connectivityRepository = connectivityRepository,
        clusterMapFeatures = clusterMapFeatures,
        computeWayfindingNavigation = computeWayfindingNavigation,
        overlayTileUrls = overlayTileUrls,
        offlineMapRepository = offlineMapRepository,
      )
      .let { core ->
        val camera = SurveyMapCameraHandler(core)
        val layers = SurveyMapLayerHandler(core, surveyRepository = surveyRepository)
        val gps = SurveyMapGpsHandler(core, locationRepository = locationRepository)
        val selection = SurveyMapSelectionHandler(core, clusterMapFeatures = clusterMapFeatures)
        val navigation = SurveyMapNavigationHandler(core, gpsHandler = gps, layersHandler = layers)
        SurveyMapParts(core, camera, layers, gps, selection, navigation)
      }
  )

  /** Outcomes of map actions that the app shell applies outside the map slice. */
  val events: Flow<SurveyMapEvent>
    get() = parts.core.events

  val uiState: StateFlow<SurveyMapUiState>
    get() = parts.core.uiState

  /**
   * Resolves a [SurveyPlaceItem] by [placeId] among the selected or navigated-to place and the
   * survey's local places.
   */
  fun findPlaceById(placeId: String): SurveyPlaceItem? = parts.core.findPlaceById(placeId)

  /** Returns session state to its defaults and the device location to its default reading. */
  fun reset() = parts.core.reset()

  /**
   * The geographic coordinates `(lng, lat)` of [entity]: where its name is drawn
   * ([EntityGeometry.labelPosition]), or its survey's center for a record without geometry.
   */
  fun resolveEntityLngLat(entity: GeospatialEntityItem): Pair<Double, Double> =
    parts.camera.resolveEntityLngLat(entity)

  /**
   * Turns the area selection mode on or off: while on, the map outlines every saved area and the
   * layers sheet closes.
   */
  fun setOfflineAreaSelectionActive(active: Boolean) =
    parts.layers.setOfflineAreaSelectionActive(active)

  /** Asks the map to frame [bounds] (e.g. a saved area shown from Offline maps). */
  fun frameBounds(bounds: LngLatBounds) = parts.layers.frameBounds(bounds)

  /**
   * Shows [overlay] (an XYZ tile source, e.g. a historical scene from the web dashboard's time
   * series) above every other imagery layer, replacing the previous one; `null` removes it.
   */
  fun showPinnedScene(overlay: ImagerySource?) = parts.layers.showPinnedScene(overlay)

  /**
   * Shows [entityId] as the selected map feature without the side effects of [selectEntity], for
   * selections made from a list, a submission, or a form. Bumping the selection epoch makes the map
   * frame the feature again.
   */
  fun setSelectedEntity(entityId: String?, bumpSelectionEpoch: Boolean = false) =
    parts.selection.setSelectedEntity(entityId, bumpSelectionEpoch)

  // --- Straight-line wayfinding ---

  /** The straight-line vector from the user's GPS position to a normalized map point. */
  fun computeStraightLineVector(targetNormalizedX: Float, targetNormalizedY: Float) =
    parts.navigation.computeStraightLineVector(targetNormalizedX, targetNormalizedY)

  /** Normalized target coordinates and optional geometry polygon of [submissionId]. */
  fun resolveSubmissionTargetGeometry(
    submissionId: String
  ): Triple<Float, Float, SubmissionGeometryPolygon?>? =
    parts.navigation.resolveSubmissionTargetGeometry(submissionId)

  fun distanceAndBearingToSubmission(submissionId: String): StraightLineVector? =
    parts.navigation.distanceAndBearingToSubmission(submissionId)

  /** True if [field] in [submissionId] is a geometry question. */
  fun isSubmissionFieldGeometry(submissionId: String, field: SubmissionFieldEntry): Boolean =
    parts.navigation.isSubmissionFieldGeometry(submissionId, field)
}

/** The distance and bearing a navigation notice shows, or nothing without a [vector]. */
internal fun wayfindingNoticeBadge(vector: StraightLineVector?): UiText =
  vector?.let(::wayfindingBadgeText) ?: UiText.Plain("")
