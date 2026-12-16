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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import org.junit.jupiter.api.Tag
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.GetMediaDownloadUrlRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.PrepareMediaUploadRequest
import org.openforis.collectone.proto.data.PrepareMediaUploadResponse
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.app.loadSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.data.SpannerTestDatabase
import org.openforis.collectone.server.media.MediaStore
import org.openforis.collectone.server.service.AuthorizationTest.Companion.ADMIN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.COLLECTOR
import org.openforis.collectone.server.service.AuthorizationTest.Companion.FIELD_LEAD
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.PUBLIC
import org.openforis.collectone.server.service.AuthorizationTest.Companion.VIEWER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.caller
import org.openforis.collectone.server.web.FailedPreconditionException

/**
 * Who may upload and download the media of submissions. Media belongs to the submission it was
 * uploaded for: a caller downloads it only if `GetSubmission` would give it that submission, and
 * the audit file of the collector's session only if it also sees the submission's contributor; a
 * caller uploads only for a submission it may change. Every refused download looks the same. On the
 * bundled sample seed, where [KENYA] is a restricted survey with [FIELD_LEAD] as an organizer and
 * [COLLECTOR] as a data collector; the tests add [OTHER_COLLECTOR] and [VIEWER].
 */
open class MediaAuthorizationTest {
  /** Objects by key, as their sizes; URLs name the method and the key. */
  protected class FakeMediaStore : MediaStore {
    val sizes = mutableMapOf<String, Long>()

    override fun uriOf(key: String) = "fake://$key"

    override fun keyOf(uri: String) =
      uri.takeIf { it.startsWith("fake://") }?.removePrefix("fake://")

    override suspend fun sizeOf(key: String) = sizes[key]

    override suspend fun uploadUrl(key: String, contentType: String) = "PUT $key"

    override suspend fun downloadUrl(key: String) = "GET $key"

    override suspend fun delete(key: String) {
      sizes.remove(key)
    }
  }

  protected val media = FakeMediaStore()

  /** A backend with [media], loaded with the bundled sample seed; overridden for other stores. */
  protected open fun newBackend(): CollectOneBackend =
    CollectOneBackend(InMemoryDataStore(loadSeed(null)), mediaStore = media)

  private val backend by lazy { newBackend() }

  private suspend fun <T> asCaller(caller: Caller, block: suspend () -> T): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  /** Adds [OTHER_COLLECTOR] and [VIEWER] to [KENYA], with [visibility] between data collectors. */
  private suspend fun shareKenya(visibility: PeerDataVisibility) {
    fun entry(caller: Caller, role: Role) =
      AclEntry(
        user_id = caller.userId,
        email = caller.email,
        role = role,
        invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED,
      )
    val acl =
      SurveyAcl(
        peer_data_visibility = visibility,
        entries =
          listOf(entry(OTHER_COLLECTOR, Role.ROLE_DATA_COLLECTOR), entry(VIEWER, Role.ROLE_VIEWER)),
      )
    asCaller(FIELD_LEAD) {
      backend.MutateSurvey(
        MutateSurveyRequest(survey_id = KENYA, mutations = listOf(SurveyMutation(acl_upsert = acl)))
      )
    }
  }

  private var mutations = 0

  private suspend fun mutate(caller: Caller, surveyId: String, upsert: SubmissionRecord) {
    val mutation =
      DataMutation(
        client_id = "c-media-${caller.userId}",
        client_seq = (++mutations).toLong(),
        submission_mutation =
          SubmissionMutation(submission_id = upsert.submission_id, upsert = upsert),
      )
    asCaller(caller) { backend.MutateData(MutateDataRequest(surveyId, listOf(mutation))) }
  }

