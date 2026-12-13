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
import org.junit.jupiter.api.Tag
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.GetSubmissionRequest
import org.openforis.collectone.proto.data.ListMutationLogsRequest
import org.openforis.collectone.proto.data.ListSubmissionsRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.SubmissionGeometryPolygonDef
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.forms.AuditEvent
import org.openforis.collectone.proto.forms.AuditLog
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.sync.ScopeCursor
import org.openforis.collectone.proto.sync.SyncChangesRequest
import org.openforis.collectone.proto.sync.SyncScope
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
 * Contributor identities (collector names and emails, the device identifiers and audit file
 * reference in a submission's metadata, the audit log of the collector's session, and the raw
 * payload) on submissions reach only survey organizers and each contributor on their own
 * submissions, whichever RPC returns the submission, and no one else gets an email address in a
 * submission's audit info. A caller who doesn't get them can't change them either. One test per
 * audience, on the bundled sample seed.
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

  private var changes = 0

  /**
   * [caller] records a submission named [name] in [surveyId], with its own name and email (or
   * [email]) and the identifiers of its device. Its answers are a record with the audit log of the
   * caller's session or, when [raw], a raw payload: a submission holds one or the other.
   */
  private suspend fun submit(
    caller: Caller,
    surveyId: String,
    name: String,
    email: String = caller.email,
    raw: Boolean = false,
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
                          record = recordOf(caller).takeUnless { raw },
                          raw_payload = rawPayloadOf(caller).takeIf { raw },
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

  /**
   * [caller] changes submission [name] in [surveyId] and gets the submission of the result back:
   * [upsert] replaces the whole record when it names the submission, and is merged into it
   * otherwise.
   */
  private suspend fun change(
    caller: Caller,
    surveyId: String,
    name: String,
    upsert: SubmissionRecord,
  ): SubmissionRecord {
    val mutation =
      DataMutation(
        client_id = "c-change-$name-${caller.userId}",
        client_seq = (++changes).toLong(),
        submission_mutation =
          SubmissionMutation(
            submission_id = testId(name),
            base_revision = upsert.revision,
            upsert = upsert,
          ),
      )
    val response =
      asCaller(caller) { backend.MutateData(MutateDataRequest(surveyId, listOf(mutation))) }
    return checkNotNull(response.results.single().submission)
  }

  /**
   * What `MutateData` gives [caller] for a mutation of submission [name] in [surveyId] that the
   * server has applied before: the submission as it is, unchanged.
   */
  private suspend fun replayed(caller: Caller, surveyId: String, name: String): SubmissionRecord {
    val scratch = testId("scratch-$name-${caller.userId}")
    val mutation =
      DataMutation(
        client_id = "c-replayed-$name-${caller.userId}",
        client_seq = 1L,
        submission_mutation =
          SubmissionMutation(
            submission_id = scratch,
            upsert = SubmissionRecord(submission_id = scratch),
          ),
      )
    asCaller(caller) { backend.MutateData(MutateDataRequest(surveyId, listOf(mutation))) }
    val again =
      mutation.copy(
        submission_mutation =
          SubmissionMutation(
            submission_id = testId(name),
            upsert = SubmissionRecord(target_type_label = "Parcel"),
          )
      )
    val result =
      asCaller(caller) { backend.MutateData(MutateDataRequest(surveyId, listOf(again))) }
        .results
        .single()
    assertTrue(result.duplicate)
    return checkNotNull(result.submission)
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
      assertEquals("", metadata.audit_file_uri, id)
    }
    assertNull(submission.record?.audit_log, id)
    assertNull(submission.raw_payload, id)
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
    raw: Boolean = false,
  ) {
    assertEquals("Name of ${contributor.userId}", submission.collector_name)
    assertEquals(email, submission.collector_email)
    assertEquals(
      listOf("Name of ${contributor.userId}"),
      submission.geometry_polygons.map { it.collector_name },
    )
    assertEquals(deviceOf(contributor), submission.metadata)
    assertEquals(recordOf(contributor).takeUnless { raw }, submission.record)
    assertEquals(rawPayloadOf(contributor).takeIf { raw }, submission.raw_payload)
  }

  /**
   * Every submission [caller] gets from each read RPC and from a `MutateData` result hides its
   * contributor, except [own] and the one with a raw payload the caller records here when it has
   * [own].
   */
  private suspend fun assertSeesOnlyOwnIdentity(caller: Caller, surveyId: String, own: String?) {
    val ownId = own?.let(::testId)
    val ownRawId = own?.let { assertOwnRawPayloadShown(caller, surveyId, "raw-$it") }
    val forFallback = submitForFallbackCaller(surveyId, "by-fallback", "amina@example.org")
    assertEquals("amina@example.org", forFallback.audit_info?.created_by)
    assertShown(forFallback, FALLBACK, email = "amina@example.org")
    assertHidden(get(caller, surveyId, "by-fallback"))
    val rawForFallback =
      submit(FALLBACK, surveyId, "raw-by-fallback", "amina@example.org", raw = true)
    assertShown(rawForFallback, FALLBACK, email = "amina@example.org", raw = true)
    assertHidden(get(caller, surveyId, "raw-by-fallback"))
    val listed = list(caller, surveyId)
    assertTrue(listed.any { it.submission_id != ownId }, "expected other contributors' records")
    assertTrue(listed.any { it.submission_id == testId("by-fallback") })
    assertTrue(listed.any { it.submission_id == testId("raw-by-fallback") })
    assertEquals(listed, synced(caller, surveyId))
    for (submission in listed) {
      when (submission.submission_id) {
        ownId -> {
          assertShown(submission, caller)
          assertEquals(caller.userId, submission.audit_info?.created_by)
          assertNoEmailInAuditInfo(submission)
        }
        ownRawId -> assertShown(submission, caller, raw = true)
        else -> assertHidden(submission)
      }
    }
    assertMayNotQueryByIdentity(caller, surveyId)
  }

  /**
   * [caller] records a submission named [name] with a raw payload in [surveyId], and gets it back
   * whole from the mutation and from a read. Returns the submission's ID.
   */
  private suspend fun assertOwnRawPayloadShown(
    caller: Caller,
    surveyId: String,
    name: String,
  ): String {
    assertShown(submit(caller, surveyId, name, raw = true), caller, raw = true)
    assertShown(get(caller, surveyId, name), caller, raw = true)
    return testId(name)
  }

  /** `MutateData` results for [caller] hide the contributor of the fallback caller's records. */
  private suspend fun assertMutationResultsHideOthers(caller: Caller, surveyId: String) {
    assertHidden(replayed(caller, surveyId, "by-fallback"))
    assertHidden(replayed(caller, surveyId, "raw-by-fallback"))
  }

  private suspend fun assertMayNotQueryByIdentity(caller: Caller, surveyId: String) {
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
    // A second address keeps this submission out of the query by the collector's email below.
    val rawEmail = "raw-${COLLECTOR.email}"
    val raw = submit(COLLECTOR, surveyId, "raw-by-collector", rawEmail, raw = true)
    assertShown(get(caller, surveyId, "raw-by-collector"), COLLECTOR, rawEmail, raw = true)
    val listed = list(caller, surveyId)
    assertTrue(listed.all { it.collector_name.isNotEmpty() && it.collector_email.isNotEmpty() })
    assertTrue(forFallback in listed)
    assertTrue(get(caller, surveyId, "by-collector") in listed)
    assertTrue(raw.submission_id in listed.map { it.submission_id })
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
    val relabel = SubmissionRecord(target_type_label = "Parcel")
    assertShown(change(caller, surveyId, "by-collector", relabel), COLLECTOR)
    assertShown(
      change(caller, surveyId, "raw-by-collector", relabel),
      COLLECTOR,
      rawEmail,
      raw = true,
    )
    assertShown(get(COLLECTOR, surveyId, "by-collector"), COLLECTOR)
    assertShown(get(COLLECTOR, surveyId, "raw-by-collector"), COLLECTOR, rawEmail, raw = true)
  }

  @Test
  fun anyoneOnAPublicSurvey_seesOnlyTheirOwnIdentity() = runTest {
    submit(COLLECTOR, PUBLIC, "by-collector")
    val own = submit(OUTSIDER, PUBLIC, "by-outsider")

    assertShown(own, OUTSIDER)
    assertShown(get(OUTSIDER, PUBLIC, "by-outsider"), OUTSIDER)
    assertHidden(get(OUTSIDER, PUBLIC, "by-collector"))
    assertSeesOnlyOwnIdentity(OUTSIDER, PUBLIC, own = "by-outsider")
    assertMutationResultsHideOthers(OUTSIDER, PUBLIC)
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
    // A viewer sends no mutations, so it gets no mutation results either.
    assertDenied(VIEWER) { replayed(VIEWER, KENYA, "by-fallback") }
  }

  @Test
  fun dataCollector_seesOnlyTheirOwnIdentity() = runTest {
    submit(FIELD_LEAD, KENYA, "by-organizer")
    val own = submit(COLLECTOR, KENYA, "by-collector")

    assertShown(own, COLLECTOR)
    assertShown(get(COLLECTOR, KENYA, "by-collector"), COLLECTOR)
    assertHidden(get(COLLECTOR, KENYA, "by-organizer"))
    assertSeesOnlyOwnIdentity(COLLECTOR, KENYA, own = "by-collector")
    assertMutationResultsHideOthers(COLLECTOR, KENYA)
  }

  @Test
  fun dataCollector_mayNotChangeAnotherContributorsSubmission() = runTest {
    submit(FIELD_LEAD, KENYA, "by-organizer")
    submit(FIELD_LEAD, KENYA, "raw-by-organizer", raw = true)

    for (name in listOf("by-organizer", "raw-by-organizer")) {
      val received = get(COLLECTOR, KENYA, name)
      assertHidden(received)
      assertDenied(COLLECTOR) { change(COLLECTOR, KENYA, name, received) }
      assertDenied(COLLECTOR) {
        change(COLLECTOR, KENYA, name, SubmissionRecord(target_type_label = "Parcel"))
      }
    }

    assertShown(get(FIELD_LEAD, KENYA, "by-organizer"), FIELD_LEAD)
    assertShown(get(FIELD_LEAD, KENYA, "raw-by-organizer"), FIELD_LEAD, raw = true)
  }

  @Test
  fun dataCollector_sendingBackASubmissionOfNoKnownCreator_keepsWhatItDoesNotSee() = runTest {
    submitByNoKnownCreator("by-unknown", raw = false)
    val received = get(COLLECTOR, KENYA, "by-unknown")
    assertHidden(received)

    val result = change(COLLECTOR, KENYA, "by-unknown", received.copy(entity_label = "Plot 7"))

    assertHidden(result)
    val stored = get(FIELD_LEAD, KENYA, "by-unknown")
    assertEquals("Plot 7", stored.entity_label)
    assertEquals("", stored.audit_info?.created_by)
    assertShown(stored, FALLBACK, email = "amina@example.org")
  }

  @Test
  fun dataCollector_patchingASubmissionOfNoKnownCreator_keepsWhatItDoesNotSee() = runTest {
    submitByNoKnownCreator("by-unknown", raw = false)
    val edited = RecordMetadata(instance_id = "edited", device_id = "another device")
    val otherSession = AuditLog(events = listOf(AuditEvent(event = "form save")))

    val result =
      change(
        COLLECTOR,
        KENYA,
        "by-unknown",
        SubmissionRecord(
          collector_name = "Someone else",
          collector_email = "else@example.org",
          metadata = edited,
          record = RecordInstance(metadata = edited, audit_log = otherSession),
          geometry_polygons =
            listOf(
              SubmissionGeometryPolygonDef(id = "polygon-by-unknown", collector_name = "Else")
            ),
        ),
      )

    assertHidden(result)
    assertEquals("edited", result.metadata?.instance_id)
    val stored = get(FIELD_LEAD, KENYA, "by-unknown")
    val metadata = deviceOf(FALLBACK).copy(instance_id = "edited")
    assertEquals(
      submitted(FALLBACK, "amina@example.org", "by-unknown")
        .copy(metadata = metadata, record = recordOf(FALLBACK).copy(metadata = metadata)),
      stored.contributorFields(),
    )
  }

  @Test
  fun dataCollector_changingARawPayloadOfNoKnownCreator_keepsThePayload() = runTest {
    submitByNoKnownCreator("raw-by-unknown", raw = true)
    val received = get(COLLECTOR, KENYA, "raw-by-unknown")
    assertHidden(received)

    assertHidden(change(COLLECTOR, KENYA, "raw-by-unknown", received.copy(entity_label = "Plot 7")))
    assertHidden(
      change(
        COLLECTOR,
        KENYA,
        "raw-by-unknown",
        SubmissionRecord(record = RecordInstance(form_id = "another-form")),
      )
    )

    val stored = get(FIELD_LEAD, KENYA, "raw-by-unknown")
    assertEquals("Plot 7", stored.entity_label)
    assertShown(stored, FALLBACK, email = "amina@example.org", raw = true)
  }

  @Test
  fun dataCollector_mayNotPutARawPayloadInPlaceOfARecordItDoesNotSee() = runTest {
    submitByNoKnownCreator("by-unknown", raw = false)

    assertHidden(
      change(
        COLLECTOR,
        KENYA,
        "by-unknown",
        SubmissionRecord(raw_payload = rawPayloadOf(COLLECTOR)),
      )
    )

    assertShown(get(FIELD_LEAD, KENYA, "by-unknown"), FALLBACK, email = "amina@example.org")
  }

  /**
   * The development fallback caller records submission [name] in the Kenya survey without a
   * contributor email, so the server stores no creator for it and any data collector may change it,
   * and then sets the email. No caller below organizer sees the contributor of such a submission.
   */
  private suspend fun submitByNoKnownCreator(name: String, raw: Boolean) {
    submit(FALLBACK, KENYA, name, email = "", raw = raw)
    val stored =
      change(FALLBACK, KENYA, name, SubmissionRecord(collector_email = "amina@example.org"))
    assertEquals("", stored.audit_info?.created_by)
    assertShown(stored, FALLBACK, email = "amina@example.org", raw = raw)
  }

  /** The fields of [this] that hold its contributor's identity, and nothing else. */
  private fun SubmissionRecord.contributorFields() =
    SubmissionRecord(
      collector_name = collector_name,
      collector_email = collector_email,
      geometry_polygons = geometry_polygons,
      metadata = metadata,
      record = record,
      raw_payload = raw_payload,
    )

  /** The contributor fields of the submission [name] that [submit] records for [caller]. */
  private fun submitted(caller: Caller, email: String, name: String) =
    SubmissionRecord(
      collector_name = "Name of ${caller.userId}",
      collector_email = email,
      geometry_polygons =
        listOf(
          SubmissionGeometryPolygonDef(
            id = "polygon-$name",
            collector_name = "Name of ${caller.userId}",
          )
        ),
      metadata = deviceOf(caller),
      record = recordOf(caller),
    )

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

    val response =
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

    val result = response.results.single()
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
        audit_file_uri = "audit of ${caller.userId}.csv",
      )

    /** The record [caller] submits: its device's metadata and the audit log of its session. */
    fun recordOf(caller: Caller) =
      RecordInstance(
        metadata = deviceOf(caller),
        audit_log =
          AuditLog(
            events =
              listOf(
                AuditEvent(
                  event = "question",
                  field_path = "household.age",
                  old_value = "old answer of ${caller.userId}",
                  new_value = "new answer of ${caller.userId}",
                )
              )
          ),
      )

    /** The raw payload [caller] submits, which names its device. */
    fun rawPayloadOf(caller: Caller) =
      "<data><meta><deviceID>device of ${caller.userId}</deviceID></meta></data>".encodeUtf8()
  }
}

@Tag(SPANNER_TAG)
class SpannerContributorIdentityAuthorizationTest : ContributorIdentityAuthorizationTest() {
  override fun newBackend() = SpannerTestDatabase.sampleBackend()
}
