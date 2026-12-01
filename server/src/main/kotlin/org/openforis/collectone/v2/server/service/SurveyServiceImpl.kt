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
package org.openforis.collectone.v2.server.service

import io.grpc.Status
import io.grpc.StatusException
import openforis.collectone.v1.survey.AcceptSurveyInviteRequest
import openforis.collectone.v1.survey.AcceptSurveyInviteResponse
import openforis.collectone.v1.survey.AclEntry
import openforis.collectone.v1.survey.BatchGetSurveyOverviewsRequest
import openforis.collectone.v1.survey.BatchGetSurveyOverviewsResponse
import openforis.collectone.v1.survey.GetSurveyAclRequest
import openforis.collectone.v1.survey.GetSurveyAclResponse
import openforis.collectone.v1.survey.GetSurveyRequest
import openforis.collectone.v1.survey.GetSurveyResponse
import openforis.collectone.v1.survey.ListSurveyOverviewsRequest
import openforis.collectone.v1.survey.ListSurveyOverviewsResponse
import openforis.collectone.v1.survey.MutateSurveyRequest
import openforis.collectone.v1.survey.MutateSurveyResponse
import openforis.collectone.v1.survey.SearchPublicSurveysRequest
import openforis.collectone.v1.survey.SearchPublicSurveysResponse
import openforis.collectone.v1.survey.SharingPolicy
import openforis.collectone.v1.survey.SurveyAcl
import openforis.collectone.v1.survey.SurveyOverview
import openforis.collectone.v1.survey.SurveyOverviewResult
import openforis.collectone.v1.survey.SurveyServiceServer
import openforis.collectone.v1.survey.SurveyState
import org.openforis.collectone.v2.core.access.SurveyRole
import org.openforis.collectone.v2.server.auth.currentCaller
import org.openforis.collectone.v2.server.data.ListParams
import org.openforis.collectone.v2.server.data.SyncLists
import org.openforis.collectone.v2.server.data.UserDataReader
import org.openforis.collectone.v2.server.data.UserDataStore
import org.openforis.collectone.v2.server.messaging.InviteNotifier
import org.openforis.collectone.v2.server.messaging.SurveyTopicNotifier

/**
 * `SurveyService`: survey catalogs and overviews, survey definitions and ACLs, survey mutations
 * (including working copies, sharing, lifecycle, and quotas), and survey invitations.
 */
