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
package org.openforis.collectone.core.sync

import kotlin.coroutines.cancellation.CancellationException
import org.openforis.collectone.proto.data.DataServiceServer
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.ListImpactEventsRequest
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.library.LibraryServiceServer
import org.openforis.collectone.proto.library.ListLibrariesRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.GetSurveyResponse
import org.openforis.collectone.proto.survey.ListOrganizationsRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.OrganizationServiceServer
import org.openforis.collectone.proto.survey.SurveyOverview
import org.openforis.collectone.proto.survey.SurveyServiceServer
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.proto.sync.ScopeChanges
import org.openforis.collectone.proto.sync.ScopeCursor
import org.openforis.collectone.proto.sync.ScopeRecords
import org.openforis.collectone.proto.sync.SyncChangesRequest
import org.openforis.collectone.proto.sync.SyncChangesResponse
import org.openforis.collectone.proto.sync.SyncScope
import org.openforis.collectone.proto.sync.SyncServiceServer

/**
 * [SyncServiceServer] that answers each cursor with the matching `List*` call (and `GetSurvey` for
 * inlined survey definitions), so `SyncChanges` behaves exactly like those RPCs and shares their
 * sync tokens (`docs/technical/sync-engine.md`, "Batched Catch-Up").
 *
 * The user data service serves `SyncChanges` with it over its own handlers. Clients use it over the
 * remote `List*` RPCs when the service doesn't implement `SyncChanges` yet, and tests use it over
 * in-memory fakes.
 *
 * A failure that [scopeErrorCode] maps to a `google.rpc.Code` is reported on that cursor's
 * [ScopeChanges]; any other failure fails the whole call.
 */
