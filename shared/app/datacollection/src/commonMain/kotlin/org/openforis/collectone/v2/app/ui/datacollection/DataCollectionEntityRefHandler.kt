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
import org.openforis.collectone.v2.app.domain.model.hasGeometry
import org.openforis.collectone.v2.app.domain.usecase.LaunchFormUseCase
import org.openforis.collectone.v2.app.ui.navigation.MainSurveyViewMode

/** A form's `entityref` step: choosing the map feature it refers to. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DataCollectionEntityRefHandler(private val core: DataCollectionState) :
  DataCollectionEntityRefActions {
  private fun emit(event: DataCollectionEvent) = core.emit(event)

  private val session
    get() = core.session

  private val ui
    get() = core.ui

  // --- `entityref` step ---

  override fun updateEntityRefSelectorViewMode(mode: MainSurveyViewMode) {
    session.update { it.copy(entityRefSelectorViewMode = mode) }
  }

  override fun updateEntityRefSearchQuery(query: String) {
    session.update { it.copy(entityRefSearchQuery = query) }
  }

  override fun clearEntityRefSearchQuery() = updateEntityRefSearchQuery("")

  override fun selectEntityRefForActiveForm(entityId: String) {
    val current = ui
    val entity = current.entities.firstOrNull { it.id == entityId } ?: return
    val form = current.activeDataCollectionForm
    if (form != null && form.requiresEntity) {
      if (entity.datasetId != form.targetDatasetId || !current.isFormButtonEnabled(entity, form)) {
        return
      }
    }
    session.update {
      it.copy(
        activeEntityId = entity.id,
        selectedEntityId = entity.id,
        entityRefFramingEpoch =
          if (entity.hasGeometry) it.entityRefFramingEpoch + 1 else it.entityRefFramingEpoch,
      )
    }
    emit(DataCollectionEvent.EntityHighlighted(entity.id))
    if (entity.hasGeometry) emit(DataCollectionEvent.MapRecenteredOnEntity(entity))
    current.activeFormWizardController?.let { ctrl ->
      ctrl.updateString(LaunchFormUseCase.ENTITY_REF_FIELD_PATH, entity.id)
      prepopulateEntityReference(ctrl, entity.id)
    }
  }
}
