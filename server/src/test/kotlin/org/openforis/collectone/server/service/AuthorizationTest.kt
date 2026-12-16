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
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.survey.AcceptSurveyInviteRequest
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.GetSurveyAclRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement

/**
 * Per-caller authorization (`docs/technical/backend/spanner-schema.md`, "Sharing Policies and
 * Access" and "Create vs. Update Authorization"), on the bundled sample seed.
 */
open class AuthorizationTest {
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

  private suspend fun listedSurveys(caller: Caller): Set<String> =
    asCaller(caller) { backend.ListSurveyOverviews(ListSurveyOverviewsRequest()) }
      .overviews
      .map { it.survey_id }
      .toSet()

  @Test
  fun surveyReads_requireARole_andOnlyOrganizersSeeCollaborators() = runTest {
    assertDenied(OUTSIDER) { backend.GetSurvey(GetSurveyRequest(survey_id = KENYA)) }

    val asCollector = asCaller(COLLECTOR) { backend.GetSurvey(GetSurveyRequest(survey_id = KENYA)) }
    assertEquals(KENYA, asCollector.survey?.survey_id)
    assertTrue(asCollector.acl?.entries.orEmpty().isEmpty())
    val asOrganizer =
      asCaller(FIELD_LEAD) { backend.GetSurveyAcl(GetSurveyAclRequest(survey_id = KENYA)) }
    assertTrue(asOrganizer.acl?.entries.orEmpty().isNotEmpty())
  }

  @Test
  fun linkAndPublicSurveys_areReadable_butNotListed() = runTest {
    asCaller(OUTSIDER) {
      assertEquals(LINK, backend.GetSurvey(GetSurveyRequest(survey_id = LINK)).survey?.survey_id)
      assertEquals(
        PUBLIC,
        backend.GetSurvey(GetSurveyRequest(survey_id = PUBLIC)).survey?.survey_id,
      )
    }

    assertTrue(listedSurveys(OUTSIDER).isEmpty())
  }

  @Test
  fun surveyLists_followOwnershipAndAclEntries() = runTest {
    assertEquals(setOf(KENYA), listedSurveys(COLLECTOR))
    assertEquals(8, listedSurveys(ADMIN).size)
  }

