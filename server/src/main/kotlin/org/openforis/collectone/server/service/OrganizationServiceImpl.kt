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

import openforis.collectone.v1.survey.GetOrganizationRequest
import openforis.collectone.v1.survey.GetOrganizationResponse
import openforis.collectone.v1.survey.JoinOrganizationRequest
import openforis.collectone.v1.survey.JoinOrganizationResponse
import openforis.collectone.v1.survey.ListOrganizationsRequest
import openforis.collectone.v1.survey.ListOrganizationsResponse
import openforis.collectone.v1.survey.MembershipStatus
import openforis.collectone.v1.survey.MutateOrganizationRequest
import openforis.collectone.v1.survey.MutateOrganizationResponse
import openforis.collectone.v1.survey.Organization
import openforis.collectone.v1.survey.OrganizationMember
import openforis.collectone.v1.survey.OrganizationMutation
import openforis.collectone.v1.survey.OrganizationRole
import openforis.collectone.v1.survey.OrganizationServiceServer
import openforis.collectone.v1.survey.SearchOrganizationsRequest
import openforis.collectone.v1.survey.SearchOrganizationsResponse
import org.openforis.collectone.core.impact.ALL_USERS_ORGANIZATION_ID
import org.openforis.collectone.core.mutation.OrganizationMutations
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.currentCaller
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.data.ListParams
import org.openforis.collectone.server.data.SyncListSpec
import org.openforis.collectone.server.data.SyncLists
import org.openforis.collectone.server.messaging.InviteNotifier
import org.openforis.collectone.server.messaging.OrganizationInviteNotification
import org.openforis.collectone.server.web.invalidArgument
import org.openforis.collectone.server.web.permissionDenied

