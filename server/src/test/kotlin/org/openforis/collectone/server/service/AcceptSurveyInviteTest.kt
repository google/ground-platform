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
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.proto.survey.AcceptSurveyInviteRequest
import org.openforis.collectone.proto.survey.AcceptSurveyInviteResponse
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.GetSurveyAclRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.app.loadSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.messaging.SurveyTopicNotifier
import org.openforis.collectone.server.service.AuthorizationTest.Companion.ADMIN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.FIELD_LEAD
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.caller

/**
 * `AcceptSurveyInvite`: who may accept an invitation, and what accepting writes, announces and
 * returns, on the bundled sample seed.
 */
open class AcceptSurveyInviteTest {
  /** A backend loaded with the bundled sample seed; overridden to test other stores. */
  protected open fun newBackend(notifier: SurveyTopicNotifier): CollectOneBackend =
    CollectOneBackend(InMemoryDataStore(loadSeed(null)), notifier)

  /** The record versions announced to the subscribers of a survey's definition. */
  private val announced = mutableListOf<Pair<String, Long>>()

  private val backend by lazy {
    newBackend(
      object : SurveyTopicNotifier {
        override fun notifySurveyDefChanged(surveyId: String, recordVersion: Long) {
          announced += surveyId to recordVersion
        }

        override fun notifySurveyEntitiesChanged(surveyId: String, commitTs: Instant) = Unit
      }
    )
  }

  private suspend fun <T> asCaller(caller: Caller, block: suspend () -> T): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  /** Accepts as [caller]; [email] and [userId] are what the request claims. */
  private suspend fun accept(
    caller: Caller,
    token: String,
    email: String = caller.email,
    userId: String = caller.userId,
  ): AcceptSurveyInviteResponse =
    withContext(CallerElement(caller)) {
      backend.AcceptSurveyInvite(
        AcceptSurveyInviteRequest(
          survey_id = KENYA,
          invite_token = token,
          user_id = userId,
          email = email,
        )
      )
    }

  private suspend fun assertDenied(block: suspend () -> Unit) {
    val error = assertFailsWith<StatusException> { block() }
    assertEquals(Status.Code.PERMISSION_DENIED, error.status.code)
  }

  /** The stored ACL, as an organizer of the survey reads it. */
  private suspend fun stored(): SurveyAcl =
    checkNotNull(
      asCaller(FIELD_LEAD) { backend.GetSurveyAcl(GetSurveyAclRequest(survey_id = KENYA)) }.acl
    )

  private fun SurveyAcl.entryFor(email: String): AclEntry = entries.single {
    it.email.equals(email, ignoreCase = true)
  }

