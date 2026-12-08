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
package org.openforis.collectone.server.service

import io.grpc.Status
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
import openforis.collectone.v1.survey.SurveyDef
import openforis.collectone.v1.survey.SurveyOverview
import openforis.collectone.v1.survey.SurveyOverviewResult
import openforis.collectone.v1.survey.SurveyServiceServer
import openforis.collectone.v1.survey.SurveyState
import org.openforis.collectone.core.access.SurveyRole
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.currentCaller
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.data.CollectOneStoreReader
import org.openforis.collectone.server.data.ListParams
import org.openforis.collectone.server.data.SyncListSpec
import org.openforis.collectone.server.data.SyncLists
import org.openforis.collectone.server.messaging.InviteNotifier
import org.openforis.collectone.server.messaging.SurveyTopicNotifier
import org.openforis.collectone.server.web.invalidArgument

/**
 * `SurveyService`: survey catalogs and overviews, survey definitions and ACLs, survey mutations
 * (including working copies, sharing, lifecycle, and quotas), and survey invitations.
 */
internal class SurveyServiceImpl(
  private val store: CollectOneStore,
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
        spec =
          SyncListSpec(
            scopeKey = "surveys|organization_id=$orgId",
            commitTimestamp = SurveyOverview::commit_timestamp,
            id = SurveyOverview::survey_id,
            query =
              commitOrderQuery(SurveyOverview::commit_timestamp) {
                it.state != SurveyState.DELETED
              },
            watermark = r.snapshotTimestamp,
            accessEpoch = r.accessEpochOf(caller),
          ),
        records = overviews,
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

  private fun CollectOneStoreReader.getSurvey(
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
    fun CollectOneStoreReader.requireOrganizerIfExists() {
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
      throw invalidArgument("invite_token must not be blank")
    }
    val authenticated = currentCaller()
    val caller = authenticated?.takeUnless { it.isDefault }
    val userId = callerUserId(request.user_id)
    val committed = store.write { tx ->
      val targetSurvey = tx.survey(request.survey_id)
      checkNotClosed(targetSurvey, ClosedSurveyRefusal.EDITS)
      val acl = tx.acl(request.survey_id) ?: SurveyAcl(survey_id = request.survey_id)
      val matchedEntry =
        acl.entries.firstOrNull {
          it.invite_token.isNotBlank() && it.invite_token == request.invite_token
        }
      if (matchedEntry == null && !Access(tx, authenticated).isAdmin) {
        throw Access.denied("invite to survey ${request.survey_id}")
      }
      if (
        matchedEntry != null && matchedEntry.invitation_status != AclEntry.InvitationStatus.ACCEPTED
      ) {
        tx.checkSurveyMembershipQuota(
          targetSurveyId = request.survey_id,
          targetSurvey = targetSurvey,
          matchedEntry = matchedEntry,
          userId = userId,
          caller = caller,
        )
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
      // As in GetSurvey: collaborators and their invite tokens are for organizers only.
      val callerAccess = Access(tx, caller)
      val role = callerAccess.surveyRole(written.first ?: targetSurvey, written.second)
      written.first to callerAccess.viewOf(written.second, role)
    }
    val ts = committed.commitTimestamp
    topicNotifier.notifySurveyDefChanged(request.survey_id, committed.value.second.record_version)
    return AcceptSurveyInviteResponse(
      survey = committed.value.first?.copy(commit_timestamp = ts),
      acl = committed.value.second.copy(commit_timestamp = ts),
      commit_timestamp = ts,
    )
  }

  private fun CollectOneStoreReader.checkSurveyMembershipQuota(
    targetSurveyId: String,
    targetSurvey: SurveyDef?,
    matchedEntry: AclEntry,
    userId: String,
    caller: Caller?,
  ) {
    val limits = resolveEffectiveQuota(targetSurvey, targetSurvey?.organization_id)
    if (limits.max_surveys_per_user <= 0) return
    val resolvedUserId = userId.ifBlank { matchedEntry.user_id }
    val resolvedEmail =
      caller?.normalizedEmail?.takeIf { caller.emailVerified && it.isNotBlank() }
        ?: matchedEntry.email.trim().lowercase()
    val candidateSurveyIds = buildSet {
      if (resolvedUserId.isNotBlank()) addAll(surveyIdsWithAclUser(resolvedUserId))
      if (resolvedEmail.isNotBlank()) addAll(surveyIdsWithAclEmail(resolvedEmail))
    }
    val joinedCount = candidateSurveyIds.count { sid ->
      sid != targetSurveyId && hasAcceptedMembership(sid, resolvedUserId, resolvedEmail)
    }
    if (joinedCount >= limits.max_surveys_per_user) {
      throw quotaExceeded(
        "Survey membership quota exceeded: maximum surveys per user reached (${limits.max_surveys_per_user})"
      )
    }
  }

  private fun CollectOneStoreReader.hasAcceptedMembership(
    surveyId: String,
    resolvedUserId: String,
    resolvedEmail: String,
  ): Boolean {
    val survey = survey(surveyId) ?: return false
    if (survey.state == SurveyState.DELETED || survey.trash_time != null) return false
    val entries = acl(surveyId)?.entries ?: return false
    return entries.any { entry ->
      entry.invitation_status == AclEntry.InvitationStatus.ACCEPTED &&
        matchesPrincipal(entry, resolvedUserId, resolvedEmail)
    }
  }

  private fun matchesPrincipal(entry: AclEntry, userId: String, email: String): Boolean =
    (userId.isNotBlank() && entry.user_id == userId) ||
      (email.isNotBlank() && entry.email.trim().lowercase() == email)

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
