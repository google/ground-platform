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

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.model.LocationLockState
import org.openforis.collectone.app.domain.model.NavigationTargetKind
import org.openforis.collectone.app.domain.model.OfflineRegionMode
import org.openforis.collectone.app.domain.model.position
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_map_navigation_started_submission
import org.openforis.collectone.app.testing.FakeOfflineMapRepository
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.map.CameraPosition
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.map.LngLatBounds

/**
 * [SurveyMapViewModel] on the sample data: how its intents change the UI state and which events
 * they emit. The pure parts are covered by [SurveyMapSessionTest] and
 * [SurveyMapUiStateBuilderTest].
 */
class SurveyMapViewModelIntentsTest {
  @Test
  fun desiredCamera_andSyncedCamera_roundTrip_withoutPanning() {
    val f = MapViewModelFixture()
    val desired = f.viewModel.desiredMapCamera()
    assertEquals(f.uiState.survey.anchor.zoom, desired.zoom, 1e-9)

    f.viewModel.syncMapCamera(desired.copy(zoom = desired.zoom - 2))
    assertTrue(f.uiState.camera.isCameraFollowingUser)
    assertEquals(-2f, f.uiState.camera.mapZoomDelta)
  }

  @Test
  fun syncedCamera_elsewhere_pansTheMap() {
    val f = MapViewModelFixture()
    val anchor = f.uiState.survey.anchor
    f.viewModel.syncMapCamera(CameraPosition(anchor.toLatLng(0.8, 0.2), anchor.zoom))
    assertFalse(f.uiState.camera.isCameraFollowingUser)
    assertEquals(LocationLockState.PANNED, f.uiState.camera.locationLockState)
    val center = f.viewModel.desiredMapCamera().center
    assertEquals(anchor.toLatLng(0.8, 0.2).longitude, center.longitude, 1e-6)
  }

  @Test
  fun syncedZoom_ignoresNaN_andClampsToTheMapsRange() {
    val f = MapViewModelFixture()
    f.viewModel.syncMapZoomDelta(Float.NaN)
    assertEquals(0f, f.uiState.camera.mapZoomDelta)
    f.viewModel.syncMapZoomDelta(-50f)
    assertEquals(-13f, f.uiState.camera.mapZoomDelta)
  }

  @Test
  fun panMap_withoutMovement_keepsFollowingTheUser() {
    val f = MapViewModelFixture()
    f.viewModel.panMap(0f, 0f)
    assertTrue(f.uiState.camera.isCameraFollowingUser)
    f.viewModel.zoomMapBy(0f)
    assertEquals(0f, f.uiState.camera.mapZoomDelta)
  }

  @Test
  fun recenterOnEntity_centersItsLabelPosition_atTheRequestedHeight() {
    val f = MapViewModelFixture()
    val entity = f.uiState.survey.entities.first { it.id == SEEDED_ENTITY_ID }
    f.viewModel.recenterMapOnEntity(SEEDED_ENTITY_ID, targetScreenY = 0.30f)
    assertFalse(f.uiState.camera.isCameraFollowingUser)

    val (lng, lat) = f.viewModel.uiState.value.resolveEntityLngLat(entity)
    val (nx, ny) = f.uiState.survey.anchor.toNormalized(LatLng(lat, lng))
    assertEquals(
      nx.toFloat(),
      f.uiState.camera.userGpsNormalizedX - f.uiState.camera.mapPanOffsetX,
      1e-5f,
    )
    // The screen center sits 0.2 below the feature, so the feature shows at 30% of the height.
    assertEquals(
      ny.toFloat() + 0.20f,
      f.uiState.camera.userGpsNormalizedY - f.uiState.camera.mapPanOffsetY,
      1e-5f,
    )

    // Unknown features leave the camera alone.
    f.viewModel.recenterMapOnUser()
    f.viewModel.recenterMapOnEntity("unknown")
    assertTrue(f.uiState.camera.isCameraFollowingUser)
  }

