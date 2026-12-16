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
import org.openforis.collectone.app.data.datasource.local.store.SurveyBase
import org.openforis.collectone.app.data.mapper.ProtoRecordMapper
import org.openforis.collectone.app.data.sync.Rebaser
import org.openforis.collectone.core.sync.EntityFieldMask
import org.openforis.collectone.proto.data.ImpactEvent as ImpactEventProto
import org.openforis.collectone.proto.survey.SurveyOverview
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.proto.sync.ScopeRecords
import org.openforis.collectone.proto.sync.SyncScope

// The scopes a GrpcSyncDataSource catches up with SyncChanges: for each, where its sync token is
// stored and how its pages are applied to the store.

internal fun GrpcSyncDataSource.organizationsScope() =
  ScopeSync(
    scope = SyncScope(organizations = SyncScope.All()),
    token = { it.organizations },
    withToken = { tokens, token -> tokens.copy(organizations = token) },
    records = ScopeRecords::organizations,
    applyDelta = { records -> { records.forEach(Rebaser(this)::acceptOrganization) } },
    applyFull = { records ->
      {
        val rebaser = Rebaser(this)
        records.forEach { rebaser.acceptOrganization(it, replace = true) }
        val listed = records.map { it.organization_id }.toSet()
        organizations()
          .map { it.id }
          .filter { it !in listed && organizationBase(it) != null }
          .forEach(rebaser::forgetOrganization)
      }
    },
  )

internal fun GrpcSyncDataSource.librariesScope() =
  ScopeSync(
    scope = SyncScope(libraries = SyncScope.All()),
    token = { it.libraries },
    withToken = { tokens, token -> tokens.copy(libraries = token) },
    records = ScopeRecords::libraries,
    applyDelta = { records -> { records.forEach(Rebaser(this)::acceptLibrary) } },
    applyFull = { records ->
      {
        val rebaser = Rebaser(this)
        records.forEach { rebaser.acceptLibrary(it, replace = true) }
        val listed = records.map { it.organization_id }.toSet()
        libraries()
          .keys
          .filter { it !in listed && libraryBase(it) != null }
          .forEach(rebaser::forgetLibrary)
      }
    },
  )

/** Every survey the caller can list, with its stored `ListSurveyOverviews` token. */
internal fun GrpcSyncDataSource.surveyOverviewsScope() =
  ScopeSync(
    scope = SyncScope(survey_overviews = SyncScope.All()),
    token = { it.surveys },
    withToken = { tokens, token -> tokens.copy(surveys = token) },
    records = { records ->
      pages.inlineSurveyDefinitions(records.survey_definitions)
      records.survey_overviews
    },
    applyDelta = { overviews -> surveyApplier(overviews, replace = false) },
    applyFull = { overviews ->
      val apply = surveyApplier(overviews, replace = true)
      val listed = overviews.map { it.survey_id }.toSet()
      val block: LocalStoreTransaction.() -> Unit = {
        apply()
        val rebaser = Rebaser(this)
        for (sid in surveys().map { it.id }) {
          if (sid in listed || surveyBase(sid) == null) continue
          rebaser.forgetSurvey(sid)
          if (survey(sid) == null) forgetDataTokens(sid)
        }
      }
      block
    },
  )

/** The entity and submission scopes of survey [sid]. */
internal fun GrpcSyncDataSource.dataScopes(sid: String): List<GrpcSyncDataSource.ScopeSync<*>> =
  listOf(entitiesScope(sid), submissionsScope(sid))

