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

import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.mapper.ProtoOrganizationMapper
import org.openforis.collectone.app.domain.model.Organization as DomainOrganization
import org.openforis.collectone.proto.data.ListPlacesRequest
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.SurveyState

// The initial sync of a GrpcSyncDataSource: a full list of every scope, fetched concurrently.

/**
 * Fetches everything an initial sync stores, concurrently: every scope in query mode, the full
 * revisions of the synced surveys, places, and the mutation log. Only organizations and libraries
 * are written as they arrive (see below); the rest waits for [applyInitialSyncSnapshot]. Runs on
 * the caller's dispatcher (falling back to [GrpcSyncDataSource.fallbackDispatcher] when it has
 * none).
 */
internal suspend fun GrpcSyncDataSource.fetchInitialSync(store: LocalStore): InitialSyncSnapshot {
  val dispatcher = currentCoroutineContext()[ContinuationInterceptor] ?: fallbackDispatcher
  return withContext(dispatcher) {
    // Organizations and libraries are small and independent of survey data, so they're stored
    // as soon as they arrive: the survey wizard's purposes don't wait for every survey's
    // entities and submissions. The final transaction below stores them again with the rest.
    val organizationsDeferred = async { fetchOrganizations(store) }
    val librariesDeferred = async {
      if (downloadedSurveysOnly) FullList(emptyList(), syncToken = "")
      else
        pages
          .fullList { pages.librariesPage(syncToken = "", pageToken = it) }
          .also { libs ->
            store.transaction {
              libs.records.forEach {
                putLibraryBase(it.organization_id, it)
                putLibrary(ProtoOrganizationMapper.libraryFromProto(it))
              }
            }
          }
    }
    val overviewsDeferred = async {
      pages.fullList { pages.overviewsPage(syncToken = "", pageToken = it) }
    }
    val placesDeferred = async { grpcClient.listPlaces(ListPlacesRequest()) }
    val mutationLogsDeferred = async {
      pages.fullList { pages.mutationLogsPage(syncToken = "", pageToken = it) }
    }

    val overviewsResult = overviewsDeferred.await()
    val live = overviewsResult.records.filter { it.state != SurveyState.SURVEY_STATE_DELETED }
    val downloaded = live.filter { it.is_downloaded }.map { it.survey_id }.toSet()
    val synced = if (downloadedSurveysOnly) live.filter { it.survey_id in downloaded } else live
    val surveyIds = synced.map { it.survey_id }

    val fullSurveysDeferred = synced.map { overview ->
      async { pages.fetchSurveyRevisions(overview) }
    }
    val submissionsDeferred = surveyIds.map { sid ->
      sid to async { pages.fullList { pages.submissionsPage(sid, "", it) } }
    }
    val fullSurveys =
      if (lazyLoadEntityProperties) {
        fullSurveysDeferred.awaitAll().also(::cacheEntityFieldMasks)
      } else {
        null
      }
    val entitiesDeferred = surveyIds.map { sid ->
      val mask = entityFieldMaskForSurvey(sid)
      sid to async { pages.fullList { pages.entitiesPage(sid, "", it, fieldMask = mask) } }
    }

    InitialSyncSnapshot(
      organizations = organizationsDeferred.await(),
      libraries = librariesDeferred.await(),
      overviews = overviewsResult,
      fullSurveys = fullSurveys ?: fullSurveysDeferred.awaitAll(),
      entities = entitiesDeferred.associate { (sid, deferred) -> sid to deferred.await() },
      submissions = submissionsDeferred.associate { (sid, deferred) -> sid to deferred.await() },
      placesResponse = placesDeferred.await(),
      mutationLogs = mutationLogsDeferred.await(),
    )
  }
}

private suspend fun GrpcSyncDataSource.fetchOrganizations(
  store: LocalStore
): FullList<Organization> {
  val listed = pages.fullList { pages.organizationsPage(syncToken = "", pageToken = it) }
  val allUsersPresent = listed.records.any { it.organization_id == DomainOrganization.ALL_USERS_ID }
  val records =
    if (allUsersPresent) {
      listed.records
    } else {
      val allUsers = runCatching {
        grpcClient
          .getOrganization(
            GetOrganizationRequest(organization_id = DomainOrganization.ALL_USERS_ID)
          )
          .organization
          ?.takeIf { it.organization_id == DomainOrganization.ALL_USERS_ID && !it.is_deleted }
      }
        .getOrNull()
      if (allUsers != null) listed.records + allUsers else listed.records
    }
  return FullList(records = records, syncToken = listed.syncToken).also { orgs ->
    store.transaction {
      orgs.records.forEach {
        putOrganizationBase(it.organization_id, it)
        upsertOrganization(ProtoOrganizationMapper.organizationFromProto(it))
      }
    }
  }
}
