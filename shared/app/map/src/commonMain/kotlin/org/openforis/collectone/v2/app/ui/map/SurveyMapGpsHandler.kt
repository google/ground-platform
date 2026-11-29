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
import org.openforis.collectone.v2.app.domain.repository.LocationRepository
import org.openforis.collectone.v2.app.ui.map.SurveyMapStore.Companion.GPS_MAX
import org.openforis.collectone.v2.app.ui.map.SurveyMapStore.Companion.GPS_MIN
import org.openforis.collectone.v2.map.LatLng as MapLatLng

/** The device's location on the map. */
internal class SurveyMapGpsHandler(
  private val core: SurveyMapStore,
  private val locationRepository: LocationRepository,
) : SurveyMapGpsActions {
  private val data
    get() = core.data

  private val session
    get() = core.session

  // --- GPS ---

  override fun updateUserGpsLocation(
    newNormalizedX: Float,
    newNormalizedY: Float,
    coordinatesLabel: String?,
  ) {
    // The simulated location stays inside the survey's viewport, away from its edges.
    val clampedX = newNormalizedX.coerceIn(GPS_MIN, GPS_MAX)
    val clampedY = newNormalizedY.coerceIn(GPS_MIN, GPS_MAX)
    val label =
      coordinatesLabel
        ?: session.value.location.coordinatesLabel.ifBlank {
          val latLng = data.value.anchor.toLatLng(clampedX.toDouble(), clampedY.toDouble())
          formatDeviceCoordinatesLabel(latLng.latitude, latLng.longitude, accuracyMeters = null)
        }
    locationRepository.updateGpsLocation(clampedX, clampedY, label)
    core.update { it.movedTo(clampedX, clampedY, label) }
  }

  override fun updateDeviceLocation(latitude: Double, longitude: Double, accuracyMeters: Double?) {
    val (nx, ny) = data.value.anchor.toNormalized(MapLatLng(latitude, longitude))
    val nxF = nx.toFloat()
    val nyF = ny.toFloat()
    val label = formatDeviceCoordinatesLabel(latitude, longitude, accuracyMeters)
    locationRepository.updateDeviceLocation(nxF, nyF, latitude, longitude, accuracyMeters, label)
    core.update { it.movedTo(nxF, nyF, label, accuracyMeters, latitude, longitude) }
  }

  private fun formatDeviceCoordinatesLabel(
    latitude: Double,
    longitude: Double,
    accuracyMeters: Double?,
  ): String {
    val latRounded = kotlin.math.round(latitude * 10_000.0) / 10_000.0
    val lonRounded = kotlin.math.round(longitude * 10_000.0) / 10_000.0
    val accSuffix =
      accuracyMeters
        ?.takeIf { it.isFinite() && it >= 0.0 }
        ?.let { " (±${kotlin.math.round(it * 10.0) / 10.0}m GPS)" }
        .orEmpty()
    return "$latRounded°, $lonRounded°$accSuffix"
  }
}
