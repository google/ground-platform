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
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import openforis.collectone.v1.data.DataMutation
import openforis.collectone.v1.data.GetSubmissionRequest
import openforis.collectone.v1.data.ListMutationLogsRequest
import openforis.collectone.v1.data.ListSubmissionsRequest
import openforis.collectone.v1.data.MutateDataRequest
import openforis.collectone.v1.data.SubmissionGeometryPolygonDef
import openforis.collectone.v1.data.SubmissionMutation
import openforis.collectone.v1.data.SubmissionRecord
import openforis.collectone.v1.forms.RecordInstance
import openforis.collectone.v1.forms.RecordMetadata
import openforis.collectone.v1.survey.AclEntry
import openforis.collectone.v1.survey.MutateSurveyRequest
import openforis.collectone.v1.survey.PeerDataVisibility
import openforis.collectone.v1.survey.Role
import openforis.collectone.v1.survey.SurveyAcl
import openforis.collectone.v1.survey.SurveyMutation
import openforis.collectone.v1.sync.ScopeCursor
import openforis.collectone.v1.sync.SyncChangesRequest
import openforis.collectone.v1.sync.SyncScope
import org.junit.jupiter.api.Tag
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.data.SpannerTestDatabase
import org.openforis.collectone.server.service.AuthorizationTest.Companion.ADMIN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.COLLECTOR
import org.openforis.collectone.server.service.AuthorizationTest.Companion.FIELD_LEAD
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.PUBLIC
import org.openforis.collectone.server.service.AuthorizationTest.Companion.VIEWER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.caller

/**
 * Contributor identities (collector names and emails, and the device identifiers in a submission's
 * metadata) on submissions reach only survey organizers and each contributor on their own
 * submissions, whichever RPC returns the submission, and no one else gets an email address in a
 * submission's audit info. One test per audience, on the bundled sample seed.
 */
open class ContributorIdentityAuthorizationTest {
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

  /**
   * [caller] records a submission named [name] in [surveyId], with its own name and email (or
   * [email]) and the identifiers of its device.
   */
  private suspend fun submit(
    caller: Caller,
    surveyId: String,
    name: String,
    email: String = caller.email,
  ): SubmissionRecord {
    val id = testId(name)
    val metadata = deviceOf(caller)
    val response =
      asCaller(caller) {
        backend.MutateData(
          MutateDataRequest(
            survey_id = surveyId,
            mutations =
              listOf(
                DataMutation(
                  client_id = "c-$name-${caller.userId}-${caller.isDefault}",
                  client_seq = 1L,
                  submission_mutation =
                    SubmissionMutation(
                      submission_id = id,
                      upsert =
                        SubmissionRecord(
                          submission_id = id,
                          collector_name = "Name of ${caller.userId}",
                          collector_email = email,
                          metadata = metadata,
                          record = RecordInstance(metadata = metadata),
                          geometry_polygons =
                            listOf(
                              SubmissionGeometryPolygonDef(
                                id = "polygon-$name",
                                collector_name = "Name of ${caller.userId}",
                              )
                            ),
                        ),
                    ),
                )
              ),
          )
        )
      }
    return checkNotNull(response.results.single().submission)
  }

  private suspend fun list(caller: Caller, surveyId: String): List<SubmissionRecord> =
    asCaller(caller) { backend.ListSubmissions(ListSubmissionsRequest(survey_id = surveyId)) }
      .submissions

  private suspend fun get(caller: Caller, surveyId: String, name: String): SubmissionRecord =
    checkNotNull(
      asCaller(caller) {
          backend.GetSubmission(
            GetSubmissionRequest(survey_id = surveyId, submission_id = testId(name))
          )
        }
        .submission
    )

  private suspend fun synced(caller: Caller, surveyId: String): List<SubmissionRecord> =
    asCaller(caller) {
        backend.SyncChanges(
          SyncChangesRequest(
            cursors = listOf(ScopeCursor(scope = SyncScope(survey_submissions = surveyId)))
          )
        )
      }
      .scopes
      .single()
      .records
      ?.submissions
      .orEmpty()

