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
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.NavigationTargetKind
import org.openforis.collectone.app.domain.model.SimulatedGpsLocation
import org.openforis.collectone.app.domain.model.StraightLineVector
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.SubmissionGeometryPolygon
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.showingLayerOf
import org.openforis.collectone.app.domain.repository.LocationRepository
import org.openforis.collectone.app.domain.repository.NavigationRepository
import org.openforis.collectone.app.domain.repository.NavigationTargetState
import org.openforis.collectone.app.domain.repository.SelectionRepository
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.repository.SurveyContent
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.ComputeWayfindingNavigationUseCase
import org.openforis.collectone.app.domain.usecase.WayfindingOrigin
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_map_navigation_standalone_field_log
import org.openforis.collectone.app.resources.app_map_navigation_started
import org.openforis.collectone.app.resources.app_map_navigation_started_submission
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.app.ui.text.coordinatesText
import org.openforis.collectone.app.ui.text.formatDeviceCoordinatesLabel
import org.openforis.collectone.app.ui.text.nameText
import org.openforis.collectone.app.ui.text.toUiText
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
 * ViewModel for the collector's device location and straight-line wayfinding navigation on the
 * survey map.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SurveyMapWayfindingViewModel(
  private val surveyRepository: SurveyRepository,
  settingsRepository: SettingsRepository,
  private val locationRepository: LocationRepository,
  private val selectionRepository: SelectionRepository,
  private val navigationRepository: NavigationRepository,
  private val computeWayfindingNavigation: ComputeWayfindingNavigationUseCase,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), SurveyMapWayfindingActions, WayfindingBadges {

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

  private val mutableEvents =
    MutableSharedFlow<SurveyMapEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of wayfinding actions that the app shell applies outside this slice. */
  val events: Flow<SurveyMapEvent> = mutableEvents.asSharedFlow()

  private fun emit(event: SurveyMapEvent) {
    mutableEvents.tryEmit(event)
  }

  /** Clears active navigation and resets device location to defaults. */
  fun reset() {
    navigationRepository.clear()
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

  // --- Straight-line wayfinding ---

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

  /** The straight-line vector from the user's GPS position to a normalized map point. */
  fun computeStraightLineVector(
    targetNormalizedX: Float,
    targetNormalizedY: Float,
  ): StraightLineVector =
    computeWayfindingNavigation.vectorFrom(
      wayfindingOrigin(),
      targetNormalizedX,
      targetNormalizedY,
      null,
    )

  /** Normalized target coordinates and optional geometry polygon of [submissionId]. */
  fun resolveSubmissionTargetGeometry(
    submissionId: String
  ): Triple<Float, Float, SubmissionGeometryPolygon?>? {
    val current = data.value
    val content = current.content
    return computeWayfindingNavigation.resolveSubmissionTargetGeometry(
      submissionId = submissionId,
      allSubmissions = current.allSubmissions,
      submissionGeometries = content.submissionGeometries,
      entities = content.entities,
      anchor = current.anchor,
    )
  }

  override fun distanceAndBearingToEntity(entityId: String): StraightLineVector? =
    computeWayfindingNavigation.vectorToEntity(
      wayfindingOrigin(),
      entityId,
      data.value.content.entities,
    )

  /** To [submissionId], or `null` when it is unknown or the device has no known location. */
  fun distanceAndBearingToSubmission(submissionId: String): StraightLineVector? {
    val current = data.value
    val content = current.content
    return computeWayfindingNavigation.vectorToSubmission(
      wayfindingOrigin(),
      submissionId,
      current.allSubmissions,
      content.submissionGeometries,
      content.entities,
    )
  }

  override fun distanceAndBearingToPlace(place: SurveyPlaceItem): StraightLineVector? =
    computeWayfindingNavigation.vectorToPlace(wayfindingOrigin(), place)

  /** True if [field] in [submissionId] is a geometry question. */
  fun isSubmissionFieldGeometry(submissionId: String, field: SubmissionFieldEntry): Boolean =
    computeWayfindingNavigation.isSubmissionFieldGeometry(
      submissionId = submissionId,
      field = field,
      submissionGeometries = data.value.content.submissionGeometries,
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

  // --- Navigation ---

  override fun startNavigationToEntity(entityId: String) {
    val entity = data.value.content.entities.firstOrNull { it.id == entityId } ?: return
    showLayerOf(entity)
    selectionRepository.update {
      it.copy(entityId = entity.id, selectedPlace = null, selectedClusterId = null)
    }
    navigationRepository.setTarget(NavigationTargetState(NavigationTargetKind.ENTITY, entity.id))
    val badge = wayfindingNoticeBadge(distanceAndBearingToEntity(entity.id))
    emit(
      SurveyMapEvent.NavigationStarted(
        submissionId = null,
        notice = Res.string.app_map_navigation_started.toUiText(entity.label, badge),
      )
    )
  }

  override fun startNavigationToSubmission(submissionId: String) {
    val current = data.value
    val sub = current.allSubmissions.firstOrNull { it.id == submissionId } ?: return
    val parentEntity = current.content.entities.firstOrNull { it.id == sub.entityId }
    showLayerOf(parentEntity)
    selectionRepository.update {
      it.copy(entityId = parentEntity?.id, selectedPlace = null, selectedClusterId = null)
    }
    navigationRepository.setTarget(NavigationTargetState(NavigationTargetKind.SUBMISSION, sub.id))
    val badge = wayfindingNoticeBadge(distanceAndBearingToSubmission(sub.id))
    val context: UiText =
      parentEntity?.label?.substringBefore(" •")?.let(UiText::Plain)
        ?: sub.location?.let(::coordinatesText)
        ?: Res.string.app_map_navigation_standalone_field_log.toUiText()
    emit(
      SurveyMapEvent.NavigationStarted(
        submissionId = sub.id,
        notice =
          Res.string.app_map_navigation_started_submission.toUiText(sub.formTitle, context, badge),
      )
    )
  }

  override fun startNavigationToPlace(place: SurveyPlaceItem) {
    selectionRepository.update {
      it.copy(entityId = null, selectedPlace = place, selectedClusterId = null)
    }
    navigationRepository.setTarget(
      NavigationTargetState(NavigationTargetKind.PLACE, place.id, place = place)
    )
    val badge = wayfindingNoticeBadge(distanceAndBearingToPlace(place))
    emit(
      SurveyMapEvent.NavigationStarted(
        submissionId = null,
        notice = Res.string.app_map_navigation_started.toUiText(place.nameText(), badge),
      )
    )
  }

  override fun toggleNavigationToEntity(entityId: String) {
    val target = navigationRepository.target.value
    if (target?.kind == NavigationTargetKind.ENTITY && target.targetId == entityId) {
      stopNavigation()
    } else {
      startNavigationToEntity(entityId)
    }
  }

  override fun toggleNavigationToSubmission(submissionId: String) {
    val target = navigationRepository.target.value
    if (target?.kind == NavigationTargetKind.SUBMISSION && target.targetId == submissionId) {
      stopNavigation()
    } else {
      startNavigationToSubmission(submissionId)
    }
  }

  override fun stopNavigation() {
    navigationRepository.clear()
    emit(SurveyMapEvent.NavigationStopped)
  }

  override fun stepUserTowardNavigationTarget(stepFraction: Float) {
    val target = navigationRepository.target.value ?: return
    val current = data.value
    val loc = locationRepository.location.value
    if (!loc.hasLocation) return
    val nav =
      computeWayfindingNavigation.resolveActiveNavigationState(
        navigationTargetKind = target.kind,
        navigationTargetId = target.targetId,
        fromNormalizedX = loc.normalizedX,
        fromNormalizedY = loc.normalizedY,
        unitSystem = current.unitSystem,
        entities = current.content.entities,
        allSubmissions = current.allSubmissions,
        submissionGeometries = current.content.submissionGeometries,
        findPlaceById = { id ->
          (target.place ?: selectionRepository.selection.value.selectedPlace)?.takeIf {
            it.id == id
          }
        },
        anchor = current.anchor,
        fromLatLng = loc.latLngOrNull(),
      ) ?: return
    val (nextX, nextY) =
      SimulatedGpsLocation.steppedToward(
        loc.normalizedX,
        loc.normalizedY,
        nav.vector,
        stepFraction,
      )
    updateUserGpsLocation(nextX, nextY)
  }

  private fun showLayerOf(entity: GeospatialEntityItem?) {
    val layers = data.value.content.mapLayers.showingLayerOf(entity)
    viewModelScope.launch { surveyRepository.setMapLayers(layers) }
  }
}
