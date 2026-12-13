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
package org.openforis.collectone.app.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.domain.model.Measurement
import org.openforis.collectone.app.domain.model.MeasurementUnit
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.NavigationTargetKind
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.map.LatLng

class ComputeWayfindingNavigationUseCaseTest {
  private val useCase = ComputeWayfindingNavigationUseCase()

  @Test
  fun invoke_formatsImperialDistance() {
    val vectorImperial =
      useCase(
        fromNormalizedX = 0.20f,
        fromNormalizedY = 0.20f,
        targetNormalizedX = 0.50f,
        targetNormalizedY = 0.50f,
        unitSystem = MeasurementUnitSystem.IMPERIAL,
      )
    assertTrue(vectorImperial.distance.unit in setOf(MeasurementUnit.FOOT, MeasurementUnit.MILE))
  }

  private fun distanceTo(
    targetNormalizedX: Float,
    targetNormalizedY: Float,
    unitSystem: MeasurementUnitSystem,
  ): Measurement =
    useCase(
        fromNormalizedX = 0f,
        fromNormalizedY = 0f,
        targetNormalizedX = targetNormalizedX,
        targetNormalizedY = targetNormalizedY,
        unitSystem = unitSystem,
      )
      .distance

  @Test
  fun invoke_writesShortDistancesInWholeMetersOrFeet() {
    assertEquals(
      Measurement(156.0, MeasurementUnit.METER, decimals = 0),
      distanceTo(0.1f, 0f, MeasurementUnitSystem.METRIC),
    )
    assertEquals(
      Measurement(512.0, MeasurementUnit.FOOT, decimals = 0),
      distanceTo(0.1f, 0f, MeasurementUnitSystem.IMPERIAL),
    )
  }

  @Test
  fun invoke_writesLongDistancesInTenthsOfKilometersOrMiles() {
    assertEquals(
      Measurement(1.6, MeasurementUnit.KILOMETER, decimals = 1),
      distanceTo(1f, 0f, MeasurementUnitSystem.METRIC),
    )
    assertEquals(
      Measurement(5108.0, MeasurementUnit.FOOT, decimals = 0),
      distanceTo(1f, 0f, MeasurementUnitSystem.IMPERIAL),
    )
    assertEquals(
      Measurement(2.0, MeasurementUnit.KILOMETER, decimals = 1),
      distanceTo(0f, -1f, MeasurementUnitSystem.METRIC),
    )
    assertEquals(
      Measurement(1.2, MeasurementUnit.MILE, decimals = 1),
      distanceTo(0f, -1f, MeasurementUnitSystem.IMPERIAL),
    )
  }

  @Test
  fun invoke_usesGeodesicDistanceAndBearingAtHighLatitude() {
    // 1° longitude at 60°N is ~55.6 km (half the equatorial span), due east (90°).
    val vector =
      useCase(
        from = LatLng(60.0, 0.0),
        to = LatLng(60.0, 1.0),
        unitSystem = MeasurementUnitSystem.METRIC,
      )
    assertTrue(
      vector.distanceMeters in 55_400..55_800,
      "Expected ~55.6 km, got ${vector.distanceMeters}",
    )
    assertEquals(90, vector.bearingDegrees)
    assertEquals("E", vector.cardinalDirection)
  }

  @Test
  fun resolveActiveNavigationState_resolvesTargetEntityVector() = runNow {
    val surveyRepo = SurveyRepositoryImpl(seededStore())
    val entities = surveyRepo.getEntities()
    val geometries = surveyRepo.getSubmissionGeometries()
    val navState =
      useCase.resolveActiveNavigationState(
        navigationTargetKind = NavigationTargetKind.ENTITY,
        navigationTargetId = entities.first().id,
        origin = origin(),
        entities = entities,
        allSubmissions = emptyList(),
        submissionGeometries = geometries,
        findPlaceById = { null },
      )
    assertNotNull(navState)
    assertEquals(NavigationTargetKind.ENTITY, navState.targetKind)

    val noLocationState =
      useCase.resolveActiveNavigationState(
        navigationTargetKind = NavigationTargetKind.ENTITY,
        navigationTargetId = entities.first().id,
        origin = origin(hasLocation = false),
        entities = entities,
        allSubmissions = emptyList(),
        submissionGeometries = geometries,
        findPlaceById = { null },
      )
    assertNull(noLocationState)
  }

  private val anchor = SurveyMapAnchor.DEFAULT

  private fun origin(hasLocation: Boolean = true, latLng: LatLng? = null) =
    WayfindingOrigin(
      hasLocation = hasLocation,
      latLng = latLng,
      normalizedX = 0.50f,
      normalizedY = 0.50f,
      anchor = anchor,
      unitSystem = MeasurementUnitSystem.METRIC,
    )

  @Test
  fun vectorFrom_measuresFromTheDevicesCoordinatesWhenKnown_elseFromItsNormalizedPosition() {
    val fromNormalized = useCase.vectorFrom(origin(), 0.60f, 0.50f)
    val fromCoordinates =
      useCase.vectorFrom(origin(latLng = anchor.toLatLng(0.50, 0.50)), 0.60f, 0.50f)

    assertEquals(fromNormalized.distanceMeters, fromCoordinates.distanceMeters)
    assertTrue(fromNormalized.distanceMeters > 0)
    val farther = useCase.vectorFrom(origin(latLng = anchor.toLatLng(0.10, 0.50)), 0.60f, 0.50f)
    assertTrue(farther.distanceMeters > fromNormalized.distanceMeters)
  }

  @Test
  fun vectorToEntity_needsAKnownLocationAndAKnownFeature() = runNow {
    val entities = SurveyRepositoryImpl(seededStore()).getEntities()
    val entity = entities.first { it.geometry != null }

    assertNotNull(useCase.vectorToEntity(origin(), entity.id, entities))
    assertNull(useCase.vectorToEntity(origin(hasLocation = false), entity.id, entities))
    assertNull(useCase.vectorToEntity(origin(), "missing", entities))
  }

  @Test
  fun vectorToSubmission_withoutALocationOrATarget_isNull() = runNow {
    val entities = SurveyRepositoryImpl(seededStore()).getEntities()
    val submission = entities.flatMap { it.submissions }.first()
    val submissions = entities.flatMap { it.submissions }

    assertNotNull(
      useCase.vectorToSubmission(origin(), submission.id, submissions, emptyList(), entities)
    )
    assertNull(
      useCase.vectorToSubmission(
        origin(hasLocation = false),
        submission.id,
        submissions,
        emptyList(),
        entities,
      )
    )
    assertNull(useCase.vectorToSubmission(origin(), "missing", submissions, emptyList(), entities))
  }
}
