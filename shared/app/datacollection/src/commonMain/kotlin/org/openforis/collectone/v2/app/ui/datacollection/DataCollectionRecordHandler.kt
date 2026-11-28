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
package org.openforis.collectone.v2.app.ui.datacollection

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.core.forms.ui.FormWizardController

/** The selected map feature and submission. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DataCollectionRecordHandler(private val core: DataCollectionState) :
  DataCollectionRecordActions {
  private fun emit(event: DataCollectionEvent) = core.emit(event)

  private val session
    get() = core.session

  private fun setController(controller: FormWizardController?) = core.setController(controller)

  private val ui
    get() = core.ui

  /**
   * A different survey became active: drops the selected record, the open form, and the forms
   * sheet, which were scoped to the previous survey.
   */
  fun onSurveyActivated() {
    setController(null)
    session.update {
      it.copy(
        selectedEntityId = null,
        selectedSubmissionId = null,
        activeEntityId = null,
        activeFormId = null,
        isAvailableFormsSheetOpen = false,
        pendingConsentLaunch = null,
      )
    }
    emit(DataCollectionEvent.EntityHighlighted(null))
    emit(DataCollectionEvent.EntityBottomSheetExpanded(false))
  }

  /**
   * Follows a map feature selected (or cleared) on the map, in a list, or by a cluster / place /
   * layer change: it becomes the selected record and any open submission closes.
   */
  fun onEntitySelected(entityId: String?) {
    session.update { it.copy(selectedEntityId = entityId, selectedSubmissionId = null) }
  }

  /** Follows straight-line navigation starting toward [entityId] and / or [submissionId]. */
  fun onNavigationStarted(entityId: String?, submissionId: String?) {
    session.update { it.copy(selectedEntityId = entityId, selectedSubmissionId = submissionId) }
  }

  // --- Selected record ---

  override fun selectSubmissionDetail(submissionId: String?) {
    if (submissionId == null) {
      session.update { it.copy(selectedSubmissionId = null) }
      return
    }
    val parentEntity = ui.entities.firstOrNull { e -> e.submissions.any { it.id == submissionId } }
    // Opening a submission of another map feature (e.g. from `Uploads`) frames that feature.
    val framesOtherEntity = parentEntity != null && parentEntity.id != ui.selectedEntityId
    session.update {
      it.copy(selectedSubmissionId = submissionId, selectedEntityId = parentEntity?.id)
    }
    emit(DataCollectionEvent.EntityBottomSheetExpanded(true))
    emit(
      DataCollectionEvent.SubmissionOpened(
        tableDatasetId = if (framesOtherEntity) parentEntity.datasetId else null
      )
    )
    emit(DataCollectionEvent.EntityHighlighted(parentEntity?.id, frameAgain = framesOtherEntity))
  }

  override fun selectSubmissionGeometry(geometryId: String) {
    val geom = ui.submissionGeometries.firstOrNull { it.id == geometryId } ?: return
    val entityId = geom.entityId.takeIf { it.isNotBlank() }
    session.update {
      it.copy(selectedEntityId = entityId, selectedSubmissionId = geom.submissionId)
    }
    emit(DataCollectionEvent.PlaceSelectionCleared)
    emit(DataCollectionEvent.EntityHighlighted(entityId))
    emit(DataCollectionEvent.EntityBottomSheetExpanded(true))
    emit(DataCollectionEvent.LayersSheetClosed)
  }

  override fun returnToBottomSheetList() {
    session.update { it.copy(selectedEntityId = null, selectedSubmissionId = null) }
    emit(DataCollectionEvent.EntityHighlighted(null))
    emit(DataCollectionEvent.DetailsReturnedToProperties)
    emit(DataCollectionEvent.EntityBottomSheetExpanded(true))
    emit(DataCollectionEvent.ListShown)
    emit(DataCollectionEvent.LayersSheetClosed)
  }

  override fun showEntityProperties() {
    session.update { it.copy(selectedSubmissionId = null) }
    emit(DataCollectionEvent.DetailsReturnedToProperties)
  }

  override fun clearSelection() {
    session.update { it.copy(selectedEntityId = null, selectedSubmissionId = null) }
    emit(DataCollectionEvent.EntityHighlighted(null))
  }
}
