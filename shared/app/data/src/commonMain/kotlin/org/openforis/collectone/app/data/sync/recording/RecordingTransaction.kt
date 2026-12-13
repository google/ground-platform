/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.data.sync.recording

import org.openforis.collectone.app.data.datasource.local.store.LocalStoreTransaction
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.mapper.ProtoOrganizationMapper
import org.openforis.collectone.app.data.mapper.ProtoRecordMapper
import org.openforis.collectone.app.data.mapper.survey.ProtoSurveyMapper
import org.openforis.collectone.app.data.mapper.survey.SurveyEditorDraftMapper
import org.openforis.collectone.app.data.sync.OutboxRecorder
import org.openforis.collectone.app.data.sync.RecordFolds
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SubmissionGeometryPolygon
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SurveyConfig
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.Organization as OrganizationProto
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef

/** A survey's saved definition and ACL as the server would store them, plus its editor draft. */
internal data class SurveySnapshot(
  val def: SurveyDef,
  val acl: SurveyAcl,
  val draft: SurveyEditorDraft?,
)

/** Map features and submissions of a survey as the server would store them. */
internal data class DataSnapshot(
  val entities: Map<String, EntityRecord>,
  val submissions: Map<String, SubmissionRecord>,
)

/**
 * Transaction that remembers the value of each record before its first write, and records the
 * differences in the outbox when the transaction ends.
 */