  /**
   * [caller] records submission [name] in [surveyId]; its audit file, if any, is the file with the
   * SHA-256 [auditSha], and its answers are a record or, when [raw], a raw payload.
   */
  private suspend fun submit(
    caller: Caller,
    name: String,
    surveyId: String = KENYA,
    auditSha: String = "",
    raw: Boolean = false,
  ) {
    val metadata = RecordMetadata(audit_file_uri = if (auditSha.isEmpty()) "" else "$auditSha.csv")
    mutate(
      caller,
      surveyId,
      SubmissionRecord(
        submission_id = testId(name),
        metadata = metadata,
        record = RecordInstance(metadata = metadata).takeUnless { raw },
        raw_payload = "<data/>".encodeUtf8().takeIf { raw },
      ),
    )
  }

  private suspend fun prepare(
    caller: Caller,
    name: String,
    sha: String,
    surveyId: String = KENYA,
  ): PrepareMediaUploadResponse =
    asCaller(caller) {
      backend.PrepareMediaUpload(
        PrepareMediaUploadRequest(
          survey_id = surveyId,
          submission_id = testId(name),
          sha256_hash = sha,
          mime_type = "image/jpeg",
          byte_size = SIZE,
        )
      )
    }

  /** [caller] uploads the file [sha] for submission [name] of [surveyId]; returns its URI. */
  private suspend fun upload(
    caller: Caller,
    name: String,
    sha: String,
    surveyId: String = KENYA,
  ): String {
    val prepared = prepare(caller, name, sha, surveyId)
    assertFalse(prepared.already_exists)
    // The client sends the file to the upload URL; here the object is put in place directly.
    media.sizes[prepared.upload_url.removePrefix("PUT ")] = SIZE
    return prepared.media_uri
  }

  private suspend fun download(caller: Caller, uri: String, surveyId: String = KENYA): String =
    asCaller(caller) {
        backend.GetMediaDownloadUrl(
          GetMediaDownloadUrlRequest(survey_id = surveyId, media_uri = uri)
        )
      }
      .download_url