  private suspend fun updateKenyaAcl(acl: SurveyAcl) {
    asCaller(FIELD_LEAD) {
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = KENYA,
          mutations = listOf(SurveyMutation(acl_upsert = acl)),
        )
      )
    }
  }

  /**
   * The development fallback caller records a submission named [name] in [surveyId] for the
   * contributor with [email]. No user is authenticated then, so the server stores the email address
   * as the user who wrote the submission, as seed rows do.
   */
  private suspend fun submitForFallbackCaller(
    surveyId: String,
    name: String,
    email: String,
  ): SubmissionRecord {
    val stored = submit(FALLBACK, surveyId, name, email)
    assertEquals(email, stored.audit_info?.last_modified_by)
    return stored
  }

  private fun assertHidden(submission: SubmissionRecord) {
    val id = submission.submission_id
    assertEquals("", submission.collector_name, id)
    assertEquals("", submission.collector_email, id)
    assertTrue(submission.geometry_polygons.all { it.collector_name.isEmpty() }, id)
    for (metadata in listOfNotNull(submission.metadata, submission.record?.metadata)) {
      assertEquals("", metadata.device_id, id)
      assertEquals("", metadata.subscriber_id, id)
      assertEquals("", metadata.sim_serial, id)
      assertEquals("", metadata.phone_number, id)
    }
    assertNoEmailInAuditInfo(submission)
  }

  /** The users in [submission]'s audit info are opaque IDs, not email addresses. */
  private fun assertNoEmailInAuditInfo(submission: SubmissionRecord) {
    val id = submission.submission_id
    assertFalse('@' in submission.audit_info?.created_by.orEmpty(), id)
    assertFalse('@' in submission.audit_info?.last_modified_by.orEmpty(), id)
  }

  private fun assertShown(
    submission: SubmissionRecord,
    contributor: Caller,
    email: String = contributor.email,
  ) {
    assertEquals("Name of ${contributor.userId}", submission.collector_name)
    assertEquals(email, submission.collector_email)
    assertEquals(
      listOf("Name of ${contributor.userId}"),
      submission.geometry_polygons.map { it.collector_name },
    )
    assertEquals(deviceOf(contributor), submission.metadata)
    assertEquals(deviceOf(contributor), submission.record?.metadata)
  }

  /** Every submission [caller] gets from each read RPC hides its contributor, except [own]. */
  private suspend fun assertSeesOnlyOwnIdentity(caller: Caller, surveyId: String, own: String?) {
    val ownId = own?.let(::testId)
    val forFallback = submitForFallbackCaller(surveyId, "by-fallback", "amina@example.org")
    assertEquals("amina@example.org", forFallback.audit_info?.created_by)
    assertHidden(get(caller, surveyId, "by-fallback"))
    val listed = list(caller, surveyId)
    assertTrue(listed.any { it.submission_id != ownId }, "expected other contributors' records")
    assertTrue(listed.any { it.submission_id == testId("by-fallback") })
    assertEquals(listed, synced(caller, surveyId))
    for (submission in listed) {
      if (submission.submission_id == ownId) {
        assertShown(submission, caller)
        assertEquals(caller.userId, submission.audit_info?.created_by)
        assertNoEmailInAuditInfo(submission)
      } else {
        assertHidden(submission)
      }
    }
    assertDenied(caller) {
      backend.ListSubmissions(
        ListSubmissionsRequest(
          survey_id = surveyId,
          filter = mapOf("collector_email" to ADMIN.email),
        )
      )
    }
    assertDenied(caller) {
      backend.ListSubmissions(
        ListSubmissionsRequest(survey_id = surveyId, filter = mapOf("collector_name" to "x"))
      )
    }
    assertDenied(caller) {
      backend.ListSubmissions(
        ListSubmissionsRequest(survey_id = surveyId, order_by = "collector_name desc")
      )
    }
  }

  /** [caller] sees every contributor's identity in [surveyId], and may query by it. */
  private suspend fun assertSeesEveryIdentity(caller: Caller, surveyId: String) {
    submit(COLLECTOR, surveyId, "by-collector")
    assertShown(get(caller, surveyId, "by-collector"), COLLECTOR)
    val forFallback = submitForFallbackCaller(surveyId, "by-fallback", "amina@example.org")
    assertEquals("amina@example.org", forFallback.audit_info?.created_by)
    assertEquals(forFallback, get(caller, surveyId, "by-fallback"))
    assertShown(forFallback, FALLBACK, email = "amina@example.org")
    val listed = list(caller, surveyId)
    assertTrue(listed.all { it.collector_name.isNotEmpty() && it.collector_email.isNotEmpty() })
    assertTrue(forFallback in listed)
    assertTrue(get(caller, surveyId, "by-collector") in listed)
    assertEquals(listed, synced(caller, surveyId))
    val byEmail =
      asCaller(caller) {
        backend.ListSubmissions(
          ListSubmissionsRequest(
            survey_id = surveyId,
            filter = mapOf("collector_email" to COLLECTOR.email),
            order_by = "collector_name",
          )
        )
      }
    assertEquals(listOf(testId("by-collector")), byEmail.submissions.map { it.submission_id })
  }

  @Test
  fun anyoneOnAPublicSurvey_seesOnlyTheirOwnIdentity() = runTest {
    submit(COLLECTOR, PUBLIC, "by-collector")
    val own = submit(OUTSIDER, PUBLIC, "by-outsider")

    assertShown(own, OUTSIDER)
    assertShown(get(OUTSIDER, PUBLIC, "by-outsider"), OUTSIDER)
    assertHidden(get(OUTSIDER, PUBLIC, "by-collector"))
    assertSeesOnlyOwnIdentity(OUTSIDER, PUBLIC, own = "by-outsider")
  }

  @Test
  fun viewer_seesNoIdentity() = runTest {
    updateKenyaAcl(
      SurveyAcl(
        entries =
          listOf(
            AclEntry(
              user_id = VIEWER.userId,
              email = VIEWER.email,
              role = Role.VIEWER,
              invitation_status = AclEntry.InvitationStatus.ACCEPTED,
            )
          )
      )
    )
    submit(COLLECTOR, KENYA, "by-collector")

    assertHidden(get(VIEWER, KENYA, "by-collector"))
    assertSeesOnlyOwnIdentity(VIEWER, KENYA, own = null)
  }

  @Test
  fun dataCollector_seesOnlyTheirOwnIdentity() = runTest {
    submit(FIELD_LEAD, KENYA, "by-organizer")
    val own = submit(COLLECTOR, KENYA, "by-collector")

    assertShown(own, COLLECTOR)
    assertShown(get(COLLECTOR, KENYA, "by-collector"), COLLECTOR)
    assertHidden(get(COLLECTOR, KENYA, "by-organizer"))
    assertSeesOnlyOwnIdentity(COLLECTOR, KENYA, own = "by-collector")
  }

  @Test
  fun dataCollector_seesNoIdentityInAReplayedMutationResult() = runTest {
    submit(FIELD_LEAD, KENYA, "by-organizer")
    val mutation =
      DataMutation(
        client_id = "c-replayed",
        client_seq = 1L,
        submission_mutation =
          SubmissionMutation(
            submission_id = testId("by-collector"),
            upsert = SubmissionRecord(submission_id = testId("by-collector")),
          ),
      )
    asCaller(COLLECTOR) { backend.MutateData(MutateDataRequest(KENYA, listOf(mutation))) }

    val replayed =
      asCaller(COLLECTOR) {
        backend.MutateData(
          MutateDataRequest(
            KENYA,
            listOf(
              mutation.copy(
                submission_mutation =
                  SubmissionMutation(
                    submission_id = testId("by-organizer"),
                    upsert = SubmissionRecord(target_type_label = "Parcel"),
                  )
              )
            ),
          )
        )
      }

    val result = replayed.results.single()
    assertTrue(result.duplicate)
    assertHidden(checkNotNull(result.submission))
  }

  @Test
  fun dataCollector_seesNoEmailOfWhoLastChangedTheirOwnSubmission() = runTest {
    submit(COLLECTOR, KENYA, "by-collector")
    val changed = submitForFallbackCaller(KENYA, "by-collector", "amina@example.org")
    assertEquals(COLLECTOR.userId, changed.audit_info?.created_by)

    val own = get(COLLECTOR, KENYA, "by-collector")

    assertEquals("amina@example.org", own.collector_email)
    assertEquals(COLLECTOR.userId, own.audit_info?.created_by)
    assertEquals("", own.audit_info?.last_modified_by)
    assertEquals(
      listOf(own),
      list(COLLECTOR, KENYA).filter { it.submission_id == own.submission_id },
    )
    assertEquals(
      listOf(own),
      synced(COLLECTOR, KENYA).filter { it.submission_id == own.submission_id },
    )
  }

  @Test
  fun dataCollectorLimitedToOwnRecords_mayQueryByTheirOwnIdentity() = runTest {
    submit(FIELD_LEAD, KENYA, "by-organizer")
    submit(COLLECTOR, KENYA, "by-collector")
    updateKenyaAcl(SurveyAcl(peer_data_visibility = PeerDataVisibility.OWN_ONLY))

    val own =
      asCaller(COLLECTOR) {
        backend.ListSubmissions(
          ListSubmissionsRequest(
            survey_id = KENYA,
            filter = mapOf("collector_email" to COLLECTOR.email),
            order_by = "collector_name",
          )
        )
      }

    assertShown(own.submissions.single(), COLLECTOR)
    assertEquals(listOf(testId("by-collector")), list(COLLECTOR, KENYA).map { it.submission_id })
  }

  @Test
  fun submissionTokens_areNotSharedAcrossIdentityVisibility() = runTest {
    val organizerToken =
      asCaller(FIELD_LEAD) { backend.ListSubmissions(ListSubmissionsRequest(survey_id = KENYA)) }
        .next_sync_token

    val error =
      assertFailsWith<StatusException> {
        asCaller(COLLECTOR) {
          backend.ListSubmissions(
            ListSubmissionsRequest(survey_id = KENYA, sync_token = organizerToken)
          )
        }
      }

    assertEquals(Status.Code.FAILED_PRECONDITION, error.status.code)
  }

  @Test
  fun mutationLogs_nameTheirActorOnlyToOrganizers() = runTest {
    suspend fun actorNames(caller: Caller) =
      asCaller(caller) { backend.ListMutationLogs(ListMutationLogsRequest(survey_id = KENYA)) }
        .mutation_logs
        .map { it.actor_name }

    assertTrue(actorNames(FIELD_LEAD).all { it.isNotEmpty() })
    val forCollector = actorNames(COLLECTOR)
    assertTrue(forCollector.isNotEmpty())
    assertTrue(forCollector.all { it.isEmpty() })
  }

  @Test
  fun surveyOrganizer_seesEveryIdentity() = runTest { assertSeesEveryIdentity(FIELD_LEAD, KENYA) }

  @Test
  fun organizationManager_seesEveryIdentity() = runTest {
    assertSeesEveryIdentity(ORGANIZATION_MANAGER, PUBLIC)
  }

  @Test fun platformAdmin_seesEveryIdentity() = runTest { assertSeesEveryIdentity(ADMIN, KENYA) }

  private companion object {
    /** A manager of the organization of [PUBLIC], with no role on the survey itself. */
    val ORGANIZATION_MANAGER = caller("uid-organizer", "organizer@example.org")

    /** The development fallback caller: no authenticated user, so writes name no creator. */
    val FALLBACK = ADMIN.copy(isDefault = true)

    /** The identifiers of the device [caller] records submissions on. */
    fun deviceOf(caller: Caller) =
      RecordMetadata(
        device_id = "device of ${caller.userId}",
        subscriber_id = "subscriber of ${caller.userId}",
        sim_serial = "sim of ${caller.userId}",
        phone_number = "phone of ${caller.userId}",
      )
  }
}

@Tag(SPANNER_TAG)
class SpannerContributorIdentityAuthorizationTest : ContributorIdentityAuthorizationTest() {
  override fun newBackend() = SpannerTestDatabase.sampleBackend()
}
