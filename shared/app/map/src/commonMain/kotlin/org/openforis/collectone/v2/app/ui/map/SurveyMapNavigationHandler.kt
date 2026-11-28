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
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.NavigationTargetKind
import org.openforis.collectone.v2.app.domain.model.StraightLineVector
import org.openforis.collectone.v2.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.v2.app.domain.model.SubmissionGeometryPolygon
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_map_navigation_standalone_field_log
import org.openforis.collectone.v2.app.resources.app_map_navigation_started
import org.openforis.collectone.v2.app.resources.app_map_navigation_started_submission
import org.openforis.collectone.v2.app.ui.map.SurveyMapState.Companion.ARRIVAL_METERS
import org.openforis.collectone.v2.app.ui.text.UiText
import org.openforis.collectone.v2.app.ui.text.coordinatesText
import org.openforis.collectone.v2.app.ui.text.nameText
import org.openforis.collectone.v2.app.ui.text.toUiText

/**
 * Straight-line navigation to a map feature, submission, or place, and the distance badges shown
 * for them.
 */
internal class SurveyMapNavigationHandler(
  private val core: SurveyMapState,
  private val parts: SurveyMapParts,
) : SurveyMapNavigationActions, WayfindingBadges {
  private val data
    get() = core.data

  private val mutableEvents
    get() = core.mutableEvents

  private val session
    get() = core.session

  private val uiStateBuilder
    get() = core.uiStateBuilder

  private val wayfinding
    get() = core.wayfinding

  private fun showLayerOf(entity: GeospatialEntityItem?) = parts.layers.showLayerOf(entity)

  private fun updateUserGpsLocation(
    newNormalizedX: Float,
    newNormalizedY: Float,
    coordinatesLabel: String? = null,
  ) = parts.gps.updateUserGpsLocation(newNormalizedX, newNormalizedY, coordinatesLabel)

  // --- Straight-line wayfinding ---

  /** The straight-line vector from the user's GPS position to a normalized map point. */
  fun computeStraightLineVector(targetNormalizedX: Float, targetNormalizedY: Float) =
    wayfinding.vectorTo(data.value, session.value, targetNormalizedX, targetNormalizedY)

  /** Normalized target coordinates and optional geometry polygon of [submissionId]. */
  fun resolveSubmissionTargetGeometry(
    submissionId: String
  ): Triple<Float, Float, SubmissionGeometryPolygon?>? =
    wayfinding.submissionTargetGeometry(data.value, submissionId)

  override fun distanceAndBearingToEntity(entityId: String): StraightLineVector? =
    wayfinding.toEntity(data.value, session.value, entityId)

  fun distanceAndBearingToSubmission(submissionId: String): StraightLineVector? =
    wayfinding.toSubmission(data.value, session.value, submissionId)

  override fun distanceAndBearingToPlace(place: SurveyPlaceItem): StraightLineVector? =
    wayfinding.toPlace(data.value, session.value, place)

  /** True if [field] in [submissionId] is a geometry question. */
  fun isSubmissionFieldGeometry(submissionId: String, field: SubmissionFieldEntry): Boolean =
    wayfinding.isGeometryField(data.value, submissionId, field)

  override fun distanceAndBearingToSubmissionField(
    submissionId: String,
    field: SubmissionFieldEntry,
  ): StraightLineVector? =
    wayfinding.toSubmissionField(data.value, session.value, submissionId, field)

  override fun startNavigationToEntity(entityId: String) {
    val entity = data.value.entities.firstOrNull { it.id == entityId } ?: return
    showLayerOf(entity)
    session.update {
      it.navigatingTo(NavigationTargetKind.ENTITY, entity.id, selectedEntityId = entity.id)
    }
    val badge = wayfindingNoticeBadge(distanceAndBearingToEntity(entity.id))
    mutableEvents.tryEmit(
      SurveyMapEvent.NavigationStarted(
        submissionId = null,
        notice = Res.string.app_map_navigation_started.toUiText(entity.label, badge),
      )
    )
  }

  /**
   * Navigates to [submissionId] and selects its map feature (a standalone submission selects none).
   * The notice names the feature, or the submission's coordinates, or calls it a standalone field
   * log.
   */
  override fun startNavigationToSubmission(submissionId: String) {
    val current = data.value
    val sub = current.allSubmissions.firstOrNull { it.id == submissionId } ?: return
    val parentEntity = current.entities.firstOrNull { it.id == sub.entityId }
    showLayerOf(parentEntity)
    session.update {
      it.navigatingTo(NavigationTargetKind.SUBMISSION, sub.id, selectedEntityId = parentEntity?.id)
    }
    val badge = wayfindingNoticeBadge(distanceAndBearingToSubmission(sub.id))
    // Feature labels may carry a " • detail" suffix that doesn't belong in the notice.
    val context: UiText =
      parentEntity?.label?.substringBefore(" •")?.let(UiText::Plain)
        ?: sub.location?.let(::coordinatesText)
        ?: Res.string.app_map_navigation_standalone_field_log.toUiText()
    mutableEvents.tryEmit(
      SurveyMapEvent.NavigationStarted(
        submissionId = sub.id,
        notice =
          Res.string.app_map_navigation_started_submission.toUiText(sub.formTitle, context, badge),
      )
    )
  }

  override fun startNavigationToPlace(place: SurveyPlaceItem) {
    session.update {
      it.navigatingTo(NavigationTargetKind.PLACE, place.id, selectedEntityId = null, place = place)
    }
    val badge = wayfindingNoticeBadge(distanceAndBearingToPlace(place))
    mutableEvents.tryEmit(
      SurveyMapEvent.NavigationStarted(
        submissionId = null,
        notice = Res.string.app_map_navigation_started.toUiText(place.nameText(), badge),
      )
    )
  }

  override fun toggleNavigationToEntity(entityId: String) {
    if (session.value.isNavigatingTo(NavigationTargetKind.ENTITY, entityId)) stopNavigation()
    else startNavigationToEntity(entityId)
  }

  override fun toggleNavigationToSubmission(submissionId: String) {
    if (session.value.isNavigatingTo(NavigationTargetKind.SUBMISSION, submissionId)) {
      stopNavigation()
    } else {
      startNavigationToSubmission(submissionId)
    }
  }

  override fun stopNavigation() {
    session.update {
      it.copy(navigationTargetKind = null, navigationTargetId = null, navigationTargetPlace = null)
    }
    mutableEvents.tryEmit(SurveyMapEvent.NavigationStopped)
  }

  /**
   * Moves the simulated GPS location [stepFraction] (clamped to 10–100%) of the way to the
   * navigation target, snapping onto it once within [ARRIVAL_METERS]. Does nothing when not
   * navigating.
   */
  override fun stepUserTowardNavigationTarget(stepFraction: Float) {
    val s = session.value
    val nav = uiStateBuilder.activeNavigation(data.value, s) ?: return
    val targetX = nav.vector.toNormalizedX
    val targetY = nav.vector.toNormalizedY
    val fraction = stepFraction.coerceIn(0.10f, 1.0f)
    val arrived = nav.vector.distanceMeters <= ARRIVAL_METERS
    val nextX =
      if (arrived) targetX else s.userGpsNormalizedX + (targetX - s.userGpsNormalizedX) * fraction
    val nextY =
      if (arrived) targetY else s.userGpsNormalizedY + (targetY - s.userGpsNormalizedY) * fraction
    updateUserGpsLocation(nextX, nextY)
  }
}