  @Test
  fun zoomIntoAnUnknownCluster_zoomsInOneStep() {
    val f = MapViewModelFixture()
    f.viewModel.zoomIntoCluster("no-such-cluster")
    assertEquals(0.75f, f.uiState.camera.mapZoomDelta)
    assertNull(f.uiState.selection.selectedClusterId)

    f.viewModel.selectCluster("no-such-cluster")
    assertNull(f.uiState.selection.selectedClusterId)
  }

  @Test
  fun setSelectedEntity_bumpsTheEpochOnlyWhenAsked_andEmitsNothing() = runTest {
    val f = MapViewModelFixture()
    f.viewModel.events.test {
      f.viewModel.setSelectedEntity(SEEDED_ENTITY_ID)
      assertEquals(SEEDED_ENTITY_ID, f.uiState.selection.selectedEntityId)
      assertEquals(0L, f.uiState.selection.entitySelectionEpoch)
      f.viewModel.setSelectedEntity(SEEDED_ENTITY_ID, bumpSelectionEpoch = true)
      assertEquals(1L, f.uiState.selection.entitySelectionEpoch)
      expectNoEvents()
    }
  }

  @Test
  fun selectPlace_pansToIt_andClampsItsZoom() = runTest {
    val f = MapViewModelFixture()
    val place = assertNotNull(f.viewModel.findPlaceById(SEEDED_PLACE_ID)).copy(targetZoom = 30f)
    f.viewModel.events.test {
      f.viewModel.updateLayersSheetOpen(true)
      f.viewModel.selectPlace(place)
      val selected = assertIs<SurveyMapEvent.PlaceSelected>(awaitItem()).place
      assertEquals(SEEDED_PLACE_ID, f.uiState.selection.selectedPlace?.id)
      assertFalse(f.uiState.isLayersSheetOpen)
      assertTrue(f.uiState.camera.mapZoomDelta <= 3.2f)
      assertEquals(
        (selected.targetZoom - f.uiState.survey.anchor.zoom.toFloat()).coerceIn(
          SurveyMapSession.PLACE_ZOOM_RANGE
        ),
        f.uiState.camera.mapZoomDelta,
      )
    }
  }

  @Test
  fun navigationToSubmission_selectsItsFeature_showsItsLayer_andToggles() = runTest {
    val f = MapViewModelFixture()
    f.wayfinding.updateUserGpsLocation(0.50f, 0.50f)
    val entity = f.uiState.survey.entities.first { it.submissions.isNotEmpty() }
    val submission = entity.submissions.first()
    runNow {
      f.surveyRepository.setMapLayers(
        f.surveyRepository.getMapLayers().map {
          if (it.id == entity.layerId) it.copy(isVisible = false) else it
        }
      )
    }
    assertFalse(entity.layerId in f.uiState.visibleLayerIds)

    f.wayfinding.events.test {
      f.wayfinding.toggleNavigationToSubmission(submission.id)
      val started = assertIs<SurveyMapEvent.NavigationStarted>(awaitItem())
      assertEquals(submission.id, started.submissionId)
      assertEquals(
        Res.string.app_map_navigation_started_submission,
        assertIs<UiText.Resource>(started.notice).resource,
      )
      assertTrue(f.uiState.isNavigatingToSubmission(submission.id))
      assertEquals(entity.id, f.uiState.selection.selectedEntityId)
      assertTrue(entity.layerId in f.uiState.visibleLayerIds)
      assertEquals(
        NavigationTargetKind.SUBMISSION,
        f.uiState.wayfinding.activeNavigation?.targetKind,
      )
      assertNotNull(f.wayfinding.distanceAndBearingToSubmission(submission.id))

      f.wayfinding.toggleNavigationToSubmission(submission.id)
      assertEquals(SurveyMapEvent.NavigationStopped, awaitItem())
      assertNull(f.uiState.wayfinding.navigationTargetKind)
    }
  }

