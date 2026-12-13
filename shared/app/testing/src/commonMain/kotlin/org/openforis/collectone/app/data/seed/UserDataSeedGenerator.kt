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
package org.openforis.collectone.app.data.seed

import com.squareup.wire.Instant
import com.squareup.wire.ofEpochSecond
import org.openforis.collectone.app.data.mapper.ProtoOrganizationMapper
import org.openforis.collectone.app.data.mapper.ProtoRecordMapper
import org.openforis.collectone.app.data.mapper.survey.ProtoSurveyMapper
import org.openforis.collectone.app.data.seed.backend.AllQuestionTypesShowcaseData
import org.openforis.collectone.app.data.seed.backend.BackendStaticEntitiesData
import org.openforis.collectone.app.data.seed.backend.BackendStaticLibraryData
import org.openforis.collectone.app.data.seed.backend.BackendStaticMapLayersData
import org.openforis.collectone.app.data.seed.backend.BackendStaticMutationsData
import org.openforis.collectone.app.data.seed.backend.BackendStaticOrganizationsData
import org.openforis.collectone.app.data.seed.backend.BackendStaticPlacesData
import org.openforis.collectone.app.data.seed.backend.BackendStaticSubmissionsData
import org.openforis.collectone.app.data.seed.backend.BackendStaticSurveyEditorData
import org.openforis.collectone.app.data.seed.backend.BackendStaticSurveysData
import org.openforis.collectone.app.data.seed.backend.BackendStaticTemplateSurveysData
import org.openforis.collectone.app.domain.model.SurveyConfig
import org.openforis.collectone.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.proto.common.AuditInfo
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.userdata.SurveySeed
import org.openforis.collectone.proto.userdata.UserDataSeed

/**
 * Builds the sample [UserDataSeed] loaded by the Collect One server (`server/`) from the Kotlin
 * sample data fixtures.
 *
 * Every record starts at version 1 (`revision`, `version`, or `record_version`) and gets a
 * distinct, increasing `commit_timestamp`, in the order organizations, libraries, then each survey
 * followed by its entities and submissions, then mutation logs. `UserDataSeedSnapshotTest` keeps
 * the checked-in snapshot identical to this output.
 */
object UserDataSeedGenerator {
  /** Server clock value before the first sample record. */
  const val INITIAL_EPOCH_SECOND: Long = 1_770_000_000L

