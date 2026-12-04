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

import kotlin.math.abs
import org.openforis.collectone.app.domain.model.LocationLockState
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.map.CameraPosition
import org.openforis.collectone.map.LatLng as MapLatLng
import org.openforis.collectone.map.LngLatBounds

/**
 * Session state of the survey map viewport: what the user did to the map in this ViewModel's
 * lifetime (camera, open sheets, framing). None of it is persisted; data from the local data store
 * is in [SurveyMapData], and shared selection / location / navigation live in their repositories.
 *
 * The camera is modelled relative to the user's GPS position, in the survey's normalized map space
 * (see [SurveyMapAnchor]): the screen center is at `userGps - mapPanOffset`, so while
 * [isCameraFollowingUser] the offsets are zero and GPS updates move the camera with the user. The
 * zoom is a delta from [SurveyMapAnchor.zoom].
 *
 * The transitions below are pure, so `MutableStateFlow.update` can retry them safely.
 */
internal data class SurveyMapSession(
  val isLayersSheetOpen: Boolean = false,
  val isSelectingOfflineArea: Boolean = false,
  val framedBounds: LngLatBounds? = null,
  /** Bumped on every [framedBounds] request, so framing the same bounds twice frames twice. */
  val framingEpoch: Long = 0L,
  val isCameraFollowingUser: Boolean = true,
  val locationLockState: LocationLockState = LocationLockState.LOCKED,
  val mapPanOffsetX: Float = 0f,
  val mapPanOffsetY: Float = 0f,
  val mapZoomDelta: Float = 0f,
  val isEntityBottomSheetExpanded: Boolean = false,
) {
  /** Camera panned away from the user, placing world point ([nx], [ny]) at the screen center. */
  fun pannedTo(
    nx: Float,
    ny: Float,
    location: DeviceLocationSnapshot,
    targetScreenY: Float = 0.50f,
  ): SurveyMapSession =
    copy(
      isCameraFollowingUser = false,
      locationLockState = LocationLockState.PANNED,
      mapPanOffsetX = (location.normalizedX - nx).coerceIn(-MAX_PAN, MAX_PAN),
      mapPanOffsetY =
        ((location.normalizedY - ny) + (targetScreenY - 0.50f)).coerceIn(-MAX_PAN, MAX_PAN),
    )

  /** Camera dragged by normalized deltas, which stops following the user. */
  fun pannedBy(deltaX: Float, deltaY: Float): SurveyMapSession =
    copy(
      isCameraFollowingUser = false,
      locationLockState = LocationLockState.PANNED,
      mapPanOffsetX = (mapPanOffsetX + deltaX).coerceIn(-MAX_PAN, MAX_PAN),
      mapPanOffsetY = (mapPanOffsetY + deltaY).coerceIn(-MAX_PAN, MAX_PAN),
    )

  /**
   * Camera following the user again, at the screen center (zooming in to default if zoomed out).
   */
  fun recentered(): SurveyMapSession =
    copy(
      isCameraFollowingUser = true,
      locationLockState = LocationLockState.LOCKED,
      mapPanOffsetX = 0f,
      mapPanOffsetY = 0f,
      mapZoomDelta = maxOf(mapZoomDelta, 0f),
    )

  /** Marks the camera as panned as soon as a user gesture begins. */
  fun pannedStarted(): SurveyMapSession =
    if (isCameraFollowingUser) {
      copy(isCameraFollowingUser = false, locationLockState = LocationLockState.PANNED)
    } else {
      this
    }

  /** Zoom delta set to [zoomDelta] (clamped to [range]). */
  fun zoomedTo(zoomDelta: Float, range: ClosedFloatingPointRange<Float>): SurveyMapSession =
    copy(mapZoomDelta = zoomDelta.coerceIn(range))

  /**
   * Adjusts pan offsets when the user's GPS position moves from [previous] to [next]: while
   * following, the camera moves with the user (offsets stay zero); after a pan, the offsets absorb
   * the move so the viewport stays put.
   */
  fun withLocationDelta(
    previous: DeviceLocationSnapshot,
    next: DeviceLocationSnapshot,
  ): SurveyMapSession {
    if (isCameraFollowingUser) return this
    return copy(
      mapPanOffsetX =
        (mapPanOffsetX + (next.normalizedX - previous.normalizedX)).coerceIn(-MAX_PAN, MAX_PAN),
      mapPanOffsetY =
        (mapPanOffsetY + (next.normalizedY - previous.normalizedY)).coerceIn(-MAX_PAN, MAX_PAN),
    )
  }

  /**
   * The camera this session asks the map for: the screen center in geographic coordinates (latitude
   * clamped to Web Mercator's limit, longitude wrapped into [-180, 180)) and the anchor's zoom plus
   * the session's delta.
   */
  fun desiredCamera(anchor: SurveyMapAnchor, location: DeviceLocationSnapshot): CameraPosition {
    val lat = location.latitude
    val lon = location.longitude
    if (isCameraFollowingUser && lat != null && lon != null) {
      return CameraPosition(
        center =
          MapLatLng(
            lat.coerceIn(-MAX_MAP_LATITUDE, MAX_MAP_LATITUDE),
            (lon + 180.0).mod(360.0) - 180.0,
          ),
        zoom = anchor.zoom + mapZoomDelta,
      )
    }
    val nx = (location.normalizedX - mapPanOffsetX).toDouble()
    val ny = (location.normalizedY - mapPanOffsetY).toDouble()
    val latitude = anchor.center.latitude - (ny - 0.5) * SurveyMapAnchor.SPAN_LATITUDE
    val longitude = anchor.center.longitude + (nx - 0.5) * SurveyMapAnchor.SPAN_LONGITUDE
    return CameraPosition(
      center =
        MapLatLng(
          latitude.coerceIn(-MAX_MAP_LATITUDE, MAX_MAP_LATITUDE),
          (longitude + 180.0).mod(360.0) - 180.0,
        ),
      zoom = anchor.zoom + mapZoomDelta,
    )
  }

  /**
   * Session synced to where the map [camera] settled. A pan within [MAP_SYNC_TOLERANCE] of the
   * current offsets is float noise from the round trip through geographic coordinates and keeps the
   * camera following the user; a larger one counts as a pan. The zoom is always taken, clamped to
   * [SYNC_ZOOM_RANGE], unless the map reported NaN (no zoom yet).
   */
  fun syncedTo(
    camera: CameraPosition,
    anchor: SurveyMapAnchor,
    location: DeviceLocationSnapshot,
  ): SurveyMapSession {
    val (nx, ny) = anchor.toNormalized(camera.center)
    val panX = (location.normalizedX - nx).toFloat().coerceIn(-MAX_PAN, MAX_PAN)
    val panY = (location.normalizedY - ny).toFloat().coerceIn(-MAX_PAN, MAX_PAN)
    val moved =
      abs(panX - mapPanOffsetX) > MAP_SYNC_TOLERANCE ||
        abs(panY - mapPanOffsetY) > MAP_SYNC_TOLERANCE
    val panned =
      if (moved) {
        copy(
          isCameraFollowingUser = false,
          locationLockState = LocationLockState.PANNED,
          mapPanOffsetX = panX,
          mapPanOffsetY = panY,
        )
      } else {
        this
      }
    val zoomDelta = (camera.zoom - anchor.zoom).toFloat()
    return if (zoomDelta.isNaN()) panned else panned.zoomedTo(zoomDelta, SYNC_ZOOM_RANGE)
  }

  companion object {
    /** Zoom change of one zoom button press (and of tapping an unknown cluster). */
    const val ZOOM_STEP = 0.75f

    /** Web Mercator's latitude limit, for camera centers. */
    const val MAX_MAP_LATITUDE = 85.0

    /** Pan offset change (normalized) below which a settled camera counts as not moved. */
    const val MAP_SYNC_TOLERANCE = 1e-4f

    /** Largest normalized pan offset in either direction. */
    const val MAX_PAN = 10000f

    /** Zoom deltas the map camera itself may settle at. */
    val SYNC_ZOOM_RANGE = -13.0f..3.7f

    /** Zoom deltas reachable with the zoom buttons. */
    val STEP_ZOOM_RANGE = -8.0f..3.7f

    /** Zoom deltas a place picked from search may set. */
    val PLACE_ZOOM_RANGE = -13.0f..3.2f
  }
}
