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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.JoinOrganizationRequest
import org.openforis.collectone.proto.survey.ListOrganizationsRequest
import org.openforis.collectone.proto.survey.MembershipStatus
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationRole
import org.openforis.collectone.proto.survey.SearchOrganizationsRequest
import org.openforis.collectone.server.app.loadSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.service.AuthorizationTest.Companion.COLLECTOR
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA_FOREST_SERVICE
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KFS_INVITEE
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KFS_INVITE_TOKEN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.caller

/**
 * Who sees the invite tokens of an organization's pending invites (`Access.viewOf`), through every
 * RPC that returns an organization. The organization is the sample seed's Kenya Forest Service,
 * which is listed and has a pending invite for [KFS_INVITEE], plus a second pending invite for
 * [OTHER_INVITEE] so each caller can be checked against someone else's token.
 */
class OrganizationInviteTokenVisibilityTest {
  private val backend =
    inMemoryBackend(
      loadSeed(null).let { seed ->
        seed.copy(
          organizations =
            seed.organizations.map {
              if (it.organization_id == KENYA_FOREST_SERVICE) {
                it.copy(members = it.members + OTHER_INVITE)
              } else {
                it
              }
            }
        )
      }
    )

  private suspend fun <T> asCaller(caller: Caller, block: suspend () -> T): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  private suspend fun fetched(caller: Caller): Organization =
    assertNotNull(
      asCaller(caller) {
          backend.GetOrganization(GetOrganizationRequest(organization_id = KENYA_FOREST_SERVICE))
        }
        .organization
    )

  private suspend fun listed(caller: Caller): Organization? =
    asCaller(caller) { backend.ListOrganizations(ListOrganizationsRequest()) }
      .organizations
      .singleOrNull { it.organization_id == KENYA_FOREST_SERVICE }

  private suspend fun searched(caller: Caller): Organization =
    asCaller(caller) { backend.SearchOrganizations(SearchOrganizationsRequest(query = "kenya")) }
      .organizations
      .single { it.organization_id == KENYA_FOREST_SERVICE }

  private suspend fun joined(caller: Caller): Organization =
    assertNotNull(
      asCaller(caller) {
          backend.JoinOrganization(
            JoinOrganizationRequest(organization_id = KENYA_FOREST_SERVICE, email = caller.email)
          )
        }
        .organization
    )

  private val Organization.inviteTokens: Set<String>
    get() = members.map { it.invite_token }.filter { it.isNotEmpty() }.toSet()

  private val Organization.memberEmails: Set<String>
    get() = members.map { it.email }.toSet()

  @Test
  fun anOutsider_seesNoMembersAndNoInviteTokens() = runTest {
    for (view in listOf(fetched(OUTSIDER), searched(OUTSIDER))) {
      assertEquals(emptyList(), view.members)
    }
    assertNull(listed(OUTSIDER))
  }

  @Test
  fun anOutsiderWhoRequestsToJoin_seesOnlyTheirOwnRequest() = runTest {
    val views = listOf(joined(OUTSIDER), fetched(OUTSIDER), searched(OUTSIDER))

    for (view in views + assertNotNull(listed(OUTSIDER))) {
      assertEquals(setOf(OUTSIDER.email), view.memberEmails)
      assertEquals(MembershipStatus.MEMBERSHIP_STATUS_REQUESTED, view.members.single().status)
      assertEquals(emptySet(), view.inviteTokens)
    }
  }

  @Test
  fun anInvitee_seesOnlyTheirOwnInvite_withItsToken() = runTest {
    val views =
      listOf(
        fetched(KFS_INVITEE),
        assertNotNull(listed(KFS_INVITEE)),
        searched(KFS_INVITEE),
        joined(KFS_INVITEE),
      )

    for (view in views) {
      assertEquals(setOf(KFS_INVITEE.email), view.memberEmails)
      assertEquals(setOf(KFS_INVITE_TOKEN), view.inviteTokens)
    }
  }

  @Test
  fun aPlainMember_seesTheMembers_withoutAnyInviteToken() = runTest {
    val views =
      listOf(
        fetched(COLLECTOR),
        assertNotNull(listed(COLLECTOR)),
        searched(COLLECTOR),
        joined(COLLECTOR),
      )

    for (view in views) {
      assertTrue(view.memberEmails.containsAll(ALL_MEMBER_EMAILS), "${view.memberEmails}")
      assertEquals(emptySet(), view.inviteTokens)
      // The pending invites are still listed, as invites.
      val invite = view.members.single { it.email == KFS_INVITEE.email }
      assertEquals(MembershipStatus.MEMBERSHIP_STATUS_INVITED, invite.status)
    }
  }

  @Test
  fun aManager_seesTheInviteTokens() = runTest {
    val views =
      listOf(fetched(MANAGER), assertNotNull(listed(MANAGER)), searched(MANAGER), joined(MANAGER))

    for (view in views) {
      assertTrue(view.memberEmails.containsAll(ALL_MEMBER_EMAILS), "${view.memberEmails}")
      assertEquals(ALL_INVITE_TOKENS, view.inviteTokens)
    }
  }

  @Test
  fun anAdministratorWhoIsNotAMember_seesTheInviteTokens() = runTest {
    val views =
      listOf(
        fetched(ADMINISTRATOR),
        assertNotNull(listed(ADMINISTRATOR)),
        searched(ADMINISTRATOR),
      )

    for (view in views) {
      assertTrue(view.memberEmails.containsAll(ALL_MEMBER_EMAILS), "${view.memberEmails}")
      assertEquals(ALL_INVITE_TOKENS, view.inviteTokens)
    }
  }

  @Test
  fun aMemberWhoStopsBeingAManager_noLongerSeesTheInviteTokens() = runTest {
    assertEquals(ALL_INVITE_TOKENS, fetched(MANAGER).inviteTokens)
    val organization = fetched(MANAGER)
    val demoted =
      organization.copy(
        members =
          organization.members.map {
            if (it.email == MANAGER.email) it.copy(role = OrganizationRole.ORGANIZATION_ROLE_MEMBER)
            else it
          }
      )
    asCaller(ADMINISTRATOR) {
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = KENYA_FOREST_SERVICE,
          base_version = organization.version,
          mutations = listOf(OrganizationMutation(upsert = demoted)),
        )
      )
    }

    assertEquals(emptySet(), fetched(MANAGER).inviteTokens)
  }

  private companion object {
    const val OTHER_INVITE_TOKEN = "kfs-other-41d0"
    val OTHER_INVITEE = caller("uid-other-invitee", "other.invitee@example.org")
    val OTHER_INVITE =
      OrganizationMember(
        email = OTHER_INVITEE.email,
        role = OrganizationRole.ORGANIZATION_ROLE_MEMBER,
        status = MembershipStatus.MEMBERSHIP_STATUS_INVITED,
        invite_token = OTHER_INVITE_TOKEN,
      )
    val ALL_INVITE_TOKENS = setOf(KFS_INVITE_TOKEN, OTHER_INVITE_TOKEN)

    /** An active Manager of the organization in the seed. */
    val MANAGER = caller("uid-organizer", "organizer@example.org")

    /** An administrator named by the deployment, with no membership in the organization. */
    val ADMINISTRATOR =
      Caller(
        userId = "uid-platform-admin",
        email = "platform.admin@example.org",
        emailVerified = true,
        isAdmin = true,
      )

    val ALL_MEMBER_EMAILS =
      setOf(
        MANAGER.email,
        COLLECTOR.email,
        "field.lead@example.org",
        KFS_INVITEE.email,
        OTHER_INVITEE.email,
        "james.otieno@example.org",
      )
  }
}