  fun generate(): UserDataSeed {
    var epochSecond = INITIAL_EPOCH_SECOND
    fun nextCommitTimestamp(): Instant {
      epochSecond += 1L
      return ofEpochSecond(epochSecond, 0L)
    }

    val organizations =
      BackendStaticOrganizationsData.defaultOrganizations().map { org ->
        ProtoOrganizationMapper.organizationToProto(org, commitTimestamp = nextCommitTimestamp())
      }
    val libraries =
      (listOf(GlobalLibrarySeedData.library()) +
          BackendStaticLibraryData.defaultOrganizationLibraries())
        .map { lib ->
          ProtoOrganizationMapper.libraryToProto(lib, commitTimestamp = nextCommitTimestamp())
        }

    val surveys =
      BackendStaticSurveysData.defaultSampleSurveys().map { survey ->
        val surveyId = survey.id
        val forms = BackendStaticSurveysData.formsForSurvey(surveyId)
        val mapLayers = BackendStaticMapLayersData.mapLayersForSurvey(surveyId)
        val entities = BackendStaticEntitiesData.entitiesForSurvey(surveyId)
        val standaloneSubs = BackendStaticSubmissionsData.standaloneSubmissionsForSurvey(surveyId)
        val geometries = BackendStaticSubmissionsData.submissionGeometriesForSurvey(surveyId)
        val formsById = forms.associate {
          it.id to BackendStaticSurveysData.builtInFallbackFormForForm(it)
        }
        val config =
          SurveyConfig(
            primaryForm =
              when (surveyId) {
                AllQuestionTypesShowcaseData.SURVEY_ID ->
                  AllQuestionTypesShowcaseData.allQuestionTypesFormDefinition
                else ->
                  BackendStaticTemplateSurveysData.primaryFormForSurvey(surveyId)
                    ?: BackendStaticSurveysData.exampleFormForSurveyId(surveyId).formDefinition
              },
            formsById = formsById,
          )
        val baseDerivedDraft =
          SurveyEditorDerivation.derive(
            surveyId = surveyId,
            survey = survey,
            forms = forms,
            formDefinition = { formsById[it.id] },
            mapLayers = mapLayers,
            entities = entities,
          )
        // Only these two surveys have editor extras that can't be derived (sharing people, survey
        // area, data tables); they ship with a working copy.
        val customDraft =
          when (surveyId) {
            BackendStaticSurveysData.DEFAULT_ACTIVE_SURVEY_ID ->
              BackendStaticSurveyEditorData.kenyaCoffeeDraft(baseDerivedDraft)
            BackendStaticSurveyEditorData.ORGANIZATION_SHARED_SURVEY_ID ->
              BackendStaticSurveyEditorData.organizationSharedDraft(baseDerivedDraft)
            else -> null
          }

        val (unversionedDef, unversionedAcl) =
          ProtoSurveyMapper.surveyToProto(
            survey = survey,
            forms = forms,
            mapLayers = mapLayers,
            config = config,
            editorDraft = customDraft,
            commitTimestamp = nextCommitTimestamp(),
          )
        // Every record starts at version 1 (entity and submission `revision`, organization and
        // library `version`); the saved revision, working copy, and ACL share the survey's.
        val surveyDef = unversionedDef.copy(record_version = 1L)
        val acl = unversionedAcl.copy(record_version = 1L)

        val entityRecords = mutableListOf<org.openforis.collectone.proto.data.EntityRecord>()
        val submissions = linkedMapOf<String, SubmissionRecord>()
        val geometriesBySubId = geometries.groupBy { it.submissionId }
        val consumedGeometryIds = mutableSetOf<String>()

        for (entity in entities) {
          entityRecords +=
            ProtoRecordMapper.entityToProto(
              surveyId = surveyId,
              entity = entity,
              commitTimestamp = nextCommitTimestamp(),
            )
          for (sub in entity.submissions) {
            val subPolys = geometriesBySubId[sub.id].orEmpty()
            subPolys.forEach { consumedGeometryIds += it.id }
            submissions[sub.id] =
              ProtoRecordMapper.submissionToProto(
                  surveyId = surveyId,
                  submission = sub,
                  geometryPolygons = subPolys,
                  commitTimestamp = nextCommitTimestamp(),
                )
                .stampedByServer()
          }
        }

        // The first standalone submission also carries any geometries not tied to a submission.
        standaloneSubs.forEachIndexed { index, sub ->
          val subPolys =
            if (index == 0) {
              geometriesBySubId[sub.id].orEmpty() +
                geometries.filter { it.id !in consumedGeometryIds && it.submissionId != sub.id }
            } else {
              geometriesBySubId[sub.id].orEmpty()
            }
          subPolys.forEach { consumedGeometryIds += it.id }
          submissions[sub.id] =
            ProtoRecordMapper.submissionToProto(
                surveyId = surveyId,
                submission = sub,
                geometryPolygons = subPolys,
                commitTimestamp = nextCommitTimestamp(),
              )
              .stampedByServer()
        }

        val remainingGeoms = geometries.filter { it.id !in consumedGeometryIds }
        if (remainingGeoms.isNotEmpty() && submissions.isNotEmpty()) {
          val firstKey = submissions.keys.first()
          val firstSub = submissions.getValue(firstKey)
          submissions[firstKey] =
            firstSub.copy(
              geometry_polygons =
                firstSub.geometry_polygons +
                  remainingGeoms.map(ProtoRecordMapper::geometryPolygonToProto)
            )
        }

        SurveySeed(
          survey = surveyDef,
          acl = acl,
          working_copy = if (customDraft != null) surveyDef else null,
          entities = entityRecords,
          submissions = submissions.values.toList(),
        )
      }

    val places = BackendStaticPlacesData.defaultSurveyPlaces().map(ProtoRecordMapper::placeToProto)
    val mutationLogs =
      BackendStaticMutationsData.defaultMutations().map { mut ->
        ProtoRecordMapper.mutationLogToProto(mut, commitTimestamp = nextCommitTimestamp())
      }

    return UserDataSeed(
      organizations = organizations,
      libraries = libraries,
      surveys = surveys,
      places = places,
      mutation_logs = mutationLogs,
    )
  }

  /**
   * [this] with the `audit_info` the server stamps on a submission it accepts: its collector as the
   * creator. The seed is server data, so it carries what the client leaves unset.
   */
  private fun SubmissionRecord.stampedByServer(): SubmissionRecord =
    copy(
      audit_info = collector_email.takeIf { it.isNotBlank() }?.let { AuditInfo(created_by = it) }
    )
}