  @Test
  fun navigationToUnknownTargets_doesNothing() = runTest {
    val f = MapViewModelFixture()
    f.wayfinding.events.test {
      f.wayfinding.startNavigationToEntity("unknown")
      f.wayfinding.startNavigationToSubmission("unknown")
      f.wayfinding.stepUserTowardNavigationTarget()
      expectNoEvents()
    }
    assertNull(f.uiState.wayfinding.navigationTargetKind)
  }

  @Test
  fun steppingTowardTheTarget_eventuallyArrivesOnIt() {
    val f = MapViewModelFixture()
    f.wayfinding.updateUserGpsLocation(0.50f, 0.50f)
    f.wayfinding.startNavigationToEntity(SEEDED_ENTITY_ID)
    repeat(30) { f.wayfinding.stepUserTowardNavigationTarget(stepFraction = 1f) }
    val nav = assertNotNull(f.uiState.wayfinding.activeNavigation)
    assertTrue(nav.vector.distanceMeters <= 18)
  }

  @Test
  fun wayfindingBadges_measureFromTheUser() {
    val f = MapViewModelFixture()
    assertNull(f.wayfinding.distanceAndBearingToEntity(SEEDED_ENTITY_ID))
    f.wayfinding.updateUserGpsLocation(0.50f, 0.50f)
    val toEntity = assertNotNull(f.wayfinding.distanceAndBearingToEntity(SEEDED_ENTITY_ID))
    assertNull(f.wayfinding.distanceAndBearingToEntity("unknown"))
    assertNull(f.wayfinding.distanceAndBearingToSubmission("unknown"))

    val place = assertNotNull(f.viewModel.findPlaceById(SEEDED_PLACE_ID))
    val (placeX, placeY) = f.uiState.survey.anchor.positionOf(place.position)
    val toPlace = assertNotNull(f.wayfinding.distanceAndBearingToPlace(place))
    assertEquals(
      f.wayfinding.computeStraightLineVector(placeX, placeY).distanceMeters,
      toPlace.distanceMeters,
    )

    // Walking onto the feature brings the distance down.
    val entity = f.uiState.survey.entities.first { it.id == SEEDED_ENTITY_ID }
    val (x, y) = f.uiState.survey.anchor.positionOf(assertNotNull(entity.position))
    f.wayfinding.updateUserGpsLocation(x, y)
    val after = assertNotNull(f.wayfinding.distanceAndBearingToEntity(SEEDED_ENTITY_ID))
    assertTrue(after.distanceMeters < toEntity.distanceMeters)
  }

  @Test
  fun geometryFields_ofSubmissions_resolveToTheirGeometry() {
    val f = MapViewModelFixture()
    f.wayfinding.updateUserGpsLocation(0.50f, 0.50f)
    val data = seededMapData()
    val geometry = data.submissionGeometries.first()
    val submission = data.allSubmissions.first { it.id == geometry.submissionId }
    val field =
      submission.fields.first {
        f.wayfinding.isSubmissionFieldGeometry(submission.id, it)
      }
    assertNotNull(f.wayfinding.distanceAndBearingToSubmissionField(submission.id, field))
    assertNotNull(f.wayfinding.resolveSubmissionTargetGeometry(submission.id))
    submission.fields
      .filterNot { f.wayfinding.isSubmissionFieldGeometry(submission.id, it) }
      .forEach { assertNull(f.wayfinding.distanceAndBearingToSubmissionField(submission.id, it)) }
  }

  @Test
  fun framingBounds_stopsFollowing_andBumpsTheEpochEachTime() {
    val f = MapViewModelFixture(FakeOfflineMapRepository(regionMode = OfflineRegionMode.SIMULATED))
    val bounds = LngLatBounds(west = 36.90, south = -0.45, east = 36.95, north = -0.40)
    f.viewModel.frameBounds(bounds)
    f.viewModel.frameBounds(bounds)
    assertEquals(2L, f.uiState.offline.framingEpoch)
    assertFalse(f.uiState.camera.isCameraFollowingUser)
    assertTrue(f.uiState.offline.canSaveMapAreas)

    f.viewModel.setOfflineAreaSelectionActive(false)
    assertFalse(f.uiState.offline.isSelectingOfflineArea)
  }
}
