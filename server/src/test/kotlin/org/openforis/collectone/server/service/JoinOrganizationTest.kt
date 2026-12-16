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
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.JoinOrganizationRequest
import org.openforis.collectone.proto.survey.JoinOrganizationResponse
import org.openforis.collectone.proto.survey.MembershipStatus
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationRole
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.service.AuthorizationTest.Companion.ADMIN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.COLLECTOR
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA_FOREST_SERVICE
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KFS_INVITEE
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KFS_INVITE_TOKEN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER

/**
 * `JoinOrganization`: who may join, and what a join request may change and return, on the bundled
 * sample seed.
 */
open class JoinOrganizationTest {
  /** A backend loaded with the bundled sample seed; overridden to test other stores. */
  protected open fun newBackend(): CollectOneBackend = sampleBackend()

  private val backend by lazy { newBackend() }

  private suspend fun <T> asCaller(caller: Caller, block: suspend () -> T): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  private suspend fun assertDenied(caller: Caller, block: suspend () -> Unit) {
    val error = assertFailsWith<StatusException> { asCaller(caller) { block() } }
    assertEquals(Status.Code.PERMISSION_DENIED, error.status.code)
  }

  /** Joins as [caller]; [email] and [userId] are what the request claims. */
  private suspend fun join(
    caller: Caller,
    inviteToken: String = "",
    email: String = caller.email,
    userId: String = caller.userId,
  ): JoinOrganizationResponse =
    asCaller(caller) {
      backend.JoinOrganization(
        JoinOrganizationRequest(
          organization_id = KENYA_FOREST_SERVICE,
          user_id = userId,
          email = email,
          invite_token = inviteToken,
        )
      )
    }

  private suspend fun stored(): Organization =
    checkNotNull(
      asCaller(ADMIN) {
          backend.GetOrganization(GetOrganizationRequest(organization_id = KENYA_FOREST_SERVICE))
        }
        .organization
    )

