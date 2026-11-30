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
package org.openforis.collectone.v2.app.domain.usecase

import org.openforis.collectone.v2.app.domain.exporter.RecordReport
import org.openforis.collectone.v2.app.domain.exporter.RecordReportExporter
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.v2.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.v2.app.domain.model.relatedEntityForPropertyValue
import org.openforis.collectone.v2.app.domain.repository.ConnectivityRepository

/**
 * Builds the printable reports of map features and submissions with [exporter], deciding from the
 * device's [connectivity] whose submissions a map feature's report lists.
 */
class GenerateRecordReportUseCase(
  private val exporter: RecordReportExporter,
  private val connectivity: ConnectivityRepository,
) {
  /**
   * The report of the map feature [entityId] among [entities], or `null` for an unknown ID.
   * Offline, unless [ignoreOffline], it lists only the submissions of the collector signed in as
   * [collectorEmail]; see [entityForReport]. Property values that reference another of [entities]
   * are printed with that record's label.
   */
  suspend fun entityReport(
    entityId: String,
    entities: List<GeospatialEntityItem>,
    collectorEmail: String,
    surveyTitle: String,
    unitSystem: MeasurementUnitSystem,
    ignoreOffline: Boolean = false,
  ): RecordReport? {
    val effectiveEntity =
      entityForReport(
        entities = entities,
        entityId = entityId,
        collectorEmail = collectorEmail,
        includeOthersSubmissions = ignoreOffline || connectivity.isOnline(),
      ) ?: return null
    return exporter.entityReport(
      entity = effectiveEntity,
      surveyTitle = surveyTitle,
      unitSystem = unitSystem,
      relatedLabelFor = { value ->
        entities.relatedEntityForPropertyValue(effectiveEntity, value)?.label
      },
    )
  }

  /**
   * The report of [submission], with the map feature among [entities] it was recorded for, if any.
   * It is built from [submission] as given, whether the device is online or not.
   */
  suspend fun submissionReport(
    submission: SubmissionPreviewItem,
    surveyTitle: String,
    entities: List<GeospatialEntityItem>,
  ): RecordReport =
    exporter.submissionReport(
      submission = submission,
      surveyTitle = surveyTitle,
      entity = entities.firstOrNull { it.id == submission.entityId },
    )
}

/**
 * The map feature [entityId] among [entities] as a report prints it, or `null` for an unknown ID.
 * Without [includeOthersSubmissions] (offline on mobile) it keeps only the submissions recorded by
 * [collectorEmail], so stale or peer-restricted records on the device are never printed from local
 * data; a blank [collectorEmail] keeps none.
 */
fun entityForReport(
  entities: List<GeospatialEntityItem>,
  entityId: String,
  collectorEmail: String,
  includeOthersSubmissions: Boolean,
): GeospatialEntityItem? {
  val entity = entities.firstOrNull { it.id == entityId } ?: return null
  if (includeOthersSubmissions) return entity
  return entity.copy(
    submissions =
      entity.submissions.filter { sub ->
        collectorEmail.isNotBlank() && sub.collectorEmail.equals(collectorEmail, ignoreCase = true)
      }
  )
}
