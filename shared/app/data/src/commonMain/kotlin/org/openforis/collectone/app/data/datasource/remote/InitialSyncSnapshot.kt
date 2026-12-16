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

import org.openforis.collectone.app.data.datasource.local.store.LocalStoreTransaction
import org.openforis.collectone.app.data.datasource.local.store.StoredPreferences
import org.openforis.collectone.app.data.datasource.local.store.SurveyBase
import org.openforis.collectone.app.data.mapper.ProtoOrganizationMapper
import org.openforis.collectone.app.data.mapper.ProtoRecordMapper
import org.openforis.collectone.app.data.mapper.survey.ProtoSurveyMapper
import org.openforis.collectone.app.data.mapper.survey.SurveyEditorDraftMapper
import org.openforis.collectone.app.data.mapper.survey.SurveyOverviewMapper
import org.openforis.collectone.app.data.sync.rebaseRecords
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.UserSettings
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.ListPlacesResponse
import org.openforis.collectone.proto.data.MutationLogRecord
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.data.SyncStatus as ProtoSyncStatus
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyOverview
import org.openforis.collectone.proto.survey.SurveyState

/** Everything [GrpcSyncDataSource.pullInitialSync] fetched, before it's written. */
internal class InitialSyncSnapshot(
  val organizations: FullList<Organization>,
  val libraries: FullList<OrganizationLibraryRecord>,
  val overviews: FullList<SurveyOverview>,
  val fullSurveys: List<SurveyRevisions>,
  val entities: Map<String, FullList<EntityRecord>>,
  val submissions: Map<String, FullList<SubmissionRecord>>,
  val placesResponse: ListPlacesResponse,
  val mutationLogs: FullList<MutationLogRecord>,
)

/**
 * Writes an initial full sync ([GrpcSyncDataSource.pullInitialSync]) into the store inside the
 * caller's transaction: every record becomes its scope's server base, and the domain projections
 * the screens read (survey previews, forms, map layers, map features, submissions, survey configs,
 * and editor drafts) are rebuilt from those bases. The caller stores the sync tokens in the same
 * transaction, so a crash never leaves bases without the tokens to catch them up.
 *
 * Nothing is rebased onto the outbox here: the projections are written straight from the bases. A
 * survey whose saved revision is missing (`GetSurveyResponse.survey` unset) is skipped. The
 * preferences are reset to defaults, with [defaultActiveSurveyId] active.
 */
internal fun LocalStoreTransaction.applyInitialSyncSnapshot(
  snapshot: InitialSyncSnapshot,
  defaultActiveSurveyId: String,
  initialSyncVersion: Int,
  trackOutbox: Boolean = false,
) {
  // With the sync engine (`trackOutbox`), records fetched from the server are already committed:
  // normalize their presentation sync status to SYNCED before storing bases and projecting domain
  // items, then rebase any pending outbox mutations on top.
  val entityDeltas =
    snapshot.entities.values.flatMap { list ->
      if (trackOutbox)
        list.records.map { it.copy(sync_status = ProtoSyncStatus.SYNC_STATUS_SYNCED) }
      else list.records
    }
  val submissionDeltas =
    snapshot.submissions.values.flatMap { list ->
      if (trackOutbox)
        list.records.map { it.copy(sync_status = ProtoSyncStatus.SYNC_STATUS_SYNCED) }
      else list.records
    }
  snapshot.organizations.records.forEach {
    putOrganizationBase(it.organization_id, it)
    upsertOrganization(ProtoOrganizationMapper.organizationFromProto(it))
  }
  snapshot.libraries.records.forEach {
    putLibraryBase(it.organization_id, it)
    putLibrary(ProtoOrganizationMapper.libraryFromProto(it))
  }
  entityDeltas.forEach { putEntityBase(it.survey_id, it.entity_id, it) }
  submissionDeltas.forEach { putSubmissionBase(it.survey_id, it.submission_id, it) }

  val entitiesBySurvey = entityDeltas.groupBy { it.survey_id }
  val submissionsBySurvey = submissionDeltas.groupBy { it.survey_id }
  for (fullSurvey in snapshot.fullSurveys) {
    val surveyDef = fullSurvey.saved.survey ?: continue
    val surveyId = surveyDef.survey_id
    putSyncedSurvey(
      surveyDef,
      fullSurvey,
      entitiesBySurvey[surveyId].orEmpty(),
      submissionsBySurvey[surveyId].orEmpty(),
    )
  }
  if (trackOutbox) {
    val pending = outbox()
    if (pending.isNotEmpty()) rebaseRecords(pending)
  }

  putMutations(snapshot.mutationLogs.records.map(ProtoRecordMapper::mutationLogFromProto))
  putPlaces(snapshot.placesResponse.places.map(ProtoRecordMapper::placeFromProto))
  putPreferences(
    StoredPreferences(
      activeSurveyId = resolveDefaultActiveSurveyId(snapshot, defaultActiveSurveyId),
      userSettings =
        UserSettings(
          language = "en",
          measurementUnits = MeasurementUnitSystem.METRIC,
          shouldUploadPhotosOnWifiOnly = false,
        ),
      uploadedMediaCacheSizeLabel = "0 MB",
      uploadedMediaFileCount = 0,
      initialSyncVersion = initialSyncVersion,
    )
  )
}

