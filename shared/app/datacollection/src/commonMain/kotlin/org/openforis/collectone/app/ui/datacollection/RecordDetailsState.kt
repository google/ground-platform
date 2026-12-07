/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.ui.datacollection

import openforis.collectone.v1.forms.FormDef
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.FormSubmissionsGroup
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.StraightLineVector
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SubmissionViewer
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.domain.model.UploadStatusCounts
import org.openforis.collectone.app.ui.navigation.EntityDetailsPane

/**
 * State of a submission's document-style details view ([SubmissionFullDetailsCard]).
 * - [viewer]: the signed-in user, deciding what they see of the submission's contributor.
 * - [fieldWayfinding]: the distance and bearing (shown as a badge, e.g. `452 m • 321° NW`) to the
 *   submission's geometry answers, by field. Fields without a geometry have no entry.
 * - [isUploadedFromThisDevice]: whether the submission was created on this device and uploaded from
 *   it, as opposed to downloaded after another device uploaded it.
 */
data class SubmissionDetailsUiState(
  val submission: SubmissionPreviewItem,
  val viewer: SubmissionViewer,
  val fieldWayfinding: Map<SubmissionFieldEntry, StraightLineVector> = emptyMap(),
  val formDefs: List<FormDef> = emptyList(),
  val isUploadedFromThisDevice: Boolean = false,
) {
  /**
   * Whether the mobile details show the submission's sync status: always while it is uploading or
   * failed to upload (only this device's changes do), and once synced only for a submission this
   * device created and uploaded, not for one that came from another device.
   */
  val showsSyncStatus: Boolean
    get() = submission.syncStatus != SyncStatus.SYNCED || isUploadedFromThisDevice
}

/**
 * An organizer-defined data collection button for [form] on a map feature. Forms are `1:N` with
 * features, so [isEnabled] reflects whether the user may collect data in the survey and [form]
 * targets the feature's dataset ([DataCollectionUiState.isFormButtonEnabled]).
 */
data class FormLauncher(val form: FormPreviewItem, val isEnabled: Boolean)

/**
 * State of a map feature's details surface: the mobile bottom sheet card ([EntityBottomSheetCard])
 * and the panes the web dashboard's details card reuses ([EntityPropertiesPane],
 * [EntitySubmissionsPane]).
 * - [pane]: whether the properties or the submissions are showing.
 * - [openSubmission]: the submission of [entity] opened for inspection, if any.
 * - [submissionGroups]: [entity]'s submissions by form. On mobile while offline only the
 *   submissions stored on the device are listed.
 * - [formLaunchers]: the forms the user can collect for [entity] on the current platform.
 * - [notice]: the active survey notice, shown under the [formLaunchers].
 * - [isNavigating] and [wayfinding]: straight-line navigation to [entity] and the distance and
 *   bearing to it (shown as a badge), `null` when it has no location.
 * - [relatedRecords]: the records that property values of [entity] reference, by value.
 */
data class EntityDetailsUiState(
  val entity: GeospatialEntityItem,
  val viewer: SubmissionViewer,
  val layer: MapLayerItem? = null,
  val pane: EntityDetailsPane = EntityDetailsPane.PROPERTIES,
  val openSubmission: SubmissionDetailsUiState? = null,
  val submissionGroups: List<FormSubmissionsGroup> = emptyList(),
  val isOnline: Boolean = true,
  val unitSystem: MeasurementUnitSystem = MeasurementUnitSystem.METRIC,
  val formLaunchers: List<FormLauncher> = emptyList(),
  val notice: String? = null,
  val isNavigating: Boolean = false,
  val wayfinding: StraightLineVector? = null,
  val pendingUploadCount: Int = 0,
  val uploadStatusCounts: UploadStatusCounts = UploadStatusCounts(),
  val relatedRecords: Map<String, GeospatialEntityItem> = emptyMap(),
  val formDefs: List<FormDef> = emptyList(),
)

/**
 * Whether the entity's history shows instead of its properties: its list of submissions, or one of
 * them opened from that list.
 */