  @Test
  fun surveyListDeltas_leaveOutSurveysTheCallerNeverHad() = runTest {
    val token =
      asCaller(COLLECTOR) { backend.ListSurveyOverviews(ListSurveyOverviewsRequest()) }
        .next_sync_token
    asCaller(ADMIN) {
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = MEKONG,
          mutations = listOf(SurveyMutation(upsert = SurveyDef(title = "Renamed"))),
        )
      )
    }

    val delta =
      asCaller(COLLECTOR) {
        backend.ListSurveyOverviews(ListSurveyOverviewsRequest(sync_token = token))
      }
    // Survey lists read only the caller's candidate surveys, so another survey's change doesn't
    // even show up as a tombstone.
    assertTrue(delta.overviews.none { it.survey_id == MEKONG })
  }

  @Test
  fun writes_requireTheRightRole() = runTest {
    val retitle =
      MutateSurveyRequest(
        survey_id = KENYA,
        mutations = listOf(SurveyMutation(upsert = SurveyDef(title = "Mine"))),
      )
    assertDenied(COLLECTOR) { backend.MutateSurvey(retitle) }
    asCaller(FIELD_LEAD) { backend.MutateSurvey(retitle) }

    assertDenied(VIEWER) {
      backend.MutateData(MutateDataRequest(KENYA, listOf(entityCreationMutation("e-v"))))
    }
  }

  @Test
  fun batchGet_reportsPermissionDeniedPerSurvey() = runTest {
    val results =
      asCaller(OUTSIDER) {
          backend.BatchGetSurveyOverviews(
            BatchGetSurveyOverviewsRequest(survey_ids = listOf(KENYA, LINK))
          )
        }
        .results

    assertEquals(Status.Code.PERMISSION_DENIED.value(), results[0].error_code)
    assertEquals(LINK, results[1].overview?.survey_id)
  }

  @Test
  fun acceptSurveyInvite_rejectsBlankTokenAndClearsTokenOnAcceptance() = runTest {
    val blankError =
      assertFailsWith<StatusException> {
        asCaller(OUTSIDER) {
          backend.AcceptSurveyInvite(
            AcceptSurveyInviteRequest(survey_id = KENYA, invite_token = "")
          )
        }
      }
    assertEquals(Status.Code.INVALID_ARGUMENT, blankError.status.code)

    // Add a collaborator with invite_token = "secret-token".
    val inviteToken = "secret-token-123"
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
                          email = "newinvitee@example.org",
                          role = Role.ROLE_DATA_COLLECTOR,
                          invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_PENDING,
                          invite_token = inviteToken,
                        )
                      )
                  )
              )
            ),
        )
      )
    }

    val newInvitee = caller("uid-new-invitee", "newinvitee@example.org")
    val acceptResp =
      asCaller(newInvitee) {
        backend.AcceptSurveyInvite(
          AcceptSurveyInviteRequest(survey_id = KENYA, invite_token = inviteToken)
        )
      }
    // The invitee is a collector, so the response leaves out the survey's collaborators.
    assertEquals(KENYA, acceptResp.survey?.survey_id)
    assertTrue(acceptResp.acl?.entries.orEmpty().isEmpty())
    suspend fun storedEntry() =
      asCaller(FIELD_LEAD) { backend.GetSurveyAcl(GetSurveyAclRequest(survey_id = KENYA)) }
        .acl
        ?.entries
        .orEmpty()
        .first { it.email == "newinvitee@example.org" }
    val acceptedEntry = storedEntry()
    assertEquals(
      AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED,
      acceptedEntry.invitation_status,
    )
    assertEquals("", acceptedEntry.invite_token)
    assertEquals("uid-new-invitee", acceptedEntry.user_id)

    // Reusing the consumed invite token by an outsider is denied and cannot hijack the ACL entry.
    assertDenied(OUTSIDER) {
      backend.AcceptSurveyInvite(
        AcceptSurveyInviteRequest(survey_id = KENYA, invite_token = inviteToken)
      )
    }
    assertEquals("uid-new-invitee", storedEntry().user_id)
  }

  @Test
  fun surveyOrganizers_canMoveASurveyToTrash_butCollectorsCant() = runTest {
    val trash =
      MutateSurveyRequest(
        survey_id = KENYA,
        mutations =
          listOf(
            SurveyMutation(upsert = SurveyDef(trash_time = com.squareup.wire.ofEpochSecond(1L, 0L)))
          ),
      )
    assertDenied(COLLECTOR) { backend.MutateSurvey(trash) }
    assertDenied(VIEWER) { backend.MutateSurvey(trash) }

    asCaller(FIELD_LEAD) { backend.MutateSurvey(trash) }

    assertTrue(KENYA !in listedSurveys(FIELD_LEAD))
    assertTrue(KENYA !in listedSurveys(ADMIN))
  }

  companion object {
    const val KENYA = "00000033-6b50-51cd-ac94-baea2ea06d65"
    const val PUBLIC = "00000036-1a1c-5c51-997f-28b67d813aa3"
    const val LINK = "00000031-ffc6-5c8e-934c-d14ec07533ad"
    const val MEKONG = "00000035-caf4-571e-b907-f506f92666ab"

    internal fun caller(userId: String, email: String) =
      Caller(userId = userId, email = email, emailVerified = true)

    internal fun entityCreationMutation(name: String) =
      DataMutation(
        client_id = "c-$name",
        client_seq = 1L,
        entity_mutation =
          EntityMutation(
            entity_id = testId(name),
            upsert = EntityRecord(entity_id = testId(name), label = name),
          ),
      )

    val OUTSIDER = caller("uid-outsider", "outsider@example.org")
    val COLLECTOR = caller("uid-collector-one", "collector.one@example.org")
    val FIELD_LEAD = caller("uid-field-lead", "field.lead@example.org")
    val VIEWER = caller("uid-reviewer", "reviewer@example.org")
    val ADMIN = caller("uid-maya-lin", "maya.lin@collect-one.example.org").copy(isAdmin = true)
  }
}