  private suspend fun invite(email: String, token: String) {
    val current = stored()
    asCaller(ADMIN) {
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = KENYA_FOREST_SERVICE,
          mutations =
            listOf(
              OrganizationMutation(
                upsert =
                  current.copy(
                    members =
                      current.members +
                        OrganizationMember(
                          email = email,
                          role = OrganizationRole.ORGANIZATION_ROLE_MEMBER,
                          status = MembershipStatus.MEMBERSHIP_STATUS_INVITED,
                          invite_token = token,
                        )
                  )
              )
            ),
        )
      )
    }
  }

  private fun Organization.memberWith(email: String): OrganizationMember? = members.singleOrNull {
    it.email == email
  }

  private fun JoinOrganizationResponse.mentions(text: String): Boolean =
    JoinOrganizationResponse.ADAPTER.encodeByteString(this).indexOf(text.encodeUtf8()) >= 0

  @Test
  fun joinRequest_withAnUnverifiedEmail_isDenied() = runTest {
    val before = stored()
    val unverified = OUTSIDER.copy(emailVerified = false)

    assertDenied(unverified) { join(unverified) }
    // Nor with the email of a member or an invitee.
    val asCollector = unverified.copy(email = COLLECTOR.email)
    assertDenied(asCollector) { join(asCollector) }
    val asInvitee = unverified.copy(email = KFS_INVITEE.email)
    assertDenied(asInvitee) { join(asInvitee) }

    assertEquals(before, stored())
  }

  @Test
  fun joinRequest_withoutAnEmail_isDenied() = runTest {
    val before = stored()
    val noEmail = OUTSIDER.copy(email = "")

    // The email the request claims doesn't stand in for the caller's.
    assertDenied(noEmail) { join(noEmail, email = COLLECTOR.email) }

    assertEquals(before, stored())
  }

  @Test
  fun inviteToken_withAnUnverifiedEmail_isDenied() = runTest {
    val before = stored()
    val unverified = KFS_INVITEE.copy(emailVerified = false)

    assertDenied(unverified) { join(unverified, inviteToken = KFS_INVITE_TOKEN) }

    assertEquals(before, stored())
  }

  @Test
  fun joinRequest_leavesAPendingInviteAsItIs() = runTest {
    // The invitee's own account is registered first, as in production.
    asCaller(KFS_INVITEE) {}
    val before = stored()
    val invite = checkNotNull(before.memberWith(KFS_INVITEE.email))
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_INVITED, invite.status)

    // By the invitee, without the token.
    val response = join(KFS_INVITEE)

    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_INVITED, response.member?.status)
    assertEquals(before, stored())

    // By someone else whose request claims the invitee's email and user ID.
    val other = join(OUTSIDER, email = KFS_INVITEE.email, userId = KFS_INVITEE.userId)

    assertEquals(OUTSIDER.email, other.member?.email)
    assertEquals(OUTSIDER.userId, other.member?.user_id)
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_REQUESTED, other.member?.status)
    val after = stored()
    assertEquals(invite, after.memberWith(KFS_INVITEE.email))
    assertEquals(
      MembershipStatus.MEMBERSHIP_STATUS_REQUESTED,
      after.memberWith(OUTSIDER.email)?.status,
    )
  }

  @Test
  fun joinRequest_leavesAnActiveMembershipAsItIs() = runTest {
    asCaller(COLLECTOR) {}
    val before = stored()
    val membership = checkNotNull(before.memberWith(COLLECTOR.email))
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_ACTIVE, membership.status)

    // By the member, with or without a token.
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_ACTIVE, join(COLLECTOR).member?.status)
    assertEquals(
      MembershipStatus.MEMBERSHIP_STATUS_ACTIVE,
      join(COLLECTOR, inviteToken = "made-up").member?.status,
    )
    assertEquals(before, stored())

    // By someone else whose request claims the member's email and user ID.
    val other = join(OUTSIDER, email = COLLECTOR.email, userId = COLLECTOR.userId)

    assertEquals(OUTSIDER.email, other.member?.email)
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_REQUESTED, other.member?.status)
    assertEquals(membership, stored().memberWith(COLLECTOR.email))
  }

  @Test
  fun joinRequest_repeated_isStoredOnce() = runTest {
    val first = join(OUTSIDER)
    val version = stored().version

    val second = join(OUTSIDER)

    assertEquals(first.member, second.member)
    assertEquals(first.commit_timestamp, second.commit_timestamp)
    val after = stored()
    assertEquals(version, after.version)
    assertEquals(1, after.members.count { it.email == OUTSIDER.email })
  }

  @Test
  fun inviteToken_withTheInvitedVerifiedEmail_activatesTheMembership() = runTest {
    val invite = checkNotNull(stored().memberWith(KFS_INVITEE.email))

    val response = join(KFS_INVITEE, inviteToken = KFS_INVITE_TOKEN)

    val member = checkNotNull(response.member)
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_ACTIVE, member.status)
    assertEquals(invite.role, member.role)
    assertEquals(KFS_INVITEE.userId, member.user_id)
    assertEquals("", member.invite_token)
    assertEquals(member, stored().memberWith(KFS_INVITEE.email))
    // The token is single-use.
    assertDenied(OUTSIDER) { join(OUTSIDER, inviteToken = KFS_INVITE_TOKEN) }
  }

  @Test
  fun inviteToken_sentToAnotherEmail_isDenied() = runTest {
    val before = stored()

    assertDenied(OUTSIDER) {
      join(OUTSIDER, inviteToken = KFS_INVITE_TOKEN, email = KFS_INVITEE.email)
    }
    // A pending request doesn't make the token theirs either.
    join(OUTSIDER)
    assertDenied(OUTSIDER) { join(OUTSIDER, inviteToken = KFS_INVITE_TOKEN) }

    assertEquals(
      before.memberWith(KFS_INVITEE.email),
      stored().memberWith(KFS_INVITEE.email),
    )
  }

  @Test
  fun response_neverHasOtherMembersInviteTokens() = runTest {
    invite("second.invitee@example.org", SECOND_INVITE_TOKEN)

    // A requester sees only their own membership, also when repeating the request.
    for (response in listOf(join(OUTSIDER), join(OUTSIDER))) {
      val organization = checkNotNull(response.organization)
      assertEquals(listOf(OUTSIDER.email), organization.members.map { it.email })
      assertFalse(response.mentions(KFS_INVITE_TOKEN))
      assertFalse(response.mentions(SECOND_INVITE_TOKEN))
    }

    // Nor does claiming an invitee's email return that invite.
    val claiming = join(OUTSIDER, email = KFS_INVITEE.email)
    assertFalse(claiming.mentions(KFS_INVITE_TOKEN))

    // An invitee who joins sees the other members, without their invite tokens.
    val joined = join(KFS_INVITEE, inviteToken = KFS_INVITE_TOKEN)
    val members = checkNotNull(joined.organization).members
    assertTrue(members.any { it.email == COLLECTOR.email })
    assertTrue(members.all { it.invite_token.isEmpty() })
    assertFalse(joined.mentions(SECOND_INVITE_TOKEN))
    // The tokens stay stored for the people they were sent to.
    assertEquals(
      SECOND_INVITE_TOKEN,
      stored().memberWith("second.invitee@example.org")?.invite_token,
    )
  }

  @Test
  fun unknownOrganization_returnsNoOrganization() = runTest {
    val response =
      asCaller(OUTSIDER) {
        backend.JoinOrganization(
          JoinOrganizationRequest(organization_id = "00000019-9999-5000-8000-000000000002")
        )
      }

    assertNull(response.organization)
    assertNull(response.member)
  }

  private companion object {
    const val SECOND_INVITE_TOKEN = "second-5d1e8b"
  }
}