  /** Adds an entry for [email] with [token] to the survey, as one of its organizers. */
  private suspend fun invite(
    email: String,
    token: String,
    status: AclEntry.InvitationStatus = AclEntry.InvitationStatus.INVITATION_STATUS_PENDING,
  ) {
    asCaller(FIELD_LEAD) {
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              SurveyMutation(
                acl_upsert =
                  SurveyAcl(
                    entries =
                      listOf(
                        AclEntry(
                          email = email,
                          role = Role.ROLE_DATA_COLLECTOR,
                          invitation_status = status,
                          invite_token = token,
                        )
                      )
                  )
              )
            ),
        )
      )
    }
  }

  /**
   * The stored ACL once [callers] are registered, with no announcement pending: registering a
   * caller binds its pending invitations, which is a write of its own.
   */
  private suspend fun storedBeforeCalls(vararg callers: Caller): SurveyAcl {
    callers.forEach { backend.registerCaller(it) }
    announced.clear()
    return stored()
  }

  private fun AcceptSurveyInviteResponse.mentions(text: String): Boolean =
    AcceptSurveyInviteResponse.ADAPTER.encodeByteString(this).indexOf(text.encodeUtf8()) >= 0

  @Test
  fun validToken_fromACallerWithAnotherEmail_isDenied_andWritesNothing() = runTest {
    invite(INVITEE.email, TOKEN)
    val before = storedBeforeCalls(OUTSIDER, ADMIN)

    assertDenied { accept(OUTSIDER, TOKEN) }
    // Claiming the invitee's email or user ID in the request doesn't help.
    assertDenied { accept(OUTSIDER, TOKEN, email = INVITEE.email, userId = INVITEE.userId) }
    // Nor does being an administrator: the invitation is still someone else's.
    assertDenied { accept(ADMIN, TOKEN) }

    assertEquals(before, stored())
    assertTrue(announced.isEmpty())
  }

  @Test
  fun validToken_fromACallerWithAnUnverifiedEmail_isDenied_andWritesNothing() = runTest {
    invite(INVITEE.email, TOKEN)
    val unverified = INVITEE.copy(emailVerified = false)
    val before = storedBeforeCalls(unverified)

    assertDenied { accept(unverified, TOKEN) }

    assertEquals(before, stored())
    assertTrue(announced.isEmpty())
  }

  @Test
  fun validToken_fromTheInvitee_acceptsTheInvitation_andClearsItsToken() = runTest {
    // The invitation's email is compared trimmed and without regard to case.
    invite("Invitee.New@Example.org", TOKEN)
    val before = storedBeforeCalls(INVITEE)

    // The request's user ID is not the caller's: the caller's is stored.
    val response = accept(INVITEE, TOKEN, userId = OUTSIDER.userId)

    val after = stored()
    val entry = after.entryFor(INVITEE.email)
    assertEquals(AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED, entry.invitation_status)
    assertEquals("", entry.invite_token)
    assertEquals(INVITEE.userId, entry.user_id)
    assertEquals(before.record_version + 1, after.record_version)
    assertEquals(listOf(KENYA to after.record_version), announced)
    assertEquals(KENYA, response.survey?.survey_id)
    assertEquals(after.record_version, response.acl?.record_version)
  }

  @Test
  fun usedToken_isDenied_andWritesNothing() = runTest {
    invite(INVITEE.email, TOKEN)
    accept(INVITEE, TOKEN)
    val before = storedBeforeCalls(INVITEE, OUTSIDER)

    assertDenied { accept(INVITEE, TOKEN) }
    assertDenied { accept(OUTSIDER, TOKEN) }

    assertEquals(before, stored())
    assertTrue(announced.isEmpty())
  }

  @Test
  fun tokenOfAnAcceptedEntry_writesNothing() = runTest {
    invite(INVITEE.email, TOKEN, status = AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED)
    val before = storedBeforeCalls(INVITEE, OUTSIDER)
    assertEquals(TOKEN, before.entryFor(INVITEE.email).invite_token)

    val response = accept(INVITEE, TOKEN)
    // Someone else can't take over the accepted entry with its token.
    assertDenied { accept(OUTSIDER, TOKEN) }

    assertEquals(before, stored())
    assertTrue(announced.isEmpty())
    // The invitee is a collector, so the response leaves out the survey's collaborators.
    assertEquals(before.record_version, response.acl?.record_version)
    assertTrue(response.acl?.entries.orEmpty().isEmpty())
    assertFalse(response.mentions(TOKEN))
  }

  @Test
  fun tokenThatMatchesNoInvitation_fromAnAdministrator_writesNothing() = runTest {
    invite(INVITEE.email, TOKEN)
    val before = storedBeforeCalls(ADMIN)

    val response = accept(ADMIN, "made-up")

    assertEquals(before, stored())
    assertTrue(announced.isEmpty())
    assertEquals(before.record_version, response.acl?.record_version)
    assertEquals(before.commit_timestamp, response.acl?.commit_timestamp)
  }

  @Test
  fun response_neverShowsOtherInvitationsToACollector() = runTest {
    invite(INVITEE.email, TOKEN)
    invite(OTHER_INVITEE_EMAIL, OTHER_TOKEN)
    storedBeforeCalls(INVITEE)

    val accepted = accept(INVITEE, TOKEN)

    assertTrue(accepted.acl?.entries.orEmpty().isEmpty())
    assertFalse(accepted.mentions(OTHER_TOKEN))
    assertFalse(accepted.mentions(OTHER_INVITEE_EMAIL))
    assertEquals(OTHER_TOKEN, stored().entryFor(OTHER_INVITEE_EMAIL).invite_token)
  }

  @Test
  fun developmentFallbackCaller_acceptsForTheInviteeTheRequestNames() = runTest {
    invite(INVITEE.email, TOKEN)
    val before = storedBeforeCalls()

    // The request names the invitee, and the invitation must still be theirs.
    assertDenied { accept(DEFAULT, TOKEN, email = OUTSIDER.email, userId = OUTSIDER.userId) }
    assertDenied { accept(DEFAULT, TOKEN, email = "", userId = INVITEE.userId) }
    assertEquals(before, stored())
    assertTrue(announced.isEmpty())

    accept(DEFAULT, TOKEN, email = INVITEE.email, userId = INVITEE.userId)

    val entry = stored().entryFor(INVITEE.email)
    assertEquals(AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED, entry.invitation_status)
    assertEquals(INVITEE.userId, entry.user_id)
    assertEquals("", entry.invite_token)
    assertEquals(1, announced.size)
  }

  private companion object {
    const val TOKEN = "kenya-invite-4f7a"
    const val OTHER_TOKEN = "kenya-invite-9c2d"
    const val OTHER_INVITEE_EMAIL = "invitee.other@example.org"
    val INVITEE = caller("uid-new-invitee", "invitee.new@example.org")

    /** The development fallback caller: no user is authenticated. */
    val DEFAULT = caller("uid-dev", "dev@example.org").copy(isDefault = true)
  }
}
