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
package org.openforis.collectone.v2.app.ui.dashboard

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.UploadStatusFilter

/** The Uploads screen: pending changes and sending them. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DashboardUploadsHandler(private val core: DashboardState) : DashboardUploadsActions {
  private val data
    get() = core.data

  private val mutableEvents
    get() = core.mutableEvents

  private val session
    get() = core.session

  private val syncMutationsUseCase
    get() = core.syncMutationsUseCase

  private val viewModelScope
    get() = core.scope

  // --- Uploads ---

  override fun showUploads(filter: UploadStatusFilter?) {
    session.update { it.copy(selectedUploadStatusFilter = filter, uploadsEntityFilterId = null) }
    mutableEvents.tryEmit(DashboardEvent.UploadsOpened)
  }

  override fun openUploadsForEntity(entityId: String) {
    session.update { it.copy(selectedUploadStatusFilter = null, uploadsEntityFilterId = entityId) }
    mutableEvents.tryEmit(DashboardEvent.UploadsOpened)
  }

  override fun selectUploadStatusFilter(filter: UploadStatusFilter?) {
    session.update { it.copy(selectedUploadStatusFilter = filter) }
  }

  override fun toggleUploadStatusFilter(filter: UploadStatusFilter) {
    session.update { it.withUploadStatusFilterToggled(filter) }
  }

  override fun clearUploadsEntityFilter() {
    session.update { it.copy(uploadsEntityFilterId = null) }
  }

  /** The use case answers with a notice only when there is something to tell the user. */
  override fun syncMutationNow(mutationId: String) {
    viewModelScope.launch {
      val notice = syncMutationsUseCase.syncSingleMutation(mutationId) ?: return@launch
      mutableEvents.tryEmit(DashboardEvent.Notice(notice))
    }
  }

  override fun syncAllOutboxMutations() {
    val surveyId = data.value.activeSurveyId
    viewModelScope.launch {
      val notice = syncMutationsUseCase.syncAllOutboxMutations(surveyId) ?: return@launch
      mutableEvents.tryEmit(DashboardEvent.Notice(notice))
    }
  }
}