internal fun GrpcSyncDataSource.entitiesScope(sid: String) =
  ScopeSync(
    scope = SyncScope(survey_entities = sid),
    token = { it.entitiesBySurvey[sid].orEmpty() },
    withToken = { tokens, token ->
      tokens.copy(entitiesBySurvey = tokens.entitiesBySurvey.withToken(sid, token))
    },
    records = ScopeRecords::entities,
    applyDelta = { records -> { Rebaser(this).acceptData(sid, records, emptyList()) } },
    applyFull = { records ->
      {
        val rebaser = Rebaser(this)
        rebaser.acceptData(sid, records, emptyList(), replace = true)
        val listed = records.map { it.entity_id }.toSet()
        rebaser.forgetData(sid, entityBases(sid).keys.filter { it !in listed }, emptyList())
      }
    },
    surveyId = sid,
    fieldMask = {
      if (lazyLoadEntityProperties) {
        entityFieldMasksBySurvey[sid] ?: EntityFieldMask.forLightweightSync()
      } else {
        emptyList()
      }
    },
  )

internal fun GrpcSyncDataSource.submissionsScope(sid: String) =
  ScopeSync(
    scope = SyncScope(survey_submissions = sid),
    token = { it.submissionsBySurvey[sid].orEmpty() },
    withToken = { tokens, token ->
      tokens.copy(submissionsBySurvey = tokens.submissionsBySurvey.withToken(sid, token))
    },
    records = ScopeRecords::submissions,
    applyDelta = { records -> { Rebaser(this).acceptData(sid, emptyList(), records) } },
    applyFull = { records ->
      {
        val rebaser = Rebaser(this)
        rebaser.acceptData(sid, emptyList(), records, replace = true)
        val listed = records.map { it.submission_id }.toSet()
        rebaser.forgetData(sid, emptyList(), submissionBases(sid).keys.filter { it !in listed })
      }
    },
    surveyId = sid,
  )

internal fun GrpcSyncDataSource.impactEventsScope():
  GrpcSyncDataSource.ScopeSync<ImpactEventProto> {
  // Impact events are append-only, and events recorded on this device are kept until uploaded,
  // so both modes merge by ID.
  val mergeImpactEvents: PageApplier<ImpactEventProto> = { events ->
    {
      if (events.isNotEmpty()) {
        val existingById = impactEvents().associateBy { it.id }.toMutableMap()
        for (evProto in events) {
          val domainEv = ProtoRecordMapper.impactEventFromProto(evProto)
          existingById[domainEv.id] = domainEv
        }
        putImpactEvents(existingById.values.toList())
      }
    }
  }
  return ScopeSync(
    scope = SyncScope(impact_events = SyncScope.All()),
    token = { it.impactEvents },
    withToken = { tokens, token -> tokens.copy(impactEvents = token) },
    records = ScopeRecords::impact_events,
    applyDelta = mergeImpactEvents,
    applyFull = mergeImpactEvents,
  )
}

/** Fetches the revisions of changed surveys, then accepts them (and deletions) as new bases. */
internal suspend fun GrpcSyncDataSource.surveyApplier(
  overviews: List<SurveyOverview>,
  replace: Boolean,
): LocalStoreTransaction.() -> Unit {
  val revisionsById =
    overviews
      .filter { it.state != SurveyState.SURVEY_STATE_DELETED }
      .associate { overview -> overview.survey_id to pages.fetchSurveyRevisions(overview) }
  if (lazyLoadEntityProperties) {
    revisionsById.forEach { (sid, rev) ->
      rev.saved.survey?.let { surveyDef ->
        entityFieldMasksBySurvey[sid] = entityFieldMaskFor(surveyDef)
      }
    }
  }
  return {
    val rebaser = Rebaser(this)
    for (overview in overviews) {
      val sid = overview.survey_id
      if (overview.state == SurveyState.SURVEY_STATE_DELETED) {
        rebaser.acceptSurveyDeleted(sid)
        forgetDataTokens(sid)
      } else {
        val revisions = revisionsById[sid]
        val saved = revisions?.saved?.survey
        if (revisions != null && saved != null) {
          rebaser.acceptSurvey(
            sid,
            SurveyBase(
              saved = saved,
              workingCopy = revisions.workingCopy,
              acl = revisions.saved.acl,
            ),
            overview,
            replace = replace,
          )
        }
      }
    }
  }
}
