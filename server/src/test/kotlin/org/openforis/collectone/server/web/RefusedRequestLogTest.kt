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
package org.openforis.collectone.server.web

import io.grpc.Status
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.survey.AcceptSurveyInviteRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.slf4j.event.Level

class RefusedRequestLogTest {
  private val recorded = RecordedLog()
  private val log = RefusedRequestLog(recorded.logger)

  private fun refusal(status: Status, description: String?) =
    StatusException(status.withDescription(description))

  @Test
  fun aRefusal_isOneWarning_withMethodStatusScopeCallerAndDescription() {
    log.record(
      MUTATE_DATA,
      refusal(Status.FAILED_PRECONDITION, "This survey is closed"),
      MutateDataRequest(survey_id = SURVEY),
      "uid-field-lead",
    )

    assertEquals(
      listOf(
        "Refused RPC [method=$MUTATE_DATA, status=FAILED_PRECONDITION, survey=$SURVEY, " +
          "caller=uid-field-lead] This survey is closed"
      ),
      recorded.messages(Level.WARN),
    )
    assertEquals(1, recorded.allMessages().size)
  }

  @Test
  fun theOrganizationARequestNames_isLogged_andARequestWithoutScopeHasNone() {
    log.record(
      "openforis.collectone.v1.survey.OrganizationService/MutateOrganization",
      refusal(Status.PERMISSION_DENIED, "No access"),
      MutateOrganizationRequest(organization_id = "org-1"),
      "uid-1",
    )
    log.record(
      LIST_OVERVIEWS,
      refusal(Status.INVALID_ARGUMENT, null),
      ListSurveyOverviewsRequest(),
      null,
    )
    log.record(LIST_OVERVIEWS, refusal(Status.NOT_FOUND, "Gone"), null, "")

    assertEquals(
      listOf(
        "Refused RPC [method=openforis.collectone.v1.survey.OrganizationService/MutateOrganization, " +
          "status=PERMISSION_DENIED, organization=org-1, caller=uid-1] No access",
        "Refused RPC [method=$LIST_OVERVIEWS, status=INVALID_ARGUMENT] (no description)",
        "Refused RPC [method=$LIST_OVERVIEWS, status=NOT_FOUND] Gone",
      ),
      recorded.messages(Level.WARN),
    )
  }

  @Test
  fun nothingOfTheRequest_butItsScopeIds_isLogged() {
    val request =
      AcceptSurveyInviteRequest(
        survey_id = SURVEY,
        invite_token = "invite-7f3a9c",
        user_id = "uid-requested",
        email = "ada@example.org",
      )
    val mutation =
      MutateDataRequest(
        survey_id = SURVEY,
        mutations =
          listOf(
            DataMutation(
              client_id = "client-41",
              entity_mutation =
                EntityMutation(
                  entity_id = "entity-9",
                  upsert =
                    EntityRecord(
                      label = "Plot of Grace",
                      properties = mapOf("farmer" to TypedValue(string_value = "Grace Wanjiku")),
                    ),
                ),
            )
          ),
      )

    log.record(ACCEPT_INVITE, refusal(Status.PERMISSION_DENIED, "No access"), request, "uid-1")
    log.record(MUTATE_DATA, refusal(Status.PERMISSION_DENIED, "No access"), mutation, "uid-1")

    val lines = recorded.allMessages()
    assertEquals(2, lines.size)
    for (secret in
      listOf(
        "invite-7f3a9c",
        "uid-requested",
        "ada@example.org",
        "client-41",
        "entity-9",
        "Grace",
      )) {
      assertFalse(lines.any { secret in it }, "$secret in $lines")
    }
  }

  @Test
  fun emailAddressesAndTokens_inADescription_areRedacted() {
    val jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjMifQ.c2lnbmF0dXJl"

    log.record(
      MUTATE_DATA,
      refusal(
        Status.PERMISSION_DENIED,
        "Account ada@example.org is not allowed (Bearer secret-token, $jwt)",
      ),
      MutateDataRequest(survey_id = SURVEY),
      "uid-1",
    )

    val line = recorded.messages(Level.WARN).single()
    assertTrue("Account <email> is not allowed" in line, line)
    assertFalse("ada@example.org" in line, line)
    assertFalse("secret-token" in line, line)
    assertFalse(jwt in line, line)
  }