val EntityDetailsUiState.showsHistory: Boolean
  get() = pane == EntityDetailsPane.SUBMISSIONS || openSubmission != null

/**
 * The upload status of the [properties] of a map feature that its form [submissions] (newest first)
 * wrote, by property key: the status of the latest submission that answered the question behind the
 * property. Properties no stored submission wrote (imported or baseline values) have no entry.
 *
 * Upload state is stored per submission, not per property, so this is derived: a submission is
 * taken to have written the properties its answered questions are saved to (`entities:saveto` in
 * any of [formDefs]), or the properties named like those questions when they have no such binding.
 */
internal fun propertySyncStatuses(
  properties: Map<String, String>,
  submissions: List<SubmissionPreviewItem>,
  formDefs: List<FormDef>,
): Map<String, SyncStatus> {
  if (submissions.isEmpty()) return emptyMap()
  val propertyKeyByLowercase = properties.keys.associateBy { it.trim().lowercase() }
  val savedPropertiesByQuestion =
    formDefs
      .flatMap { formDef ->
        val model = formDef.model
        val fromBindings =
          model
            ?.bindings
            .orEmpty()
            .filter { it.entity_saveto.isNotBlank() }
            .map {
              it.field_path.trim().substringAfterLast('/').lowercase() to
                it.entity_saveto.trim().lowercase()
            }
        val fromMappings =
          model
            ?.entities
            .orEmpty()
            .flatMap { it.property_mappings }
            .filter { it.entity_property.isNotBlank() && it.source_field_path.isNotBlank() }
            .map {
              it.source_field_path.trim().substringAfterLast('/').lowercase() to
                it.entity_property.trim().lowercase()
            }
        fromBindings + fromMappings
      }
      .groupBy({ it.first }, { it.second })
  val statuses = mutableMapOf<String, SyncStatus>()
  submissions.forEach { submission ->
    submission.fields.forEach { field ->
      val fullName = field.questionName.trim().lowercase()
      val question = fullName.substringAfterLast('/')
      val written =
        savedPropertiesByQuestion[question]
          ?: if (fullName != question) listOf(fullName, question) else listOf(question)
      written.forEach { target ->
        val key = propertyKeyByLowercase[target]
        if (key != null && key !in statuses) statuses[key] = submission.syncStatus
      }
    }
  }
  return statuses
}

/** User intents of a map feature's details surface. */
interface EntityDetailsActions {
  /** Selects the map feature with [entityId] (a related record), or clears the selection. */
  fun selectEntity(entityId: String?)

  /** Expands the web dashboard's bottom data table on the dataset with [datasetId]. */
  fun showDatasetInTable(datasetId: String)

  fun toggleNavigationToEntity(entityId: String)

  /** Opens the `Uploads` screen filtered to the map feature with [entityId]. */
  fun openUploadsForEntity(entityId: String)

  /** Retries failed uploads. */
  fun retryFailedUploads() {}

  /** Shows the selected map feature's submissions in its details surface. */
  fun showEntitySubmissions()

  /** Shows the selected map feature's properties, closing its submissions or open submission. */
  fun showEntityProperties()

  /** Opens the submission with [submissionId] for inspection, or closes it when `null`. */
  fun selectSubmissionDetail(submissionId: String?)

  fun launchFormForEntity(entityId: String, formId: String)

  /** Cycles the simulated upload status of a map feature (workbench only; no-op elsewhere). */
  fun cycleEntitySyncStatus(entityId: String)

  /** Cycles the simulated upload status of a submission (workbench only; no-op elsewhere). */
  fun cycleSubmissionSyncStatus(submissionId: String)

  fun openEntityQrCode(entityId: String)

  /** Generates the map feature's PDF and opens the Share PDF sheet. */
  fun shareEntityPdf(entityId: String)

  /** Generates the submission's PDF and opens the Share PDF sheet. */
  fun shareSubmissionPdf(submissionId: String)

  /** Generates the submission's PDF and opens it in the device's PDF viewer. */
  fun viewSubmissionPdf(submissionId: String)
}
