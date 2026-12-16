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

import org.openforis.collectone.core.impact.ALL_USERS_ORGANIZATION_ID
import org.openforis.collectone.core.mutation.OrganizationMutations
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.GetOrganizationResponse
import org.openforis.collectone.proto.survey.JoinOrganizationRequest
import org.openforis.collectone.proto.survey.JoinOrganizationResponse
import org.openforis.collectone.proto.survey.ListOrganizationsRequest
import org.openforis.collectone.proto.survey.ListOrganizationsResponse
import org.openforis.collectone.proto.survey.MembershipStatus
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateOrganizationResponse
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationCreationPolicy
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationRole
import org.openforis.collectone.proto.survey.OrganizationServiceServer
import org.openforis.collectone.proto.survey.SearchOrganizationsRequest
import org.openforis.collectone.proto.survey.SearchOrganizationsResponse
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
        (org.listed || org.organization_id == ALL_USERS_ORGANIZATION_ID) && !org.is_deleted ->
          org.copy(members = emptyList())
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
      authorizeOrganizationMutation(orgId, stored, callerAccess)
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
      if (orgId != ALL_USERS_ORGANIZATION_ID) {
        current =
          current.copy(
            organization_creation_policy =
              OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_UNSPECIFIED
          )
      }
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

  private fun authorizeOrganizationMutation(
    orgId: String,
    stored: Organization?,
    callerAccess: Access,
  ) {
    val denial =
      when {
        stored != null && !callerAccess.manages(stored) -> Access.denied("organization $orgId")
        stored == null && orgId == ALL_USERS_ORGANIZATION_ID && !callerAccess.isAdmin ->
          Access.denied("organization $orgId")
        stored == null &&
          orgId != ALL_USERS_ORGANIZATION_ID &&
          !callerAccess.canCreateOrganization() ->
          permissionDenied("Organization creation is restricted by platform policy")
        else -> null
      }
    if (denial != null) throw denial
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
        member.status == MembershipStatus.MEMBERSHIP_STATUS_INVITED &&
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

  /**
   * Requests to join an organization, or accepts an invite to it when the request has an invite
   * token.
   *
   * The joiner is the authenticated caller, whose email must be verified; the request's `user_id`
   * and `email` apply only for the development fallback user, where no user is authenticated. A
   * join request never changes a membership the joiner already has: an invited, requested, or
   * active entry is left as stored, and the call succeeds with the caller's view of the
   * organization, so repeating it is harmless and reveals nothing new. Only a pending invite with
   * the request's token, sent to the joiner's email, activates a membership.
   */
  override suspend fun JoinOrganization(
    request: JoinOrganizationRequest
  ): JoinOrganizationResponse {
    val orgId = request.organization_id
    val authenticated = currentCaller()
    val joiner = joinerOf(authenticated, request)
    val committed = store.write { tx ->
      // The membership is read and replaced in one transaction, so a concurrent invite or approval
      // is never overwritten.
      val current = tx.organization(orgId) ?: return@write null
      val existing = current.members.filter(joiner::matches)
      val newMember = joinedMember(orgId, joiner, existing, request.invite_token)
      val written =
        if (newMember == null) {
          current
        } else {
          val updated =
            current.copy(
              members = current.members.filterNot(joiner::matches) + newMember,
              version = current.version + 1L,
            )
          val access = AccessChanges()
          tx.putOrganizationTracked(updated, access).also { tx.applyAccessChanges(access) }
        }
      // Return only what the caller may see (see Access.viewOf): a pending requester gets their
      // own membership, not the organization's member list, and only Managers get the invite
      // tokens of other members.
      JoinOutcome(
        organization = Access(tx, authenticated).viewOf(written),
        member = newMember ?: existing.firstOrNull(),
        changed = newMember != null,
      )
    }
    val outcome =
      committed.value
        ?: return JoinOrganizationResponse(
          organization = null,
          commit_timestamp = store.watermark(),
        )
    // An unchanged organization keeps the commit timestamp of its last write.
    val commitTimestamp =
      if (outcome.changed) committed.commitTimestamp
      else outcome.organization.commit_timestamp ?: store.watermark()
    return JoinOrganizationResponse(
      organization = outcome.organization.copy(commit_timestamp = commitTimestamp),
      member = outcome.member,
      commit_timestamp = commitTimestamp,
    )
  }

  /** Who is joining: the authenticated caller, identified by a verified email. */
  private fun joinerOf(authenticated: Caller?, request: JoinOrganizationRequest): Joiner {
    val caller = authenticated?.takeUnless { it.isDefault }
    if (caller == null) {
      // No user is authenticated (see Caller.isDefault), so the request names the joiner.
      val email = request.email.trim()
      if (email.isEmpty()) throw invalidArgument("email is required")
      return Joiner(userId = request.user_id, email = email)
    }
    // Memberships are keyed by email, so joining needs an email the identity provider verified.
    val email = caller.email.trim()
    if (!caller.emailVerified || email.isEmpty()) {
      throw permissionDenied(
        "Joining organization ${request.organization_id} requires a verified email"
      )
    }
    return Joiner(userId = caller.userId, email = email)
  }

  /**
   * The membership to store for [joiner], or null to leave the organization as it is. [existing]
   * holds the joiner's stored memberships.
   */
  private fun joinedMember(
    orgId: String,
    joiner: Joiner,
    existing: List<OrganizationMember>,
    token: String,
  ): OrganizationMember? =
    when {
      // Joining again never downgrades an active membership.
      existing.any { it.status == MembershipStatus.MEMBERSHIP_STATUS_ACTIVE } -> null
      token.isNotBlank() -> {
        // Only a pending invite with this exact token, sent to this email, grants membership,
        // and it grants the role the Manager invited them with.
        val invite =
          existing.firstOrNull { it.isInviteFor(joiner) && it.invite_token == token }
            ?: throw Access.denied("invite to organization $orgId")
        invite.copy(
          user_id = joiner.userId,
          status = MembershipStatus.MEMBERSHIP_STATUS_ACTIVE,
          invite_token = "",
        )
      }
      // A pending invite or an earlier request stays as stored.
      existing.isNotEmpty() -> null
      else ->
        OrganizationMember(
          user_id = joiner.userId,
          email = joiner.email,
          role = OrganizationRole.ORGANIZATION_ROLE_MEMBER,
          status = MembershipStatus.MEMBERSHIP_STATUS_REQUESTED,
        )
    }

  /** The user joining an organization. */
  private data class Joiner(val userId: String, val email: String) {
    fun hasEmail(other: String): Boolean = other.trim().equals(email, ignoreCase = true)

    /** Whether [member] is this user's membership, by user ID or email. */
    fun matches(member: OrganizationMember): Boolean =
      (userId.isNotBlank() && member.user_id == userId) || hasEmail(member.email)
  }

  /** What `JoinOrganization` reports: the caller's view, and whether the organization changed. */
  private data class JoinOutcome(
    val organization: Organization,
    val member: OrganizationMember?,
    val changed: Boolean,
  )

  /** Whether this is a pending invite sent to [joiner]'s email. */
  private fun OrganizationMember.isInviteFor(joiner: Joiner): Boolean =
    status == MembershipStatus.MEMBERSHIP_STATUS_INVITED &&
      invite_token.isNotBlank() &&
      joiner.hasEmail(email)
}