internal class RecordingTransaction(internal val raw: LocalStoreTransaction) :
  LocalStoreTransaction by raw {
  private val surveysBefore = LinkedHashMap<String, SurveySnapshot?>()
  internal val draftsWritten = mutableSetOf<String>()
  private val sharingUpdated = mutableMapOf<String, SharingSettings>()
  private val dataBefore = LinkedHashMap<String, DataSnapshot>()
  private val organizationsBefore = LinkedHashMap<String, OrganizationProto?>()
  private val librariesBefore = LinkedHashMap<String, OrganizationLibraryRecord?>()

  // Surveys ---------------------------------------------------------------------------------------

  override fun upsertSurvey(survey: SurveyPreviewItem) {
    touchSurvey(survey.id)
    raw.upsertSurvey(survey)
  }

  override fun updateSurvey(
    surveyId: String,
    transform: (SurveyPreviewItem) -> SurveyPreviewItem,
  ): SurveyPreviewItem? {
    val existing = survey(surveyId) ?: return null
    val updated = transform(existing)
    upsertSurvey(updated)
    return updated
  }

  override fun deleteSurvey(surveyId: String) {
    touchSurvey(surveyId)
    raw.deleteSurvey(surveyId)
  }

  override fun putSurveyConfig(surveyId: String, config: SurveyConfig) {
    touchSurvey(surveyId)
    raw.putSurveyConfig(surveyId, config)
  }

  override fun putSurveyEditorDraft(surveyId: String, draft: SurveyEditorDraft) {
    touchSurvey(surveyId)
    draftsWritten += surveyId
    raw.putSurveyEditorDraft(surveyId, draft)
  }

  override fun updateSurveySharing(surveyId: String, sharing: SharingSettings) {
    touchSurvey(surveyId)
    sharingUpdated[surveyId] = sharing
    raw.updateSurveySharing(surveyId, sharing)
  }

  override fun putForms(surveyId: String, forms: List<FormPreviewItem>) {
    touchSurvey(surveyId)
    raw.putForms(surveyId, forms)
  }

  override fun putMapLayers(surveyId: String, layers: List<MapLayerItem>) {
    touchSurvey(surveyId)
    raw.putMapLayers(surveyId, layers)
  }

  // Organizations and libraries -------------------------------------------------------------------

  override fun upsertOrganization(organization: Organization) {
    touchOrganization(organization.id)
    raw.upsertOrganization(organization)
  }

  override fun updateOrganization(
    organizationId: String,
    transform: (Organization) -> Organization,
  ): Organization? {
    val existing = organization(organizationId) ?: return null
    val updated = transform(existing)
    upsertOrganization(updated)
    return updated
  }

  override fun deleteOrganization(organizationId: String) {
    touchOrganization(organizationId)
    raw.deleteOrganization(organizationId)
  }

  override fun putLibrary(library: OrganizationLibrary) {
    touchLibrary(library.organizationId)
    raw.putLibrary(library)
  }

  // `MutateLibrary` can't delete a library, so deleting one locally records no mutation.
  override fun deleteLibrary(organizationId: String) {
    touchLibrary(organizationId)
    raw.deleteLibrary(organizationId)
  }

  // Map features and submissions ------------------------------------------------------------------

  override fun upsertEntities(surveyId: String, entities: List<GeospatialEntityItem>) {
    touchData(surveyId)
    raw.upsertEntities(surveyId, entities)
  }

  override fun upsertEntity(surveyId: String, entity: GeospatialEntityItem) =
    upsertEntities(surveyId, listOf(entity))

  override fun putEntities(surveyId: String, entities: List<GeospatialEntityItem>) {
    touchData(surveyId)
    raw.putEntities(surveyId, entities)
  }

  override fun deleteEntity(surveyId: String, entityId: String) {
    touchData(surveyId)
    raw.deleteEntity(surveyId, entityId)
  }

  override fun putStandaloneSubmissions(
    surveyId: String,
    submissions: List<SubmissionPreviewItem>,
  ) {
    touchData(surveyId)
    raw.putStandaloneSubmissions(surveyId, submissions)
  }

  override fun putSubmissionGeometries(
    surveyId: String,
    geometries: List<SubmissionGeometryPolygon>,
  ) {
    touchData(surveyId)
    raw.putSubmissionGeometries(surveyId, geometries)
  }

  // Snapshots -------------------------------------------------------------------------------------

  private fun touchSurvey(surveyId: String) {
    if (surveyId !in surveysBefore) surveysBefore[surveyId] = surveySnapshot(surveyId)
  }

  private fun touchData(surveyId: String) {
    if (surveyId !in dataBefore) dataBefore[surveyId] = dataSnapshot(surveyId)
  }

  private fun touchOrganization(organizationId: String) {
    if (organizationId !in organizationsBefore) {
      organizationsBefore[organizationId] =
        raw.organization(organizationId)?.let { ProtoOrganizationMapper.organizationToProto(it) }
    }
  }

  private fun touchLibrary(organizationId: String) {
    if (organizationId !in librariesBefore) {
      librariesBefore[organizationId] =
        raw.library(organizationId)?.let { ProtoOrganizationMapper.libraryToProto(it) }
    }
  }

  internal fun surveySnapshot(surveyId: String): SurveySnapshot? {
    val survey = raw.survey(surveyId) ?: return null
    val baseDraft =
      if (surveyId in draftsWritten) raw.surveyEditorDraft(surveyId)
      else savedEditorDraft(surveyId, survey)
    val draft =
      sharingUpdated[surveyId]?.let { updatedSharing ->
        baseDraft?.copy(sharing = updatedSharing)
      } ?: baseDraft
    val (def, acl) =
      ProtoSurveyMapper.surveyToProto(
        survey = survey,
        forms = raw.forms(surveyId),
        mapLayers = raw.mapLayers(surveyId),
        config = raw.surveyConfig(surveyId),
        editorDraft = draft,
      )
    return SurveySnapshot(def, acl, draft)
  }

  /**
   * The stored editor draft for the saved revision of [surveyId]. When the server holds a working
   * copy (`surveyBase.workingCopy != null`), [Rebaser.projectSurvey] stores the working copy in
   * `surveyEditorDraft(surveyId)`, so the saved revision's draft is derived from the effective
   * saved revision instead.
   */
  private fun savedEditorDraft(surveyId: String, survey: SurveyPreviewItem): SurveyEditorDraft? {
    val base = raw.surveyBase(surveyId) ?: return raw.surveyEditorDraft(surveyId)
    if (base.workingCopy == null) return raw.surveyEditorDraft(surveyId)
    val pendingSaved =
      raw.outbox().filter {
        it.target == MutationTarget.Survey(surveyId, workingCopy = false)
      }
    val effective = RecordFolds.survey(base, surveyId, pendingSaved).value ?: return null
    val savedDef = effective.saved ?: return null
    return SurveyEditorDraftMapper.surveyEditorDraftFromProto(
      surveyDef = savedDef,
      acl = effective.acl,
      surveyPreview = survey,
      forms = raw.forms(surveyId),
      config = raw.surveyConfig(surveyId) ?: SurveyConfig(),
      mapLayers = raw.mapLayers(surveyId),
      entities = raw.entities(surveyId),
    )
  }

  internal fun dataSnapshot(surveyId: String): DataSnapshot {
    val geometriesBySubmission = raw.submissionGeometries(surveyId).groupBy { it.submissionId }
    val entities = raw.entities(surveyId)
    val submissions = entities.flatMap { it.submissions } + raw.standaloneSubmissions(surveyId)
    return DataSnapshot(
      entities =
        entities.associate { e ->
          e.id to ProtoRecordMapper.entityToProto(surveyId, e.copy(submissions = emptyList()))
        },
      submissions =
        submissions.associate { s ->
          s.id to
            ProtoRecordMapper.submissionToProto(
              surveyId,
              s,
              geometriesBySubmission[s.id].orEmpty(),
            )
        },
    )
  }

  // Recording -------------------------------------------------------------------------------------

  fun recordChanges(recorder: OutboxRecorder) {
    for ((id, before) in organizationsBefore) recordOrganization(recorder, id, before)
    for ((id, before) in librariesBefore) recordLibrary(recorder, id, before)
    for ((id, before) in surveysBefore) recordSurvey(recorder, id, before)
    for ((id, before) in dataBefore) recordData(recorder, id, before)
  }
}