internal class SurveyServiceImpl(
  private val store: UserDataStore,
  private val syncLists: SyncLists,
  private val topicNotifier: SurveyTopicNotifier,
  private val inviteNotifier: InviteNotifier,
) : SurveyServiceServer {

  override suspend fun ListSurveyOverviews(
    request: ListSurveyOverviewsRequest
  ): ListSurveyOverviewsResponse {
    val orgId = request.organization_id
    val caller = currentCaller()
    val page = store.read { r ->
      val access = Access(r, caller)
      // Surveys the caller can't list appear as tombstones, so a delta removes surveys whose
      // sharing
      // policy no longer grants access.
      val overviews =
        r.listCandidates(access, caller)
          .filter { s -> orgId.isBlank() || s.organization_id == orgId }
          .map { s ->
            val overview = r.overviewOf(s)
            if (access.listsSurvey(s, r.acl(s.survey_id))) overview
            else
              SurveyOverview(
                survey_id = s.survey_id,
                state = SurveyState.DELETED,
                commit_timestamp = overview.commit_timestamp,
                record_version = overview.record_version,
              )
          }
      syncLists.list(
        params = ListParams(request.page_size, request.page_token, request.sync_token),
        scopeKey = "surveys|organization_id=$orgId",
        records = overviews,
        commitTimestamp = SurveyOverview::commit_timestamp,
        id = SurveyOverview::survey_id,
        query =
          commitOrderQuery(SurveyOverview::commit_timestamp) { it.state != SurveyState.DELETED },
        queryFieldsSet = emptyList(),
        watermark = r.snapshotTimestamp,
        accessEpoch = r.accessEpochOf(caller),
      )
    }
    return ListSurveyOverviewsResponse(
      overviews = page.items,
      next_page_token = page.nextPageToken,
      next_sync_token = page.nextSyncToken,
    )
  }

  override suspend fun GetSurvey(request: GetSurveyRequest): GetSurveyResponse {
    val caller = currentCaller()
    return store.read { r -> r.getSurvey(request, Access(r, caller)) }
  }

  private fun UserDataReader.getSurvey(
    request: GetSurveyRequest,
    access: Access,
  ): GetSurveyResponse {
    val r = this
    val role =
      access.requireSurvey(
        request.survey_id,
        if (request.working_copy != null) SurveyRole.SURVEY_ORGANIZER else SurveyRole.VIEWER,
      )
    r.checkNotTrashed(request.survey_id)
    val saved = r.survey(request.survey_id)
    val requestedVersion = request.saved_version
    val survey =
      when {
        request.working_copy != null -> r.workingCopy(request.survey_id)
        !requestedVersion.isNullOrBlank() -> r.surveyRevision(request.survey_id, requestedVersion)
        else -> saved
      }
    return GetSurveyResponse(
      survey = survey,
      acl = r.acl(request.survey_id)?.let { access.viewOf(it, role) },
    )
  }

  override suspend fun GetSurveyAcl(request: GetSurveyAclRequest): GetSurveyAclResponse {
    val caller = currentCaller()
    return store.read { r ->
      val access = Access(r, caller)
      val role = access.requireSurvey(request.survey_id, SurveyRole.VIEWER)
      GetSurveyAclResponse(
        acl =
          access.viewOf(
            r.acl(request.survey_id) ?: SurveyAcl(survey_id = request.survey_id),
            role,
          )
      )
    }
  }

  override suspend fun MutateSurvey(request: MutateSurveyRequest): MutateSurveyResponse {
    val surveyId = request.survey_id
    val caller = currentCaller()
    // Anyone signed in may create a survey; changing one takes an organizer.
    fun UserDataReader.requireOrganizerIfExists() {
      if (survey(surveyId) != null) {
        Access(this, caller).requireSurvey(surveyId, SurveyRole.SURVEY_ORGANIZER)
      }
    }
    val committed = store.write { tx ->
      tx.requireOrganizerIfExists()
      // Replays are recognized in the transaction that records new mutations as applied, so
      // concurrent attempts of one mutation apply it once.
      val toApply =
        tx.newMutations("surveys/$surveyId", request.mutations) {
          MutationIdentity(it.client_id, it.client_seq)
        }
      if (toApply.isEmpty()) return@write null
      SurveyMutationApplier(tx, request, caller, toApply).apply()
    }
    // Every mutation is a replay: report the current state.
    val applied = committed.value ?: return currentSurvey(surveyId, request)
    val ts = committed.commitTimestamp
    if (applied.definitionChanged) {
      topicNotifier.notifySurveyDefChanged(surveyId, applied.saved.record_version)
    }
    if (applied.invites.isNotEmpty()) {
      inviteNotifier.notifySurveyInvites(applied.invites)
    }
    val survey = if (request.working_copy) applied.workingCopy ?: applied.saved else applied.saved
    return MutateSurveyResponse(
      survey_id = surveyId,
      survey = survey.copy(commit_timestamp = ts),
      acl = applied.acl.copy(commit_timestamp = ts),
      commit_timestamp = ts,
    )
  }

  /** The survey's current state, as `MutateSurvey` reports it when it changes nothing. */
  private suspend fun currentSurvey(
    surveyId: String,
    request: MutateSurveyRequest,
  ): MutateSurveyResponse {
    val response = store.read { r ->
      val existingSaved = r.survey(surveyId)
      MutateSurveyResponse(
        survey_id = surveyId,
        survey =
          if (request.working_copy) r.workingCopy(surveyId) ?: existingSaved else existingSaved,
        acl = r.acl(surveyId),
        commit_timestamp = existingSaved?.commit_timestamp,
      )
    }
    return response.commit_timestamp?.let { response }
      ?: response.copy(commit_timestamp = store.watermark())
  }

  override suspend fun AcceptSurveyInvite(
    request: AcceptSurveyInviteRequest
  ): AcceptSurveyInviteResponse {
    if (request.invite_token.isBlank()) {
      throw StatusException(
        Status.INVALID_ARGUMENT.withDescription("invite_token must not be blank")
      )
    }
    val caller = currentCaller()?.takeUnless { it.isDefault }
    val userId = callerUserId(request.user_id)
    val committed = store.write { tx ->
      val targetSurvey = tx.survey(request.survey_id)
      checkNotClosed(targetSurvey, ClosedSurveyRefusal.EDITS)
      val acl = tx.acl(request.survey_id) ?: SurveyAcl(survey_id = request.survey_id)
      val matchedEntry =
        acl.entries.firstOrNull {
          it.invite_token.isNotBlank() && it.invite_token == request.invite_token
        }
      if (
        matchedEntry != null && matchedEntry.invitation_status != AclEntry.InvitationStatus.ACCEPTED
      ) {
        val limits = tx.resolveEffectiveQuota(targetSurvey, targetSurvey?.organization_id)
        if (limits.max_surveys_per_user > 0) {
          val resolvedUserId = userId.ifBlank { matchedEntry.user_id }
          val resolvedEmail =
            caller?.normalizedEmail?.takeIf { caller.emailVerified && it.isNotBlank() }
              ?: matchedEntry.email.trim().lowercase()
          val candidateSurveyIds = buildSet {
            if (resolvedUserId.isNotBlank()) addAll(tx.surveyIdsWithAclUser(resolvedUserId))
            if (resolvedEmail.isNotBlank()) addAll(tx.surveyIdsWithAclEmail(resolvedEmail))
          }
          val joinedCount = candidateSurveyIds.count { sid ->
            if (sid == request.survey_id) return@count false
            val s = tx.survey(sid) ?: return@count false
            if (s.state == SurveyState.DELETED || s.trash_time != null) return@count false
            val sAcl = tx.acl(sid) ?: return@count false
            sAcl.entries.any { e ->
              e.invitation_status == AclEntry.InvitationStatus.ACCEPTED &&
                ((resolvedUserId.isNotBlank() && e.user_id == resolvedUserId) ||
                  (resolvedEmail.isNotBlank() && e.email.trim().lowercase() == resolvedEmail))
            }
          }
          if (joinedCount >= limits.max_surveys_per_user) {
            throw StatusException(
              Status.RESOURCE_EXHAUSTED.withDescription(
                "Survey membership quota exceeded: maximum surveys per user reached (${limits.max_surveys_per_user})"
              )
            )
          }
        }
      }
      val updatedEntries =
        acl.entries.map { entry ->
          if (entry.invite_token.isNotBlank() && entry.invite_token == request.invite_token) {
            entry.copy(
              invitation_status = AclEntry.InvitationStatus.ACCEPTED,
              invite_token = "",
              user_id = userId.ifBlank { entry.user_id },
              profile = request.profile ?: entry.profile,
            )
          } else {
            entry
          }
        }
      val access = AccessChanges()
      val written =
        tx.putAclWithRecordVersion(request.survey_id, acl.copy(entries = updatedEntries), access)
      tx.applyAccessChanges(access)
      written
    }
    val ts = committed.commitTimestamp
    topicNotifier.notifySurveyDefChanged(request.survey_id, committed.value.second.record_version)
    return AcceptSurveyInviteResponse(
      survey = committed.value.first?.copy(commit_timestamp = ts),
      acl = committed.value.second.copy(commit_timestamp = ts),
      commit_timestamp = ts,
    )
  }

  override suspend fun BatchGetSurveyOverviews(
    request: BatchGetSurveyOverviewsRequest
  ): BatchGetSurveyOverviewsResponse {
    require(request.survey_ids.size <= MAX_BATCH_SURVEY_IDS) {
      "At most $MAX_BATCH_SURVEY_IDS survey_ids per request"
    }
    val caller = currentCaller()
    return store.read { r ->
      val access = Access(r, caller)
      BatchGetSurveyOverviewsResponse(
        results =
          request.survey_ids.map { id ->
            val saved = r.survey(id)
            when {
              saved == null ->
                SurveyOverviewResult(survey_id = id, error_code = Status.Code.NOT_FOUND.value())
              // A purged survey's tombstone tells every former holder it's gone.
              saved.state != SurveyState.DELETED &&
                access.surveyRole(saved, r.acl(id)) == SurveyRole.NONE ->
                SurveyOverviewResult(
                  survey_id = id,
                  error_code = Status.Code.PERMISSION_DENIED.value(),
                )
              else -> SurveyOverviewResult(survey_id = id, overview = r.overviewOf(saved))
            }
          }
      )
    }
  }

  override suspend fun SearchPublicSurveys(
    request: SearchPublicSurveysRequest
  ): SearchPublicSurveysResponse {
    val q = request.query.trim().lowercase()
    val matching = store.read { r ->
      r.searchPublicSurveys(q)
        .filter { s ->
          r.acl(s.survey_id)?.sharing_policy == SharingPolicy.PUBLIC &&
            s.trash_time == null &&
            s.state != SurveyState.DELETED &&
            (q.isEmpty() ||
              s.title.lowercase().contains(q) ||
              s.description.lowercase().contains(q))
        }
        .sortedBy { it.survey_id }
        .map { s -> r.overviewOf(s) }
    }
    val (items, nextPageToken) = page(matching, request.page_size, request.page_token)
    return SearchPublicSurveysResponse(overviews = items, next_page_token = nextPageToken)
  }

  companion object {
    /** Largest number of IDs served by one `BatchGetSurveyOverviews` request. */
    const val MAX_BATCH_SURVEY_IDS: Int = 100

    /** Maximum number of map features attached to a catalog `SurveyOverview`. */
    const val MAX_OVERVIEW_THUMBNAIL_FEATURES: Int = 150

    internal const val DEFAULT_THUMBNAIL_COLOR_HEX: Long = 0xFF2E7D32L
  }
}
