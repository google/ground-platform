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
package org.openforis.collectone.app.data.datasource.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.openforis.collectone.app.client.places.PlacesGeocoder
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.map.LatLng

/**
 * Remote data source for place search. Runs [PlacesGeocoder] queries in the background and delivers
 * results through callbacks; a new search cancels the previous one.
 */
class MapboxPlacesDataSource(
  private val geocoder: PlacesGeocoder = PlacesGeocoder(),
  private val isOnline: () -> Boolean = { true },
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
  private var inFlight: Job? = null

  fun searchPlaces(
    query: String,
    defaultRegionSubtitle: String,
    centerLongitude: Double,
    centerLatitude: Double,
    onResults: (List<SurveyPlaceItem>) -> Unit,
  ) {
    inFlight?.cancel()
    if (!isOnline() || query.isBlank()) {
      onResults(emptyList())
      return
    }
    val near =
      SurveyMapAnchor(
        center = LatLng(centerLatitude, centerLongitude),
        zoom = SurveyMapAnchor.DEFAULT_ZOOM,
        label = "",
      )
    inFlight = scope.launch { onResults(geocoder.search(query, near, defaultRegionSubtitle)) }
  }
}
