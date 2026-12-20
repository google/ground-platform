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
package org.openforis.collectone.app.ui.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.app.di.AppData
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.FormSubmissionsGroup
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.LayerSourceType
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SubmissionViewer
import org.openforis.collectone.app.domain.model.displayProperties
import org.openforis.collectone.app.domain.model.hasUploadedCreationOfSubmission
import org.openforis.collectone.app.domain.repository.NoticeRepository
import org.openforis.collectone.app.ui.AppViewModels
import org.openforis.collectone.app.ui.dashboard.DashboardUiState
import org.openforis.collectone.app.ui.dashboard.UploadsUiState
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.datacollection.EntityDetailsUiState
import org.openforis.collectone.app.ui.datacollection.FormLauncher
import org.openforis.collectone.app.ui.datacollection.PlaceListItem
import org.openforis.collectone.app.ui.datacollection.SearchableListUiState
import org.openforis.collectone.app.ui.datacollection.SubmissionDetailsUiState
import org.openforis.collectone.app.ui.datacollection.SurveyBottomSheetUiState
import org.openforis.collectone.app.ui.listsearch.ListSearchUiState
import org.openforis.collectone.app.ui.map.SurveyMapUiState
import org.openforis.collectone.app.ui.map.WayfindingBadges

/**
 * The feature ViewModels' states that the survey's record surfaces (the mobile bottom sheet, the
 * searchable list, and the details cards) are built from.
 * - [viewer]: the signed-in user as a viewer of the active survey's submissions.
 * - [isOnline]: whether the client is online; the web console always is.
 * - [notice]: the session's notice, shown in the details surfaces.
 */
data class SurveyRecordsUiStates(
  val dashboard: DashboardUiState,
  val uploads: UploadsUiState,
  val dataCollection: DataCollectionUiState,
  val map: SurveyMapUiState,
  val listSearch: ListSearchUiState,
  val viewer: SubmissionViewer,
  val isOnline: Boolean,
  val notice: String?,
)

/**
 * The session's latest [SurveyRecordsUiStates]: its [viewModels]' states, the signed-in user's
 * access to the active survey of [data], and its [notice]. [isAlwaysOnline] clients (the web
 * console) ignore the device's connectivity.
 */
fun surveyRecordsUiStatesOf(
  viewModels: AppViewModels,
  data: AppData,
  notice: String?,
  isAlwaysOnline: Boolean,
): SurveyRecordsUiStates =
  SurveyRecordsUiStates(
    dashboard = viewModels.dashboard.uiState.value,
    uploads = viewModels.uploads.uiState.value,
    dataCollection = viewModels.dataCollection.uiState.value,
    map = viewModels.surveyMap.uiState.value,
    listSearch = viewModels.listSearch.uiState.value,
    viewer = ActiveSurveyAccess.of(data, viewModels.onboarding.uiState.value).submissionViewer,
    isOnline = isAlwaysOnline || viewModels.surveyMap.uiState.value.selection.isOnline,
    notice = notice,
  )

/** Like [surveyRecordsUiStatesOf], following the states as they change, for composition. */
@Composable
fun collectSurveyRecordsUiStates(
  viewModels: AppViewModels,
  data: StateFlow<AppData>,
  notices: NoticeRepository,
  isAlwaysOnline: Boolean,
): SurveyRecordsUiStates {
  val dashboard by viewModels.dashboard.uiState.collectAsState()
  val uploads by viewModels.uploads.uiState.collectAsState()
  val dataCollection by viewModels.dataCollection.uiState.collectAsState()
  val map by viewModels.surveyMap.uiState.collectAsState()
  val listSearch by viewModels.listSearch.uiState.collectAsState()
  val onboarding by viewModels.onboarding.uiState.collectAsState()
  val appData by data.collectAsState()
  val notice by notices.notice.collectAsState()
  return SurveyRecordsUiStates(
    dashboard = dashboard,
    uploads = uploads,
    dataCollection = dataCollection,
    map = map,
    listSearch = listSearch,
    viewer = ActiveSurveyAccess.of(appData, onboarding).submissionViewer,
    isOnline = isAlwaysOnline || map.selection.isOnline,
    notice = notice,
  )
}

/**
 * The details state of [entity] as the web dashboard ([onWeb]) or the mobile app shows it, with its
 * distance and bearing badges from [badges].
 */
fun SurveyRecordsUiStates.entityDetailsUiState(
  entity: GeospatialEntityItem,
  onWeb: Boolean,
  badges: WayfindingBadges,
): EntityDetailsUiState =
  EntityDetailsUiState(
    entity = entity,
    viewer = viewer,
    layer = dashboard.survey.mapLayers.firstOrNull { it.id == entity.layerId },
    pane = dashboard.layout.entityDetailsPane,
    openSubmission =
      dataCollection.selectedSubmission
        ?.takeIf { it.entityId == entity.id }
        ?.let { submissionDetailsUiState(it, badges) },
    // Seeing every submission requires a connection: the mobile app lists only the ones stored on
    // the device while offline.
    submissionGroups =
      if (onWeb) submissionGroupsOf(entity) else availableSubmissionGroupsOf(entity),
    isOnline = isOnline,
    unitSystem = map.camera.unitSystem,
    formLaunchers =
      if (dataCollection.survey.canCollectData) {
        dataCollection.formsForEntity(entity, onWeb).map { form ->
          FormLauncher(form = form, isEnabled = dataCollection.isFormButtonEnabled(entity, form))
        }
      } else {
        emptyList()
      },
    notice = notice,
    isNavigating = map.isNavigatingToEntity(entity.id),
    wayfinding = badges.distanceAndBearingToEntity(entity.id),
    pendingUploadCount = uploads.pendingUploadCountForEntity(entity.id),
    uploadStatusCounts = uploads.uploadStatusCountsForEntity(entity.id),
    relatedRecords =
      entity.displayProperties
        .mapNotNull { (_, value) ->
          dashboard.relatedEntityForPropertyValue(entity, value)?.let { value to it }
        }
        .toMap(),
    formDefs = dataCollection.survey.formDefs,
  )

