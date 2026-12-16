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
package org.openforis.collectone.server.service

import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.survey.MapConfig
import org.openforis.collectone.proto.survey.SurveyArea
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.proto.userdata.SurveySeed
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.data.CollectOneStoreWriter
import org.openforis.collectone.server.messaging.SurveyTopicNotifier

/**
 * Gives the sample surveys of an already loaded database the survey areas (and relocated sample
 * features) the seed gained later.
 *
 * Clients derive a survey's coordinates from its area, so sample surveys stored before their area
 * was added to the seed would show none. For every survey in the seed with a
 * `map_config.survey_area`, [run] sets that area on the stored survey only when neither its saved
 * revision nor its working copy has one, and relocates any pre-relocation sample entities or
 * submissions whose coordinates still lie outside that seed area: it never replaces an area someone
 * chose, ignores surveys that aren't stored or were purged, and does nothing on later runs. Each
 * backfilled survey gets the next shared `record_version` (saved revision, working copy, and ACL)
 * so downloaded copies refresh, as after any other survey write.
 */
internal class SeedSurveyAreaBackfill(
  private val store: CollectOneStore,
  private val topicNotifier: SurveyTopicNotifier,
) {
  /** Backfills the survey areas of [seed]'s surveys; returns the IDs of the surveys it changed. */
  suspend fun run(seed: UserDataSeed): List<String> {
    val candidateSeeds = seed.surveys.filter { it.survey?.map_config?.survey_area != null }
    if (candidateSeeds.isEmpty()) return emptyList()
    val backfilled =
      store
        .write { tx ->
          candidateSeeds.mapNotNull { surveySeed -> tx.backfill(surveySeed) }
        }
        .value
    for ((surveyId, recordVersion) in backfilled) {
      topicNotifier.notifySurveyDefChanged(surveyId, recordVersion)
    }
    return backfilled.map { it.first }
  }

  private data class BackfillCandidate(
    val surveyId: String,
    val saved: SurveyDef,
    val workingCopy: SurveyDef?,
    val area: SurveyArea,
    val missingArea: Boolean,
  )

  /**
   * Sets `survey_area` (and relocates pre-relocation seed features) on [surveySeed]'s survey if
   * needed; returns its new record version if it changed anything.
   */
  private fun CollectOneStoreWriter.backfill(surveySeed: SurveySeed): Pair<String, Long>? {
    val candidate = resolveBackfillCandidate(surveySeed) ?: return null
    val relocatedEntities =
      relocateSeedEntities(candidate.surveyId, surveySeed.entities, candidate.area)
    val relocatedSubmissions = relocateSeedSubmissions(candidate.surveyId, surveySeed.submissions)
    return if (candidate.missingArea || relocatedEntities || relocatedSubmissions) {
      applySurveyAreaBackfill(candidate)
    } else {
      null
    }
  }

  private fun CollectOneStoreWriter.resolveBackfillCandidate(
    surveySeed: SurveySeed
  ): BackfillCandidate? {
    val seedSurvey = surveySeed.survey
    val area = seedSurvey?.map_config?.survey_area
    val saved =
      if (seedSurvey != null && area != null) {
        survey(seedSurvey.survey_id)?.takeIf { it.state != SurveyState.SURVEY_STATE_DELETED }
      } else {
        null
      }
    if (seedSurvey == null || area == null || saved == null) return null
    val workingCopy = workingCopy(seedSurvey.survey_id)
    val missingArea = !saved.hasSurveyArea && workingCopy?.hasSurveyArea != true
    val matchesSeedArea = missingArea || saved.map_config?.survey_area == area
    return if (matchesSeedArea) {
      BackfillCandidate(seedSurvey.survey_id, saved, workingCopy, area, missingArea)
    } else {
      null
    }
  }

  private fun CollectOneStoreWriter.relocateSeedEntities(
    surveyId: String,
    seedEntities: List<EntityRecord>,
    area: SurveyArea,
  ): Boolean {
    var relocated = false
    for (seedEntity in seedEntities) {
      val storedEntity = entity(surveyId, seedEntity.entity_id)
      if (storedEntity != null && shouldRelocateEntity(storedEntity, seedEntity, area)) {
        putEntity(seedEntity.copy(revision = storedEntity.revision + 1L))
        relocated = true
      }
    }
    return relocated
  }

  private fun shouldRelocateEntity(
    storedEntity: EntityRecord,
    seedEntity: EntityRecord,
    area: SurveyArea,
  ): Boolean {
    if (storedEntity.is_deleted || storedEntity.geometry == seedEntity.geometry) return false
    return !isInsideArea(storedEntity, area) && isInsideArea(seedEntity, area)
  }

  private fun CollectOneStoreWriter.relocateSeedSubmissions(
    surveyId: String,
    seedSubmissions: List<SubmissionRecord>,
  ): Boolean {
    var relocated = false
    for (seedSub in seedSubmissions) {
      val storedSub = submission(surveyId, seedSub.submission_id)
      if (storedSub != null && shouldRelocateSubmission(storedSub, seedSub)) {
        putSubmission(seedSub.copy(revision = storedSub.revision + 1L))
        relocated = true
      }
    }
    return relocated
  }

  private fun shouldRelocateSubmission(
    storedSub: SubmissionRecord,
    seedSub: SubmissionRecord,
  ): Boolean =
    !storedSub.is_deleted && seedSub.location != null && storedSub.location != seedSub.location

  private fun CollectOneStoreWriter.applySurveyAreaBackfill(
    candidate: BackfillCandidate
  ): Pair<String, Long> {
    val recordVersion = nextSurveyRecordVersion(candidate.surveyId)
    val updatedSaved =
      (if (candidate.missingArea) candidate.saved.withSurveyArea(candidate.area)
        else candidate.saved)
        .copy(record_version = recordVersion)
    putSurvey(updatedSaved)
    candidate.workingCopy?.let {
      putWorkingCopy(
        candidate.surveyId,
        (if (candidate.missingArea) it.withSurveyArea(candidate.area) else it).copy(
          record_version = recordVersion
        ),
      )
    }
    acl(candidate.surveyId)?.let { putAcl(it.copy(record_version = recordVersion)) }
    return candidate.surveyId to recordVersion
  }

  private fun isInsideArea(entity: EntityRecord, area: SurveyArea): Boolean {
    val pos = GeometryProtos.of(entity)?.let(GeometryProtos::representativePosition) ?: return false
    val rings =
      area.boundary
        ?.let {
          it.polygon?.rings.orEmpty() +
            it.multi_polygon?.polygons.orEmpty().flatMap { poly -> poly.rings }
        }
        .orEmpty()
    val positions = rings.flatMap { it.positions }
    if (positions.isEmpty()) return false
    val minLat = positions.minOf { it.latitude }
    val maxLat = positions.maxOf { it.latitude }
    val minLng = positions.minOf { it.longitude }
    val maxLng = positions.maxOf { it.longitude }
    return pos.latitude in minLat..maxLat && pos.longitude in minLng..maxLng
  }

  private val SurveyDef.hasSurveyArea: Boolean
    get() =
      map_config?.survey_area?.boundary?.let(GeometryProtos::vertexCount)?.let { it > 0 } == true

  private fun SurveyDef.withSurveyArea(area: SurveyArea): SurveyDef =
    copy(map_config = (map_config ?: MapConfig()).copy(survey_area = area))
}
