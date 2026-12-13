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

import org.openforis.collectone.core.sync.EntityFieldMask
import org.openforis.collectone.proto.survey.SurveyDef

// The entity field masks a GrpcSyncDataSource requests per survey when it lazy-loads entity
// properties.

/**
 * Computes the lightweight entity sync field mask for [surveyDef]: metadata, geometry, core
 * workflow/sample-plot keys, plus key/label and concept-linked properties needed by Impact.
 */
internal fun GrpcSyncDataSource.entityFieldMaskFor(surveyDef: SurveyDef): List<String> {
  val extras = buildList {
    surveyDef.entity_datasets.forEach { ds ->
      if (ds.key_property.isNotBlank()) add(ds.key_property)
      if (ds.label_property.isNotBlank()) add(ds.label_property)
      ds.properties.forEach { prop ->
        if (prop.concept_ref != null && prop.name.isNotBlank()) {
          add(prop.name)
          if (prop.label.isNotBlank()) add(prop.label)
        }
      }
    }
  }
  return EntityFieldMask.forLightweightSync(extras)
}

internal fun GrpcSyncDataSource.cacheEntityFieldMasks(revisions: List<SurveyRevisions>) {
  revisions.forEach { rev ->
    rev.saved.survey?.let { surveyDef ->
      entityFieldMasksBySurvey[surveyDef.survey_id] = entityFieldMaskFor(surveyDef)
    }
  }
}

internal fun GrpcSyncDataSource.entityFieldMaskForSurvey(surveyId: String): List<String> =
  if (lazyLoadEntityProperties) {
    entityFieldMasksBySurvey[surveyId] ?: EntityFieldMask.forLightweightSync()
  } else {
    emptyList()
  }