/** The details state of [submission], with the distance and bearing badges of its geometries. */
fun SurveyRecordsUiStates.submissionDetailsUiState(
  submission: SubmissionPreviewItem,
  badges: WayfindingBadges,
): SubmissionDetailsUiState =
  SubmissionDetailsUiState(
    submission = submission,
    viewer = viewer,
    fieldWayfinding =
      submission.fields
        .mapNotNull { field ->
          badges.distanceAndBearingToSubmissionField(submission.id, field)?.let { field to it }
        }
        .toMap(),
    formDefs = dataCollection.survey.formDefs,
    isUploadedFromThisDevice = uploads.mutations.hasUploadedCreationOfSubmission(submission.id),
  )

/** What the mobile survey's bottom sheet shows: the selected record, or the searchable list. */
fun SurveyRecordsUiStates.surveyBottomSheetUiState(
  badges: WayfindingBadges
): SurveyBottomSheetUiState {
  val entity = dataCollection.selectedEntity
  val submission = dataCollection.selectedSubmission
  return when {
    entity != null ->
      SurveyBottomSheetUiState.EntityDetails(entityDetailsUiState(entity, onWeb = false, badges))
    submission != null ->
      SurveyBottomSheetUiState.SubmissionDetails(submissionDetailsUiState(submission, badges))
    else -> SurveyBottomSheetUiState.SearchableList(searchableListUiState(badges))
  }
}

/**
 * The searchable list of map features, data tables, and places. While a query or a status filter is
 * active every dataset shows expanded so matches are never hidden; collapsed datasets come back
 * once both are cleared.
 */
fun SurveyRecordsUiStates.searchableListUiState(badges: WayfindingBadges): SearchableListUiState =
  SearchableListUiState(
    surveyTitle = dataCollection.survey.activeSurveyTitle,
    surveyLocation = map.survey.surveyLocationLabel,
    query = listSearch.query,
    isOnline = isOnline,
    isSheetExpanded = map.selection.isEntityBottomSheetExpanded,
    entitiesCountNoun = map.survey.activeEntitiesCountNoun,
    hasMapLayers =
      dashboard.survey.mapLayers.any { it.sourceType == LayerSourceType.ENTITY_DATASET },
    entityGroups = listSearch.entityGroups,
    statusFilterChips = listSearch.statusFilterChips,
    selectedStatusFilter = listSearch.selectedStatus,
    collapsedDatasetIds =
      if (listSearch.query.isNotBlank() || listSearch.selectedStatus != null) {
        emptySet()
      } else {
        dashboard.layout.collapsedListDatasetIds
      },
    selectedEntityId = dataCollection.selection.selectedEntityId,
    selectedLayerDatasetId = dashboard.layout.selectedLayerDatasetId,
    entityWayfinding =
      listSearch.entityGroups
        .asSequence()
        .flatMap { it.entities.asSequence() }
        .mapNotNull { entity ->
          badges.distanceAndBearingToEntity(entity.id)?.let { entity.id to it }
        }
        .toMap(),
    places =
      listSearch.places.map { place ->
        PlaceListItem(
          place = place,
          isSelected = map.selection.selectedPlace?.id == place.id,
          isNavigating = map.isNavigatingToPlace(place.id),
          wayfinding = badges.distanceAndBearingToPlace(place),
        )
      },
  )

/**
 * Submissions of [entity] grouped by their form, using the form's title as the group heading (or
 * the submission's own form title when the survey no longer has the form).
 */
fun SurveyRecordsUiStates.submissionGroupsOf(
  entity: GeospatialEntityItem
): List<FormSubmissionsGroup> =
  entity.submissions
    .groupBy { it.formId }
    .map { (formId, submissions) ->
      val first = submissions.first()
      val form =
        dataCollection.survey.forms.firstOrNull { it.id == formId }
          ?: FormPreviewItem(
            id = formId,
            title = first.formTitle,
            description = "",
            version = first.formVersion,
            targetDatasetId = entity.datasetId,
            targetDatasetName = entity.datasetName,
            questionCount = first.fields.size,
            collectDataButtonLabel = first.formTitle,
            targetTypeNoun = entity.typeNoun,
          )
      FormSubmissionsGroup(form = form, submissions = submissions)
    }

/**
 * Submissions of [entity] available to show, grouped by form. Seeing the full list requires a
 * connection: while offline only submissions stored on the device are listed.
 */
fun SurveyRecordsUiStates.availableSubmissionGroupsOf(
  entity: GeospatialEntityItem
): List<FormSubmissionsGroup> {
  val groups = submissionGroupsOf(entity)
  if (isOnline) return groups
  return groups
    .map { group ->
      group.copy(submissions = group.submissions.filter(uploads::isSubmissionStoredOnDevice))
    }
    .filter { it.submissions.isNotEmpty() }
}
