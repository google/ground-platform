/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.app.data.sync

import openforis.collectone.v1.data.EntityRecord
import openforis.collectone.v1.data.SubmissionRecord
import org.openforis.collectone.v2.app.data.datasource.local.store.LocalStoreTransaction
import org.openforis.collectone.v2.app.data.mapper.ProtoRecordMapper
import org.openforis.collectone.v2.app.data.mapper.survey.ProtoSurveyMapper
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.SubmissionGeometryPolygon
import org.openforis.collectone.v2.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.v2.app.domain.model.thumbnail.SurveyThumbnailGenerator

/**
 * Projects entity and submission records (with `is_deleted` tombstones) into the survey's domain
 * collections, linking submissions to their map features.
 */
internal fun LocalStoreTransaction.projectEntityAndSubmissionDeltas(
  surveyId: String,
  entDeltas: List<EntityRecord>,
  subDeltas: List<SubmissionRecord>,
) {
  val existingEntities = entities(surveyId)
  val allSubmissionsById = LinkedHashMap<String, SubmissionPreviewItem>()
  existingEntities.flatMap { it.submissions }.forEach { allSubmissionsById[it.id] = it }
  standaloneSubmissions(surveyId).forEach { allSubmissionsById[it.id] = it }

  val allGeomsById = LinkedHashMap<String, SubmissionGeometryPolygon>()
  submissionGeometries(surveyId).forEach { allGeomsById[it.id] = it }

  applySubmissionDeltas(subDeltas, allSubmissionsById, allGeomsById)

  val linkedSubsByEntityId =
    allSubmissionsById.values.filter { it.entityId.isNotBlank() }.groupBy { it.entityId }
  val standaloneList = allSubmissionsById.values.filter { it.entityId.isBlank() }

  val entityMap = LinkedHashMap<String, GeospatialEntityItem>()
  existingEntities.forEach { ent ->
    entityMap[ent.id] = ent.copy(submissions = linkedSubsByEntityId[ent.id].orEmpty())
  }

  val generatedDatasetIds = ProtoSurveyMapper.generatedDatasetIds(surveyBase(surveyId)?.saved)
  applyEntityDeltas(entDeltas, entityMap, linkedSubsByEntityId, generatedDatasetIds)

  val updatedEntities = entityMap.values.toList()
  putEntities(surveyId, updatedEntities)
  putStandaloneSubmissions(surveyId, standaloneList)
  putSubmissionGeometries(surveyId, allGeomsById.values.toList())
  if (entDeltas.isNotEmpty()) {
    refreshSurveyAfterEntityDeltas(surveyId, updatedEntities)
  }
}

private fun applySubmissionDeltas(
  subDeltas: List<SubmissionRecord>,
  allSubmissionsById: MutableMap<String, SubmissionPreviewItem>,
  allGeomsById: MutableMap<String, SubmissionGeometryPolygon>,
) {
  for (subProto in subDeltas) {
    if (subProto.is_deleted) {
      allSubmissionsById.remove(subProto.submission_id)
      val toRemoveGeoms =
        allGeomsById.values.filter { it.submissionId == subProto.submission_id }.map { it.id }
      toRemoveGeoms.forEach { allGeomsById.remove(it) }
    } else {
      allSubmissionsById[subProto.submission_id] = ProtoRecordMapper.submissionFromProto(subProto)
      subProto.geometry_polygons.forEach { polyProto ->
        val poly = ProtoRecordMapper.geometryPolygonFromProto(polyProto, subProto.survey_id)
        if (poly != null) allGeomsById[poly.id] = poly
      }
    }
  }
}

private fun applyEntityDeltas(
  entDeltas: List<EntityRecord>,
  entityMap: MutableMap<String, GeospatialEntityItem>,
  linkedSubsByEntityId: Map<String, List<SubmissionPreviewItem>>,
  generatedDatasetIds: Set<String>,
) {
  for (entProto in entDeltas) {
    if (entProto.is_deleted) {
      entityMap.remove(entProto.entity_id)
    } else {
      val subs = linkedSubsByEntityId[entProto.entity_id].orEmpty()
      entityMap[entProto.entity_id] =
        ProtoRecordMapper.entityFromProto(
          entProto,
          subs,
          isGenerated = entProto.dataset_id in generatedDatasetIds,
        )
    }
  }
}

private fun LocalStoreTransaction.refreshSurveyAfterEntityDeltas(
  surveyId: String,
  updatedEntities: List<GeospatialEntityItem>,
) {
  val currentLayers = mapLayers(surveyId)
  updateSurvey(surveyId) { existing ->
    val geoCount = updatedEntities.count { it.geometry != null }
    existing.copy(
      entityCount =
        if (existing.entityCount == 0 || existing.isDownloaded) geoCount else existing.entityCount,
      thumbnail =
        SurveyThumbnailGenerator.fromRuntime(
          surveyId = surveyId,
          surveyArea = existing.surveyArea,
          mapLayers = currentLayers,
          entities = updatedEntities,
          tileUrlTemplate = existing.thumbnail.tileUrlTemplate,
        ),
    )
  }
}