public class ListBackedSyncService(
  private val surveyService: SurveyServiceServer,
  private val organizationService: OrganizationServiceServer,
  private val libraryService: LibraryServiceServer,
  private val dataService: DataServiceServer,
  private val scopeErrorCode: (Throwable) -> Int?,
) : SyncServiceServer {

  override suspend fun SyncChanges(request: SyncChangesRequest): SyncChangesResponse =
    SyncChangesResponse(scopes = request.cursors.map { changes(it, request) })

  private suspend fun changes(cursor: ScopeCursor, request: SyncChangesRequest): ScopeChanges {
    val scope = cursor.scope ?: SyncScope()
    return runCatching { page(scope, cursor, request) }
      .getOrElse { e ->
        if (e is CancellationException) throw e
        val code = scopeErrorCode(e) ?: throw e
        ScopeChanges(scope = scope, error_code = code, error_message = e.message.orEmpty())
      }
  }

  private class PageParams(val pageSize: Int, val pageToken: String, val syncToken: String)

  private suspend fun page(
    scope: SyncScope,
    cursor: ScopeCursor,
    request: SyncChangesRequest,
  ): ScopeChanges {
    val params =
      PageParams(request.page_size.coerceAtLeast(0), cursor.page_token, cursor.sync_token)
    val surveyEntities = scope.survey_entities
    val surveySubmissions = scope.survey_submissions
    return when {
      scope.organizations != null -> pageOrganizations(scope, params)
      scope.libraries != null -> pageLibraries(scope, params)
      scope.survey_overviews != null ->
        pageSurveyOverviews(scope, params, request.include_survey_definitions)
      surveyEntities != null -> pageEntities(scope, surveyEntities, cursor, params)
      surveySubmissions != null -> pageSubmissions(scope, surveySubmissions, params)
      scope.impact_events != null -> pageImpactEvents(scope, params)
      else ->
        ScopeChanges(
          scope = scope,
          error_code = INVALID_ARGUMENT,
          error_message = "The cursor has no scope",
        )
    }
  }

  private suspend fun pageOrganizations(scope: SyncScope, params: PageParams): ScopeChanges =
    organizationService
      .ListOrganizations(
        ListOrganizationsRequest(
          page_size = params.pageSize,
          page_token = params.pageToken,
          sync_token = params.syncToken,
        )
      )
      .let {
        scopeChanges(
          scope,
          ScopeRecords(organizations = it.organizations),
          it.next_page_token,
          it.next_sync_token,
        )
      }

  private suspend fun pageLibraries(scope: SyncScope, params: PageParams): ScopeChanges =
    libraryService
      .ListLibraries(
        ListLibrariesRequest(
          page_size = params.pageSize,
          page_token = params.pageToken,
          sync_token = params.syncToken,
        )
      )
      .let {
        scopeChanges(
          scope,
          ScopeRecords(libraries = it.libraries),
          it.next_page_token,
          it.next_sync_token,
        )
      }

  private suspend fun pageSurveyOverviews(
    scope: SyncScope,
    params: PageParams,
    includeDefinitions: Boolean,
  ): ScopeChanges =
    surveyService
      .ListSurveyOverviews(
        ListSurveyOverviewsRequest(
          page_size = params.pageSize,
          page_token = params.pageToken,
          sync_token = params.syncToken,
        )
      )
      .let {
        val definitions = if (includeDefinitions) definitionsOf(it.overviews) else emptyMap()
        scopeChanges(
          scope,
          ScopeRecords(survey_overviews = it.overviews, survey_definitions = definitions),
          it.next_page_token,
          it.next_sync_token,
        )
      }

  private suspend fun pageEntities(
    scope: SyncScope,
    surveyId: String,
    cursor: ScopeCursor,
    params: PageParams,
  ): ScopeChanges =
    dataService
      .ListEntities(
        ListEntitiesRequest(
          survey_id = surveyId,
          page_size = params.pageSize,
          page_token = params.pageToken,
          sync_token = params.syncToken,
          field_mask = cursor.field_mask,
        )
      )
      .let {
        scopeChanges(
          scope,
          ScopeRecords(entities = it.entities),
          it.next_page_token,
          it.next_sync_token,
        )
      }

  private suspend fun pageSubmissions(
    scope: SyncScope,
    surveyId: String,
    params: PageParams,
  ): ScopeChanges =
    dataService
      .ListSubmissions(
        ListSubmissionsRequest(
          survey_id = surveyId,
          page_size = params.pageSize,
          page_token = params.pageToken,
          sync_token = params.syncToken,
        )
      )
      .let {
        scopeChanges(
          scope,
          ScopeRecords(submissions = it.submissions),
          it.next_page_token,
          it.next_sync_token,
        )
      }

  private suspend fun pageImpactEvents(scope: SyncScope, params: PageParams): ScopeChanges =
    dataService
      .ListImpactEvents(
        ListImpactEventsRequest(
          page_size = params.pageSize,
          page_token = params.pageToken,
          sync_token = params.syncToken,
        )
      )
      .let {
        scopeChanges(
          scope,
          ScopeRecords(impact_events = it.events),
          it.next_page_token,
          it.next_sync_token,
        )
      }

  private fun scopeChanges(
    scope: SyncScope,
    records: ScopeRecords,
    nextPageToken: String,
    nextSyncToken: String,
  ): ScopeChanges =
    ScopeChanges(
      scope = scope,
      records = records,
      next_page_token = nextPageToken,
      next_sync_token = nextSyncToken,
    )

  /**
   * The saved revisions of the [overviews] that aren't deleted, leaving out those that fail with a
   * scope error (for example a survey trashed or unshared since it was listed).
   */
  private suspend fun definitionsOf(
    overviews: List<SurveyOverview>
  ): Map<String, GetSurveyResponse> = buildMap {
    for (overview in overviews) {
      if (overview.state == SurveyState.SURVEY_STATE_DELETED) continue
      runCatching { surveyService.GetSurvey(GetSurveyRequest(survey_id = overview.survey_id)) }
        .onSuccess { put(overview.survey_id, it) }
        .onFailure { e ->
          if (e is CancellationException) throw e
          scopeErrorCode(e) ?: throw e
        }
    }
  }

  public companion object {
    /** `google.rpc.Code.INVALID_ARGUMENT`. */
    public const val INVALID_ARGUMENT: Int = 3
  }
}
