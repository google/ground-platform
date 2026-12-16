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
import org.openforis.collectone.proto.data.AcquirePlotLockRequest
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.ImpactEvent
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.ListMutationLogsRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.RecordImpactEventsRequest
import org.openforis.collectone.proto.data.ReleasePlotLockRequest
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.service.AuthorizationTest.Companion.ADMIN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.COLLECTOR
import org.openforis.collectone.server.service.AuthorizationTest.Companion.FIELD_LEAD
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA_FOREST_SERVICE
import org.openforis.collectone.server.service.AuthorizationTest.Companion.LINK
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER
import org.openforis.collectone.server.service.AuthorizationTest.Companion.caller
import org.openforis.collectone.server.service.AuthorizationTest.Companion.entityCreationMutation

/**
 * Per-caller data, entity, submission, plot-lock, impact, and mutation-log authorization, on the
 * bundled sample seed.
 */
open class DataAuthorizationTest {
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

  private suspend fun firstPredefinedKenyaEntity(): EntityRecord =
    asCaller(ADMIN) { backend.ListEntities(ListEntitiesRequest(survey_id = KENYA)) }
      .entities
      .first { !it.is_field_created }

  private suspend fun createCollectorFieldEntityAndSubmission(
    entityId: String,
    submissionId: String,
  ) {
    asCaller(COLLECTOR) {
      backend.MutateData(
        MutateDataRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              DataMutation(
                client_id = "c-col-field-ent",
                client_seq = 102L,
                entity_mutation =
                  EntityMutation(
                    entity_id = entityId,
                    upsert =
                      EntityRecord(
                        entity_id = entityId,
                        label = "Collector Plot",
                        is_field_created = true,
                      ),
                  ),
              ),
              DataMutation(
                client_id = "c-col-sub",
                client_seq = 103L,
                submission_mutation =
                  SubmissionMutation(
                    submission_id = submissionId,
                    upsert =
                      SubmissionRecord(
                        submission_id = submissionId,
                        entity_id = entityId,
                      ),
                  ),
              ),
            ),
        )
      )
    }
  }

  private suspend fun addCollectorToKenya(collector: Caller) {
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
                          user_id = collector.userId,
                          email = collector.email,
                          role = Role.ROLE_DATA_COLLECTOR,
                          invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED,
                        )
                      )
                  )
              )
            ),
        )
      )
    }
  }

  @Test
  fun newRecords_areAttributedToTheCaller() = runTest {
    val created =
      asCaller(COLLECTOR) {
        backend.MutateData(MutateDataRequest(KENYA, listOf(entityCreationMutation("e-c"))))
      }

    assertEquals("uid-collector-one", created.results.single().entity?.audit_info?.created_by)
  }

  @Test
  fun ownOnlyVisibility_limitsCollectorsToTheirOwnRecords() = runTest {
    val seedEntity =
      asCaller(ADMIN) { backend.ListEntities(ListEntitiesRequest(survey_id = LINK)) }
        .entities
        .first()
    asCaller(OUTSIDER) {
      backend.MutateData(MutateDataRequest(LINK, listOf(entityCreationMutation("e-own"))))
      val visible = backend.ListEntities(ListEntitiesRequest(survey_id = LINK)).entities
      assertEquals(listOf(testId("e-own")), visible.map { it.entity_id })
    }
    assertDenied(OUTSIDER) {
      backend.MutateData(
        MutateDataRequest(
          LINK,
          listOf(
            DataMutation(
              client_id = "c-outsider",
              client_seq = 2L,
              entity_mutation =
                EntityMutation(
                  entity_id = seedEntity.entity_id,
                  upsert = EntityRecord(label = "Mine"),
                ),
            )
          ),
        )
      )
    }
    val all = asCaller(ADMIN) { backend.ListEntities(ListEntitiesRequest(survey_id = LINK)) }
    assertTrue(all.entities.size > 1)
  }

  @Test
  fun peerDataVisibilityFlips_invalidateFilteredCollectorsDataTokens() = runTest {
    val collectorToken =
      asCaller(COLLECTOR) { backend.ListEntities(ListEntitiesRequest(survey_id = KENYA)) }
        .next_sync_token
    val organizerToken =
      asCaller(FIELD_LEAD) { backend.ListEntities(ListEntitiesRequest(survey_id = KENYA)) }
        .next_sync_token

    asCaller(FIELD_LEAD) {
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              SurveyMutation(
                acl_upsert =
                  SurveyAcl(
                    peer_data_visibility =
                      org.openforis.collectone.proto.survey.PeerDataVisibility
                        .PEER_DATA_VISIBILITY_OWN_ONLY
                  )
              )
            ),
        )
      )
    }

    val error =
      assertFailsWith<StatusException> {
        asCaller(COLLECTOR) {
          backend.ListEntities(ListEntitiesRequest(survey_id = KENYA, sync_token = collectorToken))
        }
      }
    assertEquals(Status.Code.FAILED_PRECONDITION, error.status.code)
    // Organizers see every record either way, so their tokens stay valid.
    asCaller(FIELD_LEAD) {
      backend.ListEntities(ListEntitiesRequest(survey_id = KENYA, sync_token = organizerToken))
    }
  }

  @Test
  fun mutateData_collectorCannotModifyOrDeletePredefinedEntity() = runTest {
    val seedEntity = firstPredefinedKenyaEntity()

    assertDenied(COLLECTOR) {
      backend.MutateData(
        MutateDataRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              DataMutation(
                client_id = "c-collector-predefined",
                client_seq = 100L,
                entity_mutation =
                  EntityMutation(
                    entity_id = seedEntity.entity_id,
                    upsert = EntityRecord(label = "Hacked Predefined"),
                  ),
              )
            ),
        )
      )
    }
    assertDenied(COLLECTOR) {
      backend.MutateData(
        MutateDataRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              DataMutation(
                client_id = "c-collector-delete-predefined",
                client_seq = 101L,
                entity_mutation =
                  EntityMutation(
                    entity_id = seedEntity.entity_id,
                    upsert = EntityRecord(is_deleted = true),
                  ),
              )
            ),
        )
      )
    }
  }

  @Test
  fun mutateData_collectorCanSubmitFormAndPatchPropertiesOnPredefinedEntity() = runTest {
    val seedEntity = firstPredefinedKenyaEntity()
    val predefinedSubId = testId("sub-predefined-col")

    // Collector CAN submit a form on a predefined entity, patching its status/properties alongside
    // the submission without being rejected with PERMISSION_DENIED.
    val predefinedSubResult =
      asCaller(COLLECTOR) {
        backend.MutateData(
          MutateDataRequest(
            survey_id = KENYA,
            mutations =
              listOf(
                DataMutation(
                  client_id = "c-col-predefined-props",
                  client_seq = 1L,
                  entity_mutation =
                    EntityMutation(
                      entity_id = seedEntity.entity_id,
                      upsert =
                        EntityRecord(
                          properties =
                            mapOf(
                              "status" to
                                org.openforis.collectone.proto.forms.TypedValue(
                                  string_value = "Completed"
                                ),
                              "marker-symbol" to
                                org.openforis.collectone.proto.forms.TypedValue(string_value = "✓"),
                            )
                        ),
                    ),
                ),
                DataMutation(
                  client_id = "c-col-predefined-props",
                  client_seq = 2L,
                  submission_mutation =
                    SubmissionMutation(
                      submission_id = predefinedSubId,
                      upsert =
                        SubmissionRecord(
                          submission_id = predefinedSubId,
                          entity_id = seedEntity.entity_id,
                        ),
                    ),
                ),
              ),
          )
        )
      }
    assertEquals(
      "Completed",
      predefinedSubResult.results[0].entity?.properties?.get("status")?.string_value,
    )
    assertEquals(predefinedSubId, predefinedSubResult.results[1].submission?.submission_id)
  }

  @Test
  fun mutateData_otherCollectorCannotDeleteFieldCreatedEntity() = runTest {
    val fieldEntityId = testId("field-entity-col")
    createCollectorFieldEntityAndSubmission(
      entityId = fieldEntityId,
      submissionId = testId("sub-col"),
    )
    val otherCollector = caller("uid-collector-two", "collector.two@example.org")
    addCollectorToKenya(otherCollector)

    assertDenied(otherCollector) {
      backend.MutateData(
        MutateDataRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              DataMutation(
                client_id = "c-col2-del-ent",
                client_seq = 1L,
                entity_mutation =
                  EntityMutation(
                    entity_id = fieldEntityId,
                    upsert = EntityRecord(is_deleted = true),
                  ),
              )
            ),
        )
      )
    }
  }

  @Test
  fun mutateData_otherCollectorCannotModifyAnotherCollectorsSubmission() = runTest {
    val submissionId = testId("sub-col")
    createCollectorFieldEntityAndSubmission(
      entityId = testId("field-entity-col"),
      submissionId = submissionId,
    )
    val otherCollector = caller("uid-collector-two", "collector.two@example.org")
    addCollectorToKenya(otherCollector)

    assertDenied(otherCollector) {
      backend.MutateData(
        MutateDataRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              DataMutation(
                client_id = "c-col2-mod-sub",
                client_seq = 2L,
                submission_mutation =
                  SubmissionMutation(
                    submission_id = submissionId,
                    upsert = SubmissionRecord(submission_id = submissionId),
                  ),
              )
            ),
        )
      )
    }
  }

  @Test
  fun mutateData_surveyOrganizerCanModifyCollectorsSubmission() = runTest {
    val submissionId = testId("sub-col")
    createCollectorFieldEntityAndSubmission(
      entityId = testId("field-entity-col"),
      submissionId = submissionId,
    )

    asCaller(FIELD_LEAD) {
      backend.MutateData(
        MutateDataRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              DataMutation(
                client_id = "c-org-mod-sub",
                client_seq = 200L,
                submission_mutation =
                  SubmissionMutation(
                    submission_id = submissionId,
                    upsert = SubmissionRecord(submission_id = submissionId),
                  ),
              )
            ),
        )
      )
    }
  }

  @Test
  fun releasePlotLock_rejectsOtherCollectorsUnlessOrganizer() = runTest {
    val entityId = testId("plot-lock-ent")
    asCaller(COLLECTOR) {
      backend.MutateData(
        MutateDataRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              DataMutation(
                client_id = "c-plot-ent",
                client_seq = 301L,
                entity_mutation =
                  EntityMutation(
                    entity_id = entityId,
                    upsert =
                      EntityRecord(
                        entity_id = entityId,
                        label = "Lock Plot",
                        is_field_created = true,
                      ),
                  ),
              )
            ),
        )
      )
      backend.AcquirePlotLock(AcquirePlotLockRequest(survey_id = KENYA, entity_id = entityId))
    }

    val anotherCollector = caller("uid-col-3", "col3@example.org")
    addCollectorToKenya(anotherCollector)

    // Another collector cannot release collector's active lock.
    assertDenied(anotherCollector) {
      backend.ReleasePlotLock(ReleasePlotLockRequest(survey_id = KENYA, entity_id = entityId))
    }

    // Survey organizer CAN release the lock.
    val released =
      asCaller(FIELD_LEAD) {
        backend.ReleasePlotLock(ReleasePlotLockRequest(survey_id = KENYA, entity_id = entityId))
      }
    assertTrue(released.released)
  }

  @Test
  fun recordImpactEvents_requiresViewerAndOrgMembership() = runTest {
    val eventForKenya =
      ImpactEvent(
        event_id = testId("impact-1"),
        survey_id = KENYA,
        feature_count = 10L,
        area_ha = 5.0,
      )
    assertDenied(OUTSIDER) {
      backend.RecordImpactEvents(RecordImpactEventsRequest(events = listOf(eventForKenya)))
    }

    // Collector has survey access, so can record impact event for KENYA.
    asCaller(COLLECTOR) {
      val resp =
        backend.RecordImpactEvents(RecordImpactEventsRequest(events = listOf(eventForKenya)))
      assertEquals(1, resp.events.size)
    }

    val eventForOrg =
      ImpactEvent(
        event_id = testId("impact-2"),
        organization_id = KENYA_FOREST_SERVICE,
        feature_count = 10L,
        area_ha = 5.0,
      )
    assertDenied(OUTSIDER) {
      backend.RecordImpactEvents(RecordImpactEventsRequest(events = listOf(eventForOrg)))
    }
  }

  @Test
  fun listMutationLogs_requiresViewerAccess() = runTest {
    assertDenied(OUTSIDER) {
      backend.ListMutationLogs(ListMutationLogsRequest(survey_id = KENYA))
    }

    val logs =
      asCaller(COLLECTOR) {
        backend.ListMutationLogs(ListMutationLogsRequest(survey_id = KENYA))
      }
    assertTrue(logs.mutation_logs.isNotEmpty())
  }
}
