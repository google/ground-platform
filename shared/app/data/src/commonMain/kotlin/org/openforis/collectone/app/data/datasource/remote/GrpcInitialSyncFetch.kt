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
import org.openforis.collectone.proto.survey.SurveyState

// The initial sync of a GrpcSyncDataSource: a full list of every scope, fetched concurrently.

/**
 * Fetches everything an initial sync stores, concurrently: every scope in query mode, the full
 * revisions of the synced surveys, and the mutation log. Runs on the caller's dispatcher (falling
 * back to [GrpcSyncDataSource.fallbackDispatcher] when it has none).
 */
internal suspend fun GrpcSyncDataSource.fetchInitialSync(): InitialSyncSnapshot {
  val dispatcher = currentCoroutineContext()[ContinuationInterceptor] ?: fallbackDispatcher
  return withContext(dispatcher) {
    val overviewsDeferred = async {
      pages.fullList { pages.overviewsPage(syncToken = "", pageToken = it) }
    }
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
      overviews = overviewsResult,
      fullSurveys = fullSurveys ?: fullSurveysDeferred.awaitAll(),
      entities = entitiesDeferred.associate { (sid, deferred) -> sid to deferred.await() },
      submissions = submissionsDeferred.associate { (sid, deferred) -> sid to deferred.await() },
      mutationLogs = mutationLogsDeferred.await(),
    )
  }
}