/** `OrganizationService`: the organization directory, memberships, and organization invitations. */
internal class OrganizationServiceImpl(
  private val store: CollectOneStore,
  private val syncLists: SyncLists,
  private val inviteNotifier: InviteNotifier,
) : OrganizationServiceServer {

  override suspend fun GetOrganization(request: GetOrganizationRequest): GetOrganizationResponse {
    val caller = currentCaller()
    val org = store.read { r ->
      val org = r.organization(request.organization_id) ?: return@read null
      val access = Access(r, caller)
      when {
        access.belongsTo(org) -> access.viewOf(org)
        org.listed && !org.is_deleted -> org.copy(members = emptyList())
        else -> throw Access.denied("organization ${request.organization_id}")
      }
    }
    return GetOrganizationResponse(
      organization = org ?: Organization(organization_id = request.organization_id)
    )
  }

  override suspend fun SearchOrganizations(
    request: SearchOrganizationsRequest
  ): SearchOrganizationsResponse {
    val q = request.query.trim().lowercase()
    val caller = currentCaller()
    val matches = store.read { r ->
      val access = Access(r, caller)
      r.searchOrganizations(q)
        .filter { org ->
          org.listed &&
            !org.is_deleted &&
            (q.isEmpty() ||
              org.name.lowercase().contains(q) ||
              org.description.lowercase().contains(q))
        }
        .sortedBy { it.name.lowercase() }
        .map(access::viewOf)
    }
    val (items, next) = page(matches, request.page_size, request.page_token)
    return SearchOrganizationsResponse(organizations = items, next_page_token = next)
  }

  override suspend fun ListOrganizations(
    request: ListOrganizationsRequest
  ): ListOrganizationsResponse {
    val caller = currentCaller()
    val page = store.read { r ->
      val access = Access(r, caller)
      syncLists
        .list(
          params = ListParams(request.page_size, request.page_token, request.sync_token),
          spec =
            SyncListSpec(
              scopeKey = "organizations",
              commitTimestamp = Organization::commit_timestamp,
              id = Organization::organization_id,
              query = commitOrderQuery(Organization::commit_timestamp) { !it.is_deleted },
              watermark = r.snapshotTimestamp,
              accessEpoch = r.accessEpochOf(caller),
              visible = { access.belongsTo(it) },
            ),
          records = r.organizationCandidates(access, caller),
        )
        .let { it.copy(items = it.items.map(access::viewOf)) }
    }
    return ListOrganizationsResponse(
      organizations = page.items,
      next_page_token = page.nextPageToken,
      next_sync_token = page.nextSyncToken,
    )
  }

  override suspend fun MutateOrganization(
    request: MutateOrganizationRequest
  ): MutateOrganizationResponse {
    // The organization the request names, or, for a request that names none, the one its first
    // upsert creates. Every mutation applies to this organization, whatever ID its upsert carries.
    val orgId =
      request.organization_id.ifBlank {
        request.mutations.firstNotNullOfOrNull { m ->
          m.upsert?.organization_id?.takeIf { it.isNotBlank() }
        } ?: throw invalidArgument("organization_id must not be blank")
      }
    val caller = currentCaller()
    val committed = store.write { tx ->
      val stored = tx.organization(orgId)
      val callerAccess = Access(tx, caller)
      if (stored != null && !callerAccess.manages(stored)) {
        throw Access.denied("organization $orgId")
      }
      // Managers of the "All users" organization are administrators, so only one can create it.
      if (stored == null && orgId == ALL_USERS_ORGANIZATION_ID && !callerAccess.isAdmin) {
        throw Access.denied("organization $orgId")
      }
      // Replays are recognized in the transaction that records new mutations as applied, so
      // concurrent attempts of one mutation apply it once.
      val toApply =
        tx.newMutations("organizations/$orgId", request.mutations) {
          MutationIdentity(it.client_id, it.client_seq)
        }
      if (toApply.isEmpty()) return@write null
      if (toApply.any(::isWholeRecordUpsert)) {
        checkBaseVersion(request.base_version, stored?.version, "organization $orgId")
      }
      var current = applyOrganizationMutations(orgId, stored, toApply)
      validateEarthEngineSources(stored, current) { Access(tx, caller).isAdmin }
      // Every write bumps the version by exactly one, however many mutations the request has.
      current = current.copy(version = (stored?.version ?: 0L) + 1L)
      val access = AccessChanges()
      current = tx.putOrganizationTracked(current, access)
      tx.applyAccessChanges(access)
      tx.recordApplied(
        scope = "organizations/${current.organization_id}",
        identities = toApply.map { MutationIdentity(it.client_id, it.client_seq) },
      )
      val newInvites = collectNewOrganizationInvites(stored, current, caller)
      Access(tx, caller).viewOf(current) to newInvites
    }
    // Every mutation is a replay: report the current state.
    val (updatedOrg, newOrgInvites) = committed.value ?: return currentOrganization(orgId, caller)
    val organization = updatedOrg.copy(commit_timestamp = committed.commitTimestamp)
    if (newOrgInvites.isNotEmpty()) {
      inviteNotifier.notifyOrganizationInvites(newOrgInvites)
    }
    return MutateOrganizationResponse(
      organization_id = organization.organization_id,
      organization = organization,
      commit_timestamp = committed.commitTimestamp,
    )
  }

  private fun isWholeRecordUpsert(mutation: OrganizationMutation): Boolean {
    val upsert = mutation.upsert ?: return false
    return upsert.organization_id.isNotEmpty() && !upsert.is_deleted && mutation.delete == null
  }

  private fun applyOrganizationMutations(
    orgId: String,
    stored: Organization?,
    mutations: List<OrganizationMutation>,
  ): Organization {
    var current = stored ?: Organization(organization_id = orgId, version = 0L)
    for (mutation in mutations) {
      val up = mutation.upsert
      current =
        if (up != null && isWholeRecordUpsert(mutation)) {
          // The server owns the version; it's bumped once for the whole request below.
          up.copy(organization_id = orgId, version = current.version)
        } else {
          // A patch can't move the record: the merge copies the upsert's ID, so it's set back.
          OrganizationMutations.apply(current, mutation.delete, up).copy(organization_id = orgId)
        }
    }
    return current
  }

  private fun validateEarthEngineSources(
    stored: Organization?,
    updated: Organization,
    isAdmin: () -> Boolean,
  ) {
    val oldEeSources = stored?.imagery_sources.orEmpty().filter { it.earth_engine != null }
    val newEeSources = updated.imagery_sources.filter { it.earth_engine != null }
    if (oldEeSources != newEeSources && !isAdmin()) {
      throw permissionDenied(
        "Only platform administrators may configure Earth Engine imagery sources"
      )
    }
    for (source in newEeSources) {
      val expr = source.earth_engine?.expression
      if (expr == null || expr.result.isBlank() || expr.values.isEmpty()) {
        throw invalidArgument("Earth Engine expression must have a non-empty result and values map")
      }
    }
  }

  private fun collectNewOrganizationInvites(
    stored: Organization?,
    updated: Organization,
    caller: Caller?,
  ): List<OrganizationInviteNotification> {
    val previousInviteTokens =
      PreviousInviteTokens.of(stored?.members, { it.email }, { it.invite_token })
    return updated.members
      .filter { member ->
        member.status == MembershipStatus.INVITED &&
          previousInviteTokens.isNewInvite(member.email, member.invite_token)
      }
      .map { member ->
        val normalizedEmail = normalizedInviteEmail(member.email)
        OrganizationInviteNotification(
          idempotencyKey = "org:${updated.organization_id}:$normalizedEmail:${member.invite_token}",
          organizationId = updated.organization_id,
          organizationName = updated.name,
          recipientEmail = member.email.trim(),
          role = member.role,
          inviteToken = member.invite_token,
          inviterEmail = caller?.email.orEmpty(),
          inviterDisplayName = caller?.displayName.orEmpty(),
        )
      }
  }

  /**
   * The organization's current state, as `MutateOrganization` reports it when it changes nothing.
   */
  private suspend fun currentOrganization(
    orgId: String,
    caller: Caller?,
  ): MutateOrganizationResponse {
    // Return the caller's view (see Access.viewOf), so administrators keep their implicit Manager
    // membership in the client's copy instead of losing it on every write.
    val existing = store.read { r -> r.organization(orgId)?.let { Access(r, caller).viewOf(it) } }
    return MutateOrganizationResponse(
      organization_id = orgId,
      organization = existing,
      commit_timestamp = existing?.commit_timestamp ?: store.watermark(),
    )
  }

  override suspend fun JoinOrganization(
    request: JoinOrganizationRequest
  ): JoinOrganizationResponse {
    if (store.read { it.organization(request.organization_id) } == null) {
      return JoinOrganizationResponse(organization = null, commit_timestamp = store.watermark())
    }
    val authenticated = currentCaller()
    val caller = authenticated?.takeUnless { it.isDefault }
    val email = caller?.email?.takeIf { it.isNotBlank() } ?: request.email
    require(email.isNotBlank()) { "email is required" }
    val userId = caller?.userId ?: request.user_id
    val token = request.invite_token
    // Invites are bound to the invited email, so accepting one needs a verified email.
    if (token.isNotBlank() && caller != null && !caller.emailVerified) {
      throw Access.denied("invite to organization ${request.organization_id}")
    }
    val committed = store.write { tx ->
      val current = checkNotNull(tx.organization(request.organization_id))
      val existing = current.members.firstOrNull { it.email.equals(email, ignoreCase = true) }
      val newMember =
        when {
          // Joining again never downgrades an active membership.
          existing?.status == MembershipStatus.ACTIVE -> null
          token.isNotBlank() -> {
            // Only a pending invite with this exact token, sent to this email, grants membership,
            // and it grants the role the Manager invited them with.
            val invite =
              existing?.takeIf {
                it.status == MembershipStatus.INVITED &&
                  it.invite_token.isNotBlank() &&
                  it.invite_token == token
              } ?: throw Access.denied("invite to organization ${request.organization_id}")
            invite.copy(user_id = userId, status = MembershipStatus.ACTIVE, invite_token = "")
          }
          else ->
            OrganizationMember(
              user_id = userId,
              email = email,
              role = OrganizationRole.MEMBER,
              status = MembershipStatus.REQUESTED,
            )
        }
      val written =
        if (newMember == null) {
          current
        } else {
          val updated =
            current.copy(
              members =
                current.members.filterNot { it.email.equals(email, ignoreCase = true) } + newMember,
              version = current.version + 1L,
            )
          val access = AccessChanges()
          tx.putOrganizationTracked(updated, access).also { tx.applyAccessChanges(access) }
        }
      // Return only what the caller may see (see Access.viewOf): a pending requester gets their
      // own membership, not the organization's member list.
      Access(tx, authenticated).viewOf(written) to (newMember ?: existing)
    }
    val (organization, member) = committed.value
    return JoinOrganizationResponse(
      organization = organization.copy(commit_timestamp = committed.commitTimestamp),
      member = member,
      commit_timestamp = committed.commitTimestamp,
    )
  }
}
