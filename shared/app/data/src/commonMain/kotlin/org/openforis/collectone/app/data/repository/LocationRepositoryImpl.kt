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
package org.openforis.collectone.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.openforis.collectone.app.data.datasource.device.DeviceLocationDataSource
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.app.domain.repository.LocationRepository

/** Concrete [LocationRepository] implementation backed by [DeviceLocationDataSource]. */
class LocationRepositoryImpl(
  private val deviceLocationDataSource: DeviceLocationDataSource = DeviceLocationDataSource()
) : LocationRepository {
  private val mutableLocation = MutableStateFlow(deviceLocationDataSource.getLocationSnapshot())

  override val location: StateFlow<DeviceLocationSnapshot> = mutableLocation.asStateFlow()

  override fun getLocationSnapshot(): DeviceLocationSnapshot =
    deviceLocationDataSource.getLocationSnapshot()

  override fun updateGpsLocation(
    normalizedX: Float,
    normalizedY: Float,
    coordinatesLabel: String?,
  ): DeviceLocationSnapshot =
    deviceLocationDataSource.updateGpsLocation(normalizedX, normalizedY, coordinatesLabel).also {
      mutableLocation.value = it
    }

  override fun updateDeviceLocation(
    normalizedX: Float,
    normalizedY: Float,
    latitude: Double,
    longitude: Double,
    accuracyMeters: Double?,
    coordinatesLabel: String,
    altitudeMeters: Double?,
  ): DeviceLocationSnapshot =
    deviceLocationDataSource
      .updateDeviceLocation(
        normalizedX = normalizedX,
        normalizedY = normalizedY,
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = accuracyMeters,
        coordinatesLabel = coordinatesLabel,
        altitudeMeters = altitudeMeters,
      )
      .also { mutableLocation.value = it }

  override fun resetToDefaults(): DeviceLocationSnapshot =
    deviceLocationDataSource.resetToDefaults().also { mutableLocation.value = it }
}
