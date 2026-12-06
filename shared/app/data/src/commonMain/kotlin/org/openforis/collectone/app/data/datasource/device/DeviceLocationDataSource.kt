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
package org.openforis.collectone.app.data.datasource.device

import org.openforis.collectone.app.client.location.LocationClient
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot

/**
 * Device data source wrapping [LocationClient] to expose GNSS location readings to the Data Layer.
 */
class DeviceLocationDataSource(private val locationClient: LocationClient = LocationClient()) {
  fun getLocationSnapshot(): DeviceLocationSnapshot = locationClient.readCurrentLocation()

  fun updateGpsLocation(
    normalizedX: Float,
    normalizedY: Float,
    coordinatesLabel: String? = null,
  ): DeviceLocationSnapshot =
    locationClient.updateSimulatedGpsLocation(normalizedX, normalizedY, coordinatesLabel)

  fun updateDeviceLocation(
    normalizedX: Float,
    normalizedY: Float,
    latitude: Double,
    longitude: Double,
    accuracyMeters: Double?,
    coordinatesLabel: String,
    altitudeMeters: Double? = null,
  ): DeviceLocationSnapshot =
    locationClient.updateRealDeviceLocation(
      normalizedX = normalizedX,
      normalizedY = normalizedY,
      latitude = latitude,
      longitude = longitude,
      accuracyMeters = accuracyMeters,
      coordinatesLabel = coordinatesLabel,
      altitudeMeters = altitudeMeters,
    )

  fun resetToDefaults(): DeviceLocationSnapshot = locationClient.reset()
}
