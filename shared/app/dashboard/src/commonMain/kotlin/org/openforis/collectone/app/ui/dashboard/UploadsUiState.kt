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
package org.openforis.collectone.app.ui.dashboard

import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.MutationLogItem
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.UploadStatusCounts
import org.openforis.collectone.app.domain.model.UploadStatusFilter

/**
 * Screen state of the `Uploads` screen: its filters and the active survey's local changes waiting
 * to be sent or already sent, observed as an immutable snapshot.
 */
data class UploadsUiState(
  /** Active status filter chip on the `Uploads` screen, or `null` when all uploads are shown. */
  val selectedUploadStatusFilter: UploadStatusFilter? = null,
  /**
   * Entity the `Uploads` screen is filtered to (opened from a map feature's details), or `null`.
   */
  val uploadsEntityFilterId: String? = null,
  /**
   * The entity with [uploadsEntityFilterId], or `null` when there is no entity filter or the active
   * survey has no such entity.
   */
  val uploadsEntityFilter: GeospatialEntityItem? = null,
  /** Local mutation log of the active survey, in store order. */
  val mutations: List<MutationLogItem> = emptyList(),
  val allMutationsSorted: List<MutationLogItem> = emptyList(),
  /** Mutations shown on the `Uploads` screen after the status and entity filters, newest first. */
  val filteredUploadMutations: List<MutationLogItem> = emptyList(),
  /** Pending, in-progress, or failed mutations, newest first. */
  val outboxMutations: List<MutationLogItem> = emptyList(),
  val uploadedMutations: List<MutationLogItem> = emptyList(),
  /** IDs of map features with at least one not-yet-uploaded mutation. */
  val pendingUploadEntityIds: Set<String> = emptySet(),
  /** Active survey's map features keyed by ID, for compact feature indicators on upload cards. */
  val entitiesById: Map<String, GeospatialEntityItem> = emptyMap(),
  /** Active survey's map layers keyed by ID, for layer marker icons and colors on upload cards. */
  val mapLayersById: Map<String, MapLayerItem> = emptyMap(),
  /** Activity records (e.g. PDF receipts) recorded offline and waiting to upload on sync. */
  val pendingActivityRecordCount: Int = 0,
) {
  val outboxMutationCount: Int
    get() = outboxMutations.size

  val uploadedMutationCount: Int
    get() = uploadedMutations.size

  /** Count of mutations matching [filter] (and the entity filter) on the `Uploads` screen. */
  fun uploadCountForFilter(filter: UploadStatusFilter): Int = mutations.count {
    it.uploadStatusFilter == filter &&
      (uploadsEntityFilterId == null || it.entityId == uploadsEntityFilterId)
  }

  /** Number of local mutations (any upload state) recorded for the entity with [entityId]. */
  fun uploadCountForEntity(entityId: String): Int = mutations.count { it.entityId == entityId }

  /** Upload transaction counts (uploading, synced, failed) for the entity with [entityId]. */
  fun uploadStatusCountsForEntity(entityId: String): UploadStatusCounts =
    UploadStatusCounts.fromMutations(mutations.filter { it.entityId == entityId })

  /** Number of not-yet-uploaded transactions recorded for the entity with [entityId]. */
  fun pendingUploadCountForEntity(entityId: String): Int =
    uploadStatusCountsForEntity(entityId).pending

  /**
   * True when [submission] is stored on this device, i.e. it was recorded locally and appears in
   * the local mutation log. Other collectors' submissions are only fetched when online.
   */
  fun isSubmissionStoredOnDevice(submission: SubmissionPreviewItem): Boolean = mutations.any {
    it.submissionId == submission.id
  }
}

/** One-off outcomes of uploads actions that the app shell applies outside this slice. */
sealed interface UploadsEvent {
  /** The `Uploads` screen was requested; the shell closes the drawer and shows the sub-screen. */
  data object Opened : UploadsEvent

  data class Notice(val message: String) : UploadsEvent
}
