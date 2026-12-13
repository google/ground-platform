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
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.survey.QuotaLimits
import org.openforis.collectone.proto.survey.SurveyDef

// The quota checks of a data mutation: new entities per dataset and created in the field, and new
// submissions.

/** Quotas on creating entity [upsert]: polygon vertices, and per-kind entity counts. */
internal fun DataMutationApplier.checkNewEntityQuotas(em: EntityMutation, upsert: EntityRecord) {
  val survey = tx.survey(surveyId)
  val limits = tx.resolveEffectiveQuota(survey, survey?.organization_id)
  val shapeVertices = GeometryProtos.of(upsert)?.let(GeometryProtos::polygonVertexCount) ?: 0
  if (limits.max_area_vertices > 0 && shapeVertices > limits.max_area_vertices) {
    throw quotaExceeded(
      "Polygon vertex quota exceeded: entity \"${upsert.entity_id}\" has $shapeVertices " +
        "vertices, exceeding maximum of ${limits.max_area_vertices}"
    )
  }
  if (upsert.is_field_created) {
    checkFieldCreatedEntityQuota(limits)
  } else {
    checkDatasetEntityQuota(em.dataset_id.ifBlank { upsert.dataset_id }, survey, limits)
  }
}

/** Field-created ("ad-hoc") entities are limited per user. */
internal fun DataMutationApplier.checkFieldCreatedEntityQuota(limits: QuotaLimits) {
  val userId = creator.orEmpty()
  val userAdhoc =
    allEntities().values.count {
      !it.is_deleted &&
        it.is_field_created &&
        (userId.isBlank() || it.audit_info?.created_by == userId)
    }
  if (limits.max_adhoc_entities_per_user > 0 && userAdhoc >= limits.max_adhoc_entities_per_user) {
    throw quotaExceeded(
      "Ad-hoc entity quota exceeded: maximum ad-hoc entities per user reached " +
        "(${limits.max_adhoc_entities_per_user})"
    )
  }
}

/** Entities of generated (sampled) datasets and of predefined datasets have separate limits. */
internal fun DataMutationApplier.checkDatasetEntityQuota(
  datasetId: String,
  survey: SurveyDef?,
  limits: QuotaLimits,
) {
  val generatedDatasetIds =
    survey?.entity_datasets.orEmpty().filter { it.sampling != null }.map { it.id }.toSet()
  val all = allEntities().values.filter { !it.is_deleted && !it.is_field_created }
  if (datasetId in generatedDatasetIds) {
    val generatedCount = all.count { it.dataset_id in generatedDatasetIds }
    if (limits.max_generated_entities > 0 && generatedCount >= limits.max_generated_entities) {
      throw quotaExceeded(
        "Generated entity quota exceeded: maximum generated entities reached " +
          "(${limits.max_generated_entities})"
      )
    }
  } else {
    val predefined = all.count { it.dataset_id !in generatedDatasetIds }
    if (limits.max_predefined_entities > 0 && predefined >= limits.max_predefined_entities) {
      throw quotaExceeded(
        "Predefined entity quota exceeded: maximum predefined entities reached " +
          "(${limits.max_predefined_entities})"
      )
    }
  }
}

/** Submissions about one entity are limited per user. */
internal fun DataMutationApplier.checkNewSubmissionQuota(upsert: SubmissionRecord) {
  if (upsert.entity_id.isBlank()) return
  val survey = tx.survey(surveyId)
  val limits = tx.resolveEffectiveQuota(survey, survey?.organization_id)
  val userId = creator ?: upsert.collector_email
  val allSubmissions = tx.submissions(surveyId).associateBy { it.submission_id } + submissions
  val countForEntityAndUser =
    allSubmissions.values.count {
      !it.is_deleted &&
        it.entity_id == upsert.entity_id &&
        (userId.isBlank() || it.audit_info?.created_by == userId || it.collector_email == userId)
    }
  if (
    limits.max_submissions_per_entity_per_user > 0 &&
      countForEntityAndUser >= limits.max_submissions_per_entity_per_user
  ) {
    throw quotaExceeded(
      "Submission quota exceeded: maximum submissions per entity per user reached " +
        "(${limits.max_submissions_per_entity_per_user})"
    )
  }
}