private fun resolveDefaultActiveSurveyId(
  snapshot: InitialSyncSnapshot,
  defaultActiveSurveyId: String,
): String {
  val liveIds =
    snapshot.overviews.records
      .filter { it.state != SurveyState.SURVEY_STATE_DELETED }
      .map { it.survey_id }
      .toSet()
  val syncedIds = snapshot.fullSurveys.mapNotNull { it.saved.survey?.survey_id }.toSet()
  if (defaultActiveSurveyId.isNotBlank() && defaultActiveSurveyId in (liveIds + syncedIds)) {
    return defaultActiveSurveyId
  }
  return snapshot.fullSurveys
    .firstOrNull { it.saved.survey?.is_downloaded == true }
    ?.saved
    ?.survey
    ?.survey_id
    ?: snapshot.fullSurveys.firstOrNull()?.saved?.survey?.survey_id
    ?: snapshot.overviews.records
      .firstOrNull { it.state != SurveyState.SURVEY_STATE_DELETED }
      ?.survey_id
    ?: defaultActiveSurveyId
}

/**
 * Stores the base and projections of one synced survey, [surveyDef] being its saved revision.
 * Submissions linked to a map feature (`entity_id`) are nested under it; the rest are standalone.
 */
private fun LocalStoreTransaction.putSyncedSurvey(
  surveyDef: SurveyDef,
  fullSurvey: SurveyRevisions,
  surveyEntities: List<EntityRecord>,
  surveySubs: List<SubmissionRecord>,
) {
  val surveyId = surveyDef.survey_id
  putSurveyBase(
    surveyId,
    SurveyBase(
      saved = surveyDef,
      workingCopy = fullSurvey.workingCopy,
      acl = fullSurvey.saved.acl,
    ),
  )
  val forms = ProtoSurveyMapper.formsFromProto(surveyDef)
  val mapLayers = ProtoSurveyMapper.mapLayersFromProto(surveyDef)
  val config = ProtoSurveyMapper.surveyConfigFromProto(surveyDef, fullSurvey.saved.acl)
  val domainSubs = surveySubs.map(ProtoRecordMapper::submissionFromProto)
  val linkedByEntityId = domainSubs.filter { it.entityId.isNotBlank() }.groupBy { it.entityId }
  val standaloneSubs = domainSubs.filter { it.entityId.isBlank() }
  val geometries = surveySubs.flatMap { sub ->
    sub.geometry_polygons.mapNotNull {
      ProtoRecordMapper.geometryPolygonFromProto(it)
    }
  }
  val generatedDatasetIds = ProtoSurveyMapper.generatedDatasetIds(surveyDef)
  val entities = surveyEntities.map { entProto ->
    ProtoRecordMapper.entityFromProto(
      proto = entProto,
      submissions = linkedByEntityId[entProto.entity_id].orEmpty(),
      isGenerated = entProto.dataset_id in generatedDatasetIds,
    )
  }

  val preview =
    SurveyOverviewMapper.surveyPreviewFromProto(
      surveyDef = effectiveDefForPreview(surveyDef, fullSurvey.workingCopy),
      acl = fullSurvey.saved.acl,
      mapLayers = mapLayers,
      entities = entities,
    )
  upsertSurvey(preview)
  putForms(surveyId, forms)
  putMapLayers(surveyId, mapLayers)
  putEntities(surveyId, entities)
  putStandaloneSubmissions(surveyId, standaloneSubs)
  putSubmissionGeometries(surveyId, geometries)
  putSurveyConfig(surveyId, config)

  // The stored editor draft is the saved revision; unsaved working-copy edits are kept apart.
  if (fullSurvey.workingCopy != null || surveyDef.entity_datasets.isNotEmpty()) {
    putSurveyEditorDraft(
      surveyId,
      SurveyEditorDraftMapper.surveyEditorDraftFromProto(
        surveyDef = surveyDef,
        acl = fullSurvey.saved.acl,
        surveyPreview = preview,
        forms = forms,
        config = config,
        mapLayers = mapLayers,
        entities = entities,
      ),
    )
  }
  putSyncedWorkingCopyDraft(surveyId, surveyDef, fullSurvey, entities)
}

private fun effectiveDefForPreview(surveyDef: SurveyDef, workingCopy: SurveyDef?): SurveyDef =
  if (
    surveyDef.entity_datasets.isEmpty() &&
      workingCopy != null &&
      workingCopy.entity_datasets.isNotEmpty()
  ) {
    surveyDef.copy(entity_datasets = workingCopy.entity_datasets)
  } else {
    surveyDef
  }

private fun LocalStoreTransaction.putSyncedWorkingCopyDraft(
  surveyId: String,
  surveyDef: SurveyDef,
  fullSurvey: SurveyRevisions,
  entities: List<GeospatialEntityItem>,
) {
  putSurveyWorkingCopyDraft(
    surveyId,
    fullSurvey.workingCopy
      ?.takeIf { SurveyEditorDraftMapper.differsFromSaved(it, surveyDef) }
      ?.let {
        SurveyEditorDraftMapper.surveyEditorDraftFromWorkingCopyProto(
          workingCopy = it,
          acl = fullSurvey.saved.acl,
          entities = entities,
        )
      },
  )
}