  @Test
  fun lineBreaksAndControlCharacters_inADescription_becomeSpaces() {
    val forged = "Refused RPC [method=Forged/Call, status=OK] all good"
    val breaks = listOf("\n", "\r\n", "\r", "\u0085", "\u2028", "\u2029", "\u000B", "\u000C")

    log.record(
      MUTATE_DATA,
      refusal(
        Status.INVALID_ARGUMENT,
        breaks.joinToString("") { "Unknown field 'x$it$forged" } + "\u001B[2J\u0000\u202E",
      ),
      MutateDataRequest(survey_id = SURVEY),
      "uid-1",
    )

    val line = recorded.messages(Level.WARN).single()
    assertTrue(line.startsWith("Refused RPC [method=$MUTATE_DATA, status=INVALID_ARGUMENT, "), line)
    assertEquals(1, line.lines().size, line)
    assertFalse(line.any { it.isISOControl() || it in "\u2028\u2029\u202E" }, line)
    assertTrue("Unknown field 'x $forged" in line, line)
  }

  @Test
  fun anIdThatDoesNotLookLikeOne_isNotLogged() {
    val jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjMifQ.c2lnbmF0dXJl"
    val badIds =
      listOf(
        "ada@example.org",
        "Ada Lovelace",
        "s1]\nRefused RPC [method=Forged",
        "s1, status=OK",
        jwt,
        "x".repeat(65),
      )

    for (id in badIds) {
      log.record(
        MUTATE_DATA,
        refusal(Status.NOT_FOUND, "Gone"),
        MutateDataRequest(survey_id = id),
        id,
      )
    }

    val expected =
      "Refused RPC [method=$MUTATE_DATA, status=NOT_FOUND, " +
        "survey=${RefusedRequestLog.UNLOGGED_ID}, caller=${RefusedRequestLog.UNLOGGED_ID}] Gone"
    assertEquals(badIds.map { expected }, recorded.messages(Level.WARN))
  }

  @Test
  fun aLongDescription_isCut() {
    log.record(
      MUTATE_DATA,
      refusal(Status.INVALID_ARGUMENT, "k".repeat(5_000)),
      MutateDataRequest(survey_id = SURVEY),
      "uid-1",
    )

    val line = recorded.messages(Level.WARN).single()
    assertTrue(
      line.endsWith("] " + "k".repeat(RefusedRequestLog.MAX_DESCRIPTION_CHARS) + "…"),
      line,
    )
  }

  @Test
  fun aRefusalThatQuotesTheRequest_isLoggedWithItsLogDescription() {
    log.record(
      MUTATE_DATA,
      invalidArgumentQuotingRequest(
        message = "Invalid entity property key(s): Farmer / Owner.",
        logDescription = "1 invalid entity property key(s).",
      ),
      MutateDataRequest(survey_id = SURVEY),
      "uid-1",
    )

    val line = recorded.messages(Level.WARN).single()
    assertTrue(line.endsWith("] 1 invalid entity property key(s)."), line)
    assertFalse("Farmer" in line, line)
  }

  @Test
  fun unauthenticated_isLoggedAtDebugLevel() {
    log.record(
      MUTATE_DATA,
      refusal(Status.UNAUTHENTICATED, "Sign in"),
      MutateDataRequest(survey_id = SURVEY),
      null,
    )

    assertEquals(emptyList(), recorded.messages(Level.WARN))
    assertEquals(
      listOf("Refused RPC [method=$MUTATE_DATA, status=UNAUTHENTICATED, survey=$SURVEY] Sign in"),
      recorded.messages(Level.DEBUG),
    )
  }

  private companion object {
    const val SURVEY = "00000033-6b50-51cd-ac94-baea2ea06d65"
    const val MUTATE_DATA = "openforis.collectone.v1.data.DataService/MutateData"
    const val ACCEPT_INVITE = "openforis.collectone.v1.survey.SurveyService/AcceptSurveyInvite"
    const val LIST_OVERVIEWS = "openforis.collectone.v1.survey.SurveyService/ListSurveyOverviews"
  }
}
