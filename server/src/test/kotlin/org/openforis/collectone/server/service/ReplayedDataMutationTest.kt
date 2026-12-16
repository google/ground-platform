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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.GetEntityRequest
import org.openforis.collectone.proto.data.GetSubmissionRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.MutateDataResponse
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.service.AuthorizationTest.Companion.COLLECTOR
import org.openforis.collectone.server.service.AuthorizationTest.Companion.FIELD_LEAD
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.caller

/**
 * Replayed `MutateData` mutations: a replay reports the target record's current state only to a
 * caller who could read that record, on the bundled sample seed.
 */
open class ReplayedDataMutationTest {
  /** A backend loaded with the bundled sample seed; overridden to test other stores. */
  protected open fun newBackend(): CollectOneBackend = sampleBackend()

  private val backend by lazy { newBackend() }

  private val entityId = testId("replay-entity")
  private val submissionId = testId("replay-submission")

  /** The mutations with which [COLLECTOR] creates an entity and a submission on it. */
  private val collectorMutations =
    listOf(
      DataMutation(
        client_id = COLLECTOR_CLIENT,
        client_seq = 1L,
        entity_mutation =
          EntityMutation(
            entity_id = entityId,
            upsert =
              EntityRecord(entity_id = entityId, label = ENTITY_LABEL, is_field_created = true),
          ),
      ),
      DataMutation(
        client_id = COLLECTOR_CLIENT,
        client_seq = 2L,
        submission_mutation =
          SubmissionMutation(
            submission_id = submissionId,
            upsert =
              SubmissionRecord(
                submission_id = submissionId,
                entity_id = entityId,
                collector_name = COLLECTOR_NAME,
                collector_email = COLLECTOR.email,
              ),
          ),
      ),
    )

  private suspend fun <T> asCaller(caller: Caller, block: suspend () -> T): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  private suspend fun mutate(caller: Caller, mutations: List<DataMutation>): MutateDataResponse =
    asCaller(caller) {
      backend.MutateData(MutateDataRequest(survey_id = KENYA, mutations = mutations))
    }

  private suspend fun updateAcl(acl: SurveyAcl) {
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
   * [COLLECTOR] creates its records on the survey, where [OTHER_COLLECTOR] also collects data and
   * collectors see records as [visibility] says.
   */
  private suspend fun collectorCreatesRecords(visibility: PeerDataVisibility) {
    updateAcl(
      SurveyAcl(
        peer_data_visibility = visibility,
        entries =
          listOf(
            AclEntry(
              user_id = OTHER_COLLECTOR.userId,
              email = OTHER_COLLECTOR.email,
              role = Role.ROLE_DATA_COLLECTOR,
              invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED,
            )
          ),
      )
    )
    val created = mutate(COLLECTOR, collectorMutations)
    assertTrue(created.results.none { it.duplicate })
  }

  private fun MutateDataResponse.mentions(text: String): Boolean =
    MutateDataResponse.ADAPTER.encodeByteString(this).indexOf(text.encodeUtf8()) >= 0

  @Test
  fun replayOfOwnRecords_returnsThem() = runTest {
    collectorCreatesRecords(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)

    val replayed = mutate(COLLECTOR, collectorMutations)

    assertTrue(replayed.results.all { it.duplicate })
    assertEquals(ENTITY_LABEL, replayed.results[0].entity?.label)
    val submission = assertNotNull(replayed.results[1].submission)
    assertEquals(submissionId, submission.submission_id)
    assertEquals(COLLECTOR_NAME, submission.collector_name)
    assertNotNull(replayed.results[1].commit_timestamp)
  }

  @Test
  fun replayNamingAnotherCollectorsRecords_whereCollectorsSeeOnlyTheirOwn_returnsNoRecord() =
    runTest {
      collectorCreatesRecords(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)

      // The other collector can't read these records, replaying their mutations or not.
      asCaller(OTHER_COLLECTOR) {
        assertEquals(
          "",
          backend
            .GetEntity(GetEntityRequest(survey_id = KENYA, entity_id = entityId))
            .entity
            ?.label,
        )
        val read =
          backend.GetSubmission(
            GetSubmissionRequest(survey_id = KENYA, submission_id = submissionId)
          )
        assertEquals("", read.submission?.entity_id)
      }
      val replayed = mutate(OTHER_COLLECTOR, collectorMutations)

      assertEquals(2, replayed.results.size)
      for (result in replayed.results) {
        assertTrue(result.duplicate)
        assertNull(result.entity)
        assertNull(result.submission)
        assertNull(result.commit_timestamp)
      }
      assertFalse(replayed.mentions(ENTITY_LABEL))
      assertFalse(replayed.mentions(COLLECTOR_NAME))
      assertFalse(replayed.mentions(COLLECTOR.email))
    }

  @Test
  fun replayNamingAnotherCollectorsRecord_besideANewMutation_returnsOnlyTheNewRecord() = runTest {
    collectorCreatesRecords(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)
    val ownEntityId = testId("replay-own-entity")
    val own =
      DataMutation(
        client_id = "c-replay-other",
        client_seq = 1L,
        entity_mutation =
          EntityMutation(
            entity_id = ownEntityId,
            upsert = EntityRecord(entity_id = ownEntityId, label = "Own", is_field_created = true),
          ),
      )

    val mixed = mutate(OTHER_COLLECTOR, collectorMutations + own)

    assertEquals(listOf(true, true, false), mixed.results.map { it.duplicate })
    assertTrue(mixed.results.take(2).all { it.entity == null && it.submission == null })
    assertEquals(ownEntityId, mixed.results[2].entity?.entity_id)
    assertFalse(mixed.mentions(ENTITY_LABEL))
    assertFalse(mixed.mentions(COLLECTOR_NAME))
  }

  @Test
  fun replayNamingAnotherCollectorsRecords_whereCollectorsSeeAll_hidesTheContributor() = runTest {
    collectorCreatesRecords(PeerDataVisibility.PEER_DATA_VISIBILITY_ALL)

    val replayed = mutate(OTHER_COLLECTOR, collectorMutations)

    assertEquals(ENTITY_LABEL, replayed.results[0].entity?.label)
    val submission = assertNotNull(replayed.results[1].submission)
    assertEquals(submissionId, submission.submission_id)
    assertEquals("", submission.collector_name)
    assertEquals("", submission.collector_email)
  }

  @Test
  fun replayByAnOrganizer_returnsACollectorsRecords() = runTest {
    collectorCreatesRecords(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)

    val replayed = mutate(FIELD_LEAD, collectorMutations)

    assertTrue(replayed.results.all { it.duplicate })
    assertEquals(ENTITY_LABEL, replayed.results[0].entity?.label)
    val submission = assertNotNull(replayed.results[1].submission)
    assertEquals(COLLECTOR_NAME, submission.collector_name)
    assertEquals(COLLECTOR.email, submission.collector_email)
  }

  @Test
  fun replayByAnOutsider_isDenied() = runTest {
    collectorCreatesRecords(PeerDataVisibility.PEER_DATA_VISIBILITY_OWN_ONLY)

    val error = assertFailsWith<StatusException> { mutate(OUTSIDER, collectorMutations) }

    assertEquals(Status.Code.PERMISSION_DENIED, error.status.code)
  }

  private companion object {
    const val COLLECTOR_CLIENT = "c-replay-collector"
    const val ENTITY_LABEL = "Replay Plot Kiambu"
    const val COLLECTOR_NAME = "Collector One Replay"
    val OTHER_COLLECTOR = caller("uid-collector-two", "collector.two@example.org")
  }
}
