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

import org.openforis.collectone.v2.app.domain.model.StraightLineVector
import org.openforis.collectone.v2.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.v2.app.domain.model.SubmissionGeometryPolygon
import org.openforis.collectone.v2.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.v2.app.domain.usecase.ComputeWayfindingNavigationUseCase
import org.openforis.collectone.v2.app.domain.usecase.WayfindingOrigin
import org.openforis.collectone.v2.map.LatLng

/**
 * Straight-line distance and bearing from the user's GPS position to map features, submissions,
 * their geometry questions, and places, for the wayfinding badges and navigation notices.
 *
 * Stateless: every call reads the user's position from [session] and the targets from [data], so
 * the answers always match the snapshot the caller has, and asks [computeWayfindingNavigation] for
 * the vector. Distances are in [SurveyMapData.unitSystem].
 */
internal class SurveyMapWayfinding(
  private val computeWayfindingNavigation: ComputeWayfindingNavigationUseCase
) {
  /** Where vectors start: the user's position in [session], in [data]'s frame and units. */
  private fun origin(data: SurveyMapData, session: SurveyMapSession) =
    WayfindingOrigin(
      hasLocation = session.location.hasLocation,
      latLng = session.location.latLngOrNull(),
      normalizedX = session.userGpsNormalizedX,
      normalizedY = session.userGpsNormalizedY,
      anchor = data.anchor,
      unitSystem = data.unitSystem,
    )

  fun vectorTo(
    data: SurveyMapData,
    session: SurveyMapSession,
    targetNormalizedX: Float,
    targetNormalizedY: Float,
    targetLatLng: LatLng? = null,
  ): StraightLineVector =
    computeWayfindingNavigation.vectorFrom(
      origin(data, session),
      targetNormalizedX,
      targetNormalizedY,
      targetLatLng,
    )

  /** Normalized target coordinates and optional geometry polygon of [submissionId]. */
  fun submissionTargetGeometry(
    data: SurveyMapData,
    submissionId: String,
  ): Triple<Float, Float, SubmissionGeometryPolygon?>? =
    computeWayfindingNavigation.resolveSubmissionTargetGeometry(
      submissionId = submissionId,
      allSubmissions = data.allSubmissions,
      submissionGeometries = data.submissionGeometries,
      entities = data.entities,
      anchor = data.anchor,
    )

  /**
   * `null` when the device has no known location, or for an unknown feature / one without a
   * position.
   */
  fun toEntity(
    data: SurveyMapData,
    session: SurveyMapSession,
    entityId: String,
  ): StraightLineVector? =
    computeWayfindingNavigation.vectorToEntity(origin(data, session), entityId, data.entities)

  fun toSubmission(
    data: SurveyMapData,
    session: SurveyMapSession,
    submissionId: String,
  ): StraightLineVector? =
    computeWayfindingNavigation.vectorToSubmission(
      origin(data, session),
      submissionId,
      data.allSubmissions,
      data.submissionGeometries,
      data.entities,
    )

  fun toPlace(
    data: SurveyMapData,
    session: SurveyMapSession,
    place: SurveyPlaceItem,
  ): StraightLineVector? = computeWayfindingNavigation.vectorToPlace(origin(data, session), place)

  fun isGeometryField(
    data: SurveyMapData,
    submissionId: String,
    field: SubmissionFieldEntry,
  ): Boolean =
    computeWayfindingNavigation.isSubmissionFieldGeometry(
      submissionId = submissionId,
      field = field,
      submissionGeometries = data.submissionGeometries,
    )

  /** To geometry question [field] of [submissionId]; see the use case. */
  fun toSubmissionField(
    data: SurveyMapData,
    session: SurveyMapSession,
    submissionId: String,
    field: SubmissionFieldEntry,
  ): StraightLineVector? =
    computeWayfindingNavigation.vectorToSubmissionField(
      origin(data, session),
      submissionId,
      field,
      data.allSubmissions,
      data.submissionGeometries,
      data.entities,
    )
}
