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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.SimulatedGpsLocation
import org.openforis.collectone.app.domain.model.StraightLineVector
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.repository.LocationRepository
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.repository.SurveyContent
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.ComputeWayfindingNavigationUseCase
import org.openforis.collectone.app.domain.usecase.WayfindingOrigin
import org.openforis.collectone.app.ui.text.formatDeviceCoordinatesLabel
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.map.LatLng as MapLatLng

private data class WayfindingData(
  val surveys: List<SurveyPreviewItem> = emptyList(),
  val activeSurveyId: String = "",
  val content: SurveyContent = SurveyContent(),
  val unitSystem: MeasurementUnitSystem = MeasurementUnitSystem.METRIC,
) {
  val activeSurvey: SurveyPreviewItem?
    get() = surveys.firstOrNull { it.id == activeSurveyId } ?: surveys.firstOrNull()

  val anchor: SurveyMapAnchor
    get() = SurveyMapAnchor.fromSurvey(activeSurvey, content.entities)

  val allSubmissions: List<SubmissionPreviewItem>
    get() = content.entities.flatMap { it.submissions } + content.standaloneSubmissions
}

/**
 * ViewModel for the collector's device location on the survey map, and the straight-line distance
 * and bearing from it to map features and submission geometries.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SurveyMapWayfindingViewModel(
  surveyRepository: SurveyRepository,
  settingsRepository: SettingsRepository,
  private val locationRepository: LocationRepository,
  private val computeWayfindingNavigation: ComputeWayfindingNavigationUseCase,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), SurveyMapGpsActions, WayfindingBadges {

  private val data: StateFlow<WayfindingData> =
    combine(
        surveyRepository.observeSurveys(),
        surveyRepository.observeActiveSurveyId().flatMapLatest { id ->
          surveyRepository.observeSurveyContent(id).flatMapLatest { content ->
            flowOf(id to content)
          }
        },
        settingsRepository.observeUserSettings(),
      ) { surveys, (activeId, content), settings ->
        WayfindingData(
          surveys = surveys,
          activeSurveyId = activeId,
          content = content,
          unitSystem = settings.measurementUnits,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, WayfindingData())

  /** Resets device location to defaults. */
  fun reset() {
    locationRepository.resetToDefaults()
  }

  // --- GPS ---

  override fun updateUserGpsLocation(
    newNormalizedX: Float,
    newNormalizedY: Float,
    coordinatesLabel: String?,
  ) {
    val (clampedX, clampedY) = SimulatedGpsLocation.clamped(newNormalizedX, newNormalizedY)
    val label =
      coordinatesLabel
        ?: locationRepository.location.value.coordinatesLabel.ifBlank {
          val latLng = data.value.anchor.toLatLng(clampedX.toDouble(), clampedY.toDouble())
          formatDeviceCoordinatesLabel(latLng.latitude, latLng.longitude, accuracyMeters = null)
        }
    locationRepository.updateGpsLocation(clampedX, clampedY, label)
  }

  override fun updateDeviceLocation(
    latitude: Double,
    longitude: Double,
    accuracyMeters: Double?,
    altitudeMeters: Double?,
  ) {
    val (nx, ny) = data.value.anchor.toNormalized(MapLatLng(latitude, longitude))
    val nxF = nx.toFloat()
    val nyF = ny.toFloat()
    val label = formatDeviceCoordinatesLabel(latitude, longitude, accuracyMeters)
    locationRepository.updateDeviceLocation(
      normalizedX = nxF,
      normalizedY = nyF,
      latitude = latitude,
      longitude = longitude,
      accuracyMeters = accuracyMeters,
      coordinatesLabel = label,
      altitudeMeters = altitudeMeters,
    )
  }

  // --- Straight-line distance and bearing ---

  private fun wayfindingOrigin(): WayfindingOrigin {
    val current = data.value
    val loc = locationRepository.location.value
    return WayfindingOrigin(
      hasLocation = loc.hasLocation,
      latLng = loc.latLngOrNull(),
      normalizedX = loc.normalizedX,
      normalizedY = loc.normalizedY,
      anchor = current.anchor,
      unitSystem = current.unitSystem,
    )
  }

  override fun distanceAndBearingToEntity(entityId: String): StraightLineVector? =
    computeWayfindingNavigation.vectorToEntity(
      wayfindingOrigin(),
      entityId,
      data.value.content.entities,
    )

  override fun distanceAndBearingToSubmissionField(
    submissionId: String,
    field: SubmissionFieldEntry,
  ): StraightLineVector? {
    val current = data.value
    val content = current.content
    return computeWayfindingNavigation.vectorToSubmissionField(
      wayfindingOrigin(),
      submissionId,
      field,
      current.allSubmissions,
      content.submissionGeometries,
      content.entities,
    )
  }
}