  private suspend fun assertDownloads(caller: Caller, uri: String) {
    assertEquals("GET ${uri.removePrefix("fake://")}", download(caller, uri), caller.userId)
  }

  /** Asserts [caller] gets the one answer there is for media it may not have. */
  private suspend fun assertNoSuchMedia(caller: Caller, uri: String, surveyId: String = KENYA) {
    val error = assertFailsWith<StatusException>(uri) { download(caller, uri, surveyId) }
    assertEquals(Status.Code.NOT_FOUND, error.status.code, uri)
    assertEquals("No such media", error.status.description, uri)
  }

  private suspend fun assertDenied(block: suspend () -> Unit) {
    val error = assertFailsWith<StatusException> { block() }
    assertEquals(Status.Code.PERMISSION_DENIED, error.status.code)
  }

  @Test
  fun author_downloadsTheMediaAndAuditFileOfItsOwnSubmission() = runTest {
    shareKenya(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)
    submit(COLLECTOR, "own", auditSha = AUDIT)
    val photo = upload(COLLECTOR, "own", PHOTO)
    val audit = upload(COLLECTOR, "own", AUDIT)

    assertDownloads(COLLECTOR, photo)
    assertDownloads(COLLECTOR, audit)
  }

  @Test
  fun anotherCollector_whereCollectorsSeeTheirOwnRecordsOnly_isRefused() = runTest {
    shareKenya(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)
    submit(COLLECTOR, "own", auditSha = AUDIT)
    val photo = upload(COLLECTOR, "own", PHOTO)
    val audit = upload(COLLECTOR, "own", AUDIT)

    assertNoSuchMedia(OTHER_COLLECTOR, photo)
    assertNoSuchMedia(OTHER_COLLECTOR, audit)
  }

  @Test
  fun viewerAndPeers_whereEveryoneSeesAllRecords_getAnswerMediaButNotTheAuditFile() = runTest {
    shareKenya(PeerDataVisibility.PEER_DATA_VISIBILITY_ALL)
    submit(COLLECTOR, "own", auditSha = AUDIT)
    val photo = upload(COLLECTOR, "own", PHOTO)
    val audit = upload(COLLECTOR, "own", AUDIT)

    for (caller in listOf(VIEWER, OTHER_COLLECTOR)) {
      assertDownloads(caller, photo)
      assertNoSuchMedia(caller, audit)
    }
  }

  @Test
  fun mediaOfARawPayloadSubmission_goesOnlyToThoseWhoSeeItsContributor() = runTest {
    shareKenya(PeerDataVisibility.PEER_DATA_VISIBILITY_ALL)
    submit(COLLECTOR, "raw", raw = true)
    val photo = upload(COLLECTOR, "raw", PHOTO)

    assertNoSuchMedia(VIEWER, photo)
    assertDownloads(COLLECTOR, photo)
    assertDownloads(FIELD_LEAD, photo)
  }

  @Test
  fun organizersAndAdministrators_getTheMediaAndAuditFileOfEverySubmission() = runTest {
    shareKenya(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)
    submit(COLLECTOR, "own", auditSha = AUDIT)
    val photo = upload(COLLECTOR, "own", PHOTO)
    val audit = upload(COLLECTOR, "own", AUDIT)

    for (caller in listOf(FIELD_LEAD, ADMIN)) {
      assertDownloads(caller, photo)
      assertDownloads(caller, audit)
    }
  }

  @Test
  fun outsider_isDenied() = runTest {
    submit(COLLECTOR, "own")
    val photo = upload(COLLECTOR, "own", PHOTO)

    assertDenied { download(OUTSIDER, photo) }
    assertDenied { prepare(OUTSIDER, "own", PHOTO) }
    assertDenied { prepare(OUTSIDER, "new", PHOTO) }
  }

  @Test
  fun mediaACallerMayNotHave_isRefusedTheSameWayWhateverTheReason() = runTest {
    shareKenya(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)
    submit(COLLECTOR, "own")
    val photo = upload(COLLECTOR, "own", PHOTO)
    submit(FIELD_LEAD, "by-organizer")
    val ofAnother = upload(FIELD_LEAD, "by-organizer", PHOTO)
    submit(COLLECTOR, "public", surveyId = PUBLIC)
    val ofAnotherSurvey = upload(COLLECTOR, "public", PHOTO, surveyId = PUBLIC)
    assertDownloads(COLLECTOR, photo)
    assertEquals(
      "GET ${ofAnotherSurvey.removePrefix("fake://")}",
      download(COLLECTOR, ofAnotherSurvey, surveyId = PUBLIC),
    )

    val refused =
      listOf(
        // Stored, of a submission the caller may not read.
        ofAnother,
        // Stored, of another survey.
        ofAnotherSurvey,
        // Not stored, of a submission the caller may read.
        photo.replace(PHOTO, AUDIT),
        // Not stored, of a submission that doesn't exist.
        photo.replace(testId("own"), testId("unknown")),
        // Not media at all.
        "fake://surveys/$KENYA/submissions/${testId("own")}/$PHOTO/extra",
        "fake://surveys/$KENYA/../$PUBLIC/submissions/${testId("public")}/$PHOTO",
        "fake://feedback/$PHOTO",
        "other://${photo.removePrefix("fake://")}",
        "",
      )
    for (uri in refused) assertNoSuchMedia(COLLECTOR, uri)
  }

  @Test
  fun mediaUploadedBeforeItsSubmission_isReadableOnceTheSubmissionIs() = runTest {
    val photo = upload(COLLECTOR, "later", PHOTO)

    assertNoSuchMedia(COLLECTOR, photo)
    assertNoSuchMedia(FIELD_LEAD, photo)

    submit(COLLECTOR, "later")

    assertDownloads(COLLECTOR, photo)
  }

  @Test
  fun mediaOfADeletedSubmission_isRefused() = runTest {
    submit(COLLECTOR, "own")
    val photo = upload(COLLECTOR, "own", PHOTO)
    mutate(COLLECTOR, KENYA, SubmissionRecord(submission_id = testId("own"), is_deleted = true))

    assertNoSuchMedia(COLLECTOR, photo)
    assertNoSuchMedia(FIELD_LEAD, photo)
  }

  @Test
  fun mediaOfASurveyInTrash_isRefused() = runTest {
    submit(COLLECTOR, "own")
    val photo = upload(COLLECTOR, "own", PHOTO)
    val trash =
      SurveyMutation(upsert = SurveyDef(trash_time = com.squareup.wire.ofEpochSecond(1L, 0L)))
    asCaller(FIELD_LEAD) {
      backend.MutateSurvey(MutateSurveyRequest(survey_id = KENYA, mutations = listOf(trash)))
    }

    assertFailsWith<FailedPreconditionException> { download(FIELD_LEAD, photo) }
  }

  @Test
  fun anObjectNotNamedAfterASubmission_isNoMediaForAnyone() = runTest {
    shareKenya(PeerDataVisibility.PEER_DATA_VISIBILITY_ALL)
    val key = "surveys/$KENYA/$PHOTO"
    media.sizes[key] = SIZE
    val unowned = media.uriOf(key)

    for (caller in listOf(ADMIN, FIELD_LEAD, COLLECTOR, OTHER_COLLECTOR, VIEWER)) {
      assertNoSuchMedia(caller, unowned)
    }
    assertDenied { download(OUTSIDER, unowned) }
  }

  @Test
  fun uploads_needADataCollector_andASubmissionTheCallerMayChange() = runTest {
    shareKenya(PeerDataVisibility.PEER_DATA_VISIBILITY_ALL)
    submit(COLLECTOR, "own")

    assertDenied { prepare(VIEWER, "own", PHOTO) }
    assertDenied { prepare(VIEWER, "new", PHOTO) }
    assertDenied { prepare(OTHER_COLLECTOR, "own", PHOTO) }
    assertTrue(prepare(COLLECTOR, "own", PHOTO).upload_url.isNotEmpty())
    assertTrue(prepare(FIELD_LEAD, "own", PHOTO).upload_url.isNotEmpty())
    // Media may arrive before its submission.
    assertTrue(prepare(OTHER_COLLECTOR, "new", PHOTO).upload_url.isNotEmpty())
    assertFailsWith<IllegalArgumentException> {
      asCaller(COLLECTOR) {
        backend.PrepareMediaUpload(
          PrepareMediaUploadRequest(
            survey_id = KENYA,
            sha256_hash = PHOTO,
            mime_type = "image/jpeg",
            byte_size = SIZE,
          )
        )
      }
    }
  }

  @Test
  fun knowingAFilesHash_doesNotGiveItToAnotherSubmission() = runTest {
    shareKenya(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)
    submit(COLLECTOR, "own")
    val photo = upload(COLLECTOR, "own", PHOTO)
    submit(OTHER_COLLECTOR, "claim")

    // The same hash for another submission is another object, which has to be uploaded.
    val claimed = prepare(OTHER_COLLECTOR, "claim", PHOTO)

    assertFalse(claimed.already_exists)
    assertNotEquals(photo, claimed.media_uri)
    assertNoSuchMedia(OTHER_COLLECTOR, claimed.media_uri)
    assertNoSuchMedia(OTHER_COLLECTOR, photo)
  }

  private companion object {
    /** A second data collector of [KENYA], once [shareKenya] has added it. */
    val OTHER_COLLECTOR = caller("uid-collector-two", "collector.two@example.org")

    val PHOTO = "ab".repeat(32)
    val AUDIT = "cd".repeat(32)
    const val SIZE = 4L
  }
}

@Tag(SPANNER_TAG)
class SpannerMediaAuthorizationTest : MediaAuthorizationTest() {
  override fun newBackend() =
    CollectOneBackend(SpannerTestDatabase.store(loadSeed(null)), mediaStore = media)
}
