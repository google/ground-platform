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
import org.openforis.collectone.core.impact.ALL_USERS_ORGANIZATION_ID
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.library.GetLibraryRequest
import org.openforis.collectone.proto.library.LibraryMutation
import org.openforis.collectone.proto.library.MutateLibraryRequest
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.AcceptSurveyInviteRequest
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.MembershipStatus
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationRole
import org.openforis.collectone.proto.survey.SearchOrganizationsRequest
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.service.AuthorizationTest.Companion.ADMIN
import org.openforis.collectone.server.service.AuthorizationTest.Companion.COLLECTOR
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA
import org.openforis.collectone.server.service.AuthorizationTest.Companion.KENYA_FOREST_SERVICE
import org.openforis.collectone.server.service.AuthorizationTest.Companion.OUTSIDER

/**
 * A mutation changes only the record its request names and the caller was authorized for, whatever
 * IDs its upsert carries, and reads that take an ID don't hand out what the caller can't see. On
 * the bundled sample seed.
 */
class MutationTargetAuthorizationTest {
  private val backend by lazy { sampleBackend() }

  private suspend fun <T> asCaller(caller: Caller, block: suspend () -> T): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  private suspend fun assertDenied(caller: Caller, block: suspend () -> Unit) {
    val error = assertFailsWith<StatusException> { asCaller(caller) { block() } }
    assertEquals(Status.Code.PERMISSION_DENIED, error.status.code)
  }

  private suspend fun organization(id: String): Organization =
    asCaller(ADMIN) { backend.GetOrganization(GetOrganizationRequest(organization_id = id)) }
      .organization!!

  private suspend fun createOutsiderOrganization(): String {
    val id = testId("outsider-org")
    asCaller(OUTSIDER) {
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = id,
          mutations =
            listOf(
              OrganizationMutation(
                upsert =
                  Organization(
                    organization_id = id,
                    name = "Outsider Org",
                    members =
                      listOf(
                        OrganizationMember(
                          user_id = OUTSIDER.userId,
                          email = OUTSIDER.email,
                          role = OrganizationRole.ORGANIZATION_ROLE_MANAGER,
                          status = MembershipStatus.MEMBERSHIP_STATUS_ACTIVE,
                        )
                      ),
                  )
              )
            ),
        )
      )
    }
    return id
  }

  private suspend fun createOutsiderSurvey(): String {
    val id = testId("outsider-own-survey")
    asCaller(OUTSIDER) {
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = id,
          mutations = listOf(SurveyMutation(upsert = SurveyDef(title = "Outsider's own"))),
        )
      )
    }
    return id
  }

  @Test
  fun organizationPatch_namingAnotherOrganizationInItsUpsert_changesOnlyTheRequestedOne() =
    runTest {
      val own = createOutsiderOrganization()
      val allUsersBefore = organization(ALL_USERS_ORGANIZATION_ID)
      val kfsBefore = organization(KENYA_FOREST_SERVICE)

      for (victim in listOf(ALL_USERS_ORGANIZATION_ID, KENYA_FOREST_SERVICE)) {
        val response =
          asCaller(OUTSIDER) {
            backend.MutateOrganization(
              MutateOrganizationRequest(
                organization_id = own,
                mutations =
                  listOf(
                    OrganizationMutation(
                      client_id = "c-move-$victim",
                      client_seq = 1L,
                      delete = Organization(description = "x"),
                      upsert = Organization(organization_id = victim),
                    )
                  ),
              )
            )
          }
        assertEquals(own, response.organization_id)
      }

      assertEquals(allUsersBefore.members, organization(ALL_USERS_ORGANIZATION_ID).members)
      assertEquals(kfsBefore.members, organization(KENYA_FOREST_SERVICE).members)
      assertEquals(kfsBefore.name, organization(KENYA_FOREST_SERVICE).name)
    }

  @Test
  fun organizationUpsert_withoutARequestId_isAuthorizedAgainstTheOrganizationItNames() = runTest {
    val kfs = organization(KENYA_FOREST_SERVICE)
    assertDenied(OUTSIDER) {
      backend.MutateOrganization(
        MutateOrganizationRequest(
          mutations =
            listOf(OrganizationMutation(upsert = kfs.copy(name = "Taken over", members = listOf())))
        )
      )
    }
    assertEquals(kfs.name, organization(KENYA_FOREST_SERVICE).name)
  }

  @Test
  fun libraryPatch_namingAnotherOrganizationInItsUpsert_changesOnlyTheRequestedOne() = runTest {
    val own = createOutsiderOrganization()
    val before =
      asCaller(ADMIN) {
        backend.GetLibrary(GetLibraryRequest(organization_id = ALL_USERS_ORGANIZATION_ID))
      }

    asCaller(OUTSIDER) {
      backend.MutateLibrary(
        MutateLibraryRequest(
          organization_id = own,
          mutations =
            listOf(
              LibraryMutation(
                client_id = "c-move-library",
                client_seq = 1L,
                delete = OrganizationLibraryRecord(),
                upsert = OrganizationLibraryRecord(organization_id = ALL_USERS_ORGANIZATION_ID),
              )
            ),
        )
      )
    }

    val after =
      asCaller(ADMIN) {
        backend.GetLibrary(GetLibraryRequest(organization_id = ALL_USERS_ORGANIZATION_ID))
      }
    assertEquals(before, after)
  }

  @Test
  fun surveyPatch_namingAnotherSurveyInItsUpsert_changesOnlyTheRequestedOne() = runTest {
    val own = createOutsiderSurvey()
    val before = asCaller(ADMIN) { backend.GetSurvey(GetSurveyRequest(survey_id = KENYA)) }

    val response =
      asCaller(OUTSIDER) {
        backend.MutateSurvey(
          MutateSurveyRequest(
            survey_id = own,
            mutations =
              listOf(
                SurveyMutation(
                  client_id = "c-move-survey",
                  client_seq = 1L,
                  delete = SurveyDef(location_label = "x"),
                  upsert = SurveyDef(survey_id = KENYA),
                  acl_delete = SurveyAcl(),
                  acl_upsert = SurveyAcl(survey_id = KENYA),
                )
              ),
          )
        )
      }

    assertEquals(own, response.survey?.survey_id)
    assertDenied(OUTSIDER) { backend.GetSurvey(GetSurveyRequest(survey_id = KENYA)) }
    val after = asCaller(ADMIN) { backend.GetSurvey(GetSurveyRequest(survey_id = KENYA)) }
    assertEquals(before.survey?.title, after.survey?.title)
    assertEquals(before.survey?.owner_id, after.survey?.owner_id)
    assertEquals(before.acl?.owner_id, after.acl?.owner_id)
    assertEquals(before.acl?.entries, after.acl?.entries)
  }

  @Test
  fun dataPatch_namingAnotherSurveyInItsUpsert_writesOnlyToTheRequestedSurvey() = runTest {
    val own = createOutsiderSurvey()
    val entityId = testId("planted-entity")
    val submissionId = testId("planted-submission")

    asCaller(OUTSIDER) {
      backend.MutateData(
        MutateDataRequest(
          survey_id = own,
          mutations =
            listOf(
              DataMutation(
                client_id = "c-planted-entity",
                client_seq = 1L,
                entity_mutation =
                  EntityMutation(
                    entity_id = entityId,
                    delete = EntityRecord(label = "x"),
                    upsert = EntityRecord(survey_id = KENYA, label = "Planted"),
                  ),
              ),
              DataMutation(
                client_id = "c-planted-submission",
                client_seq = 2L,
                submission_mutation =
                  SubmissionMutation(
                    submission_id = submissionId,
                    delete = SubmissionRecord(form_version = "x"),
                    upsert = SubmissionRecord(survey_id = KENYA, entity_id = entityId),
                  ),
              ),
            ),
        )
      )
    }

    val kenyaEntities =
      asCaller(ADMIN) { backend.ListEntities(ListEntitiesRequest(survey_id = KENYA)) }.entities
    assertTrue(kenyaEntities.none { it.entity_id == entityId })
    val ownEntities =
      asCaller(OUTSIDER) { backend.ListEntities(ListEntitiesRequest(survey_id = own)) }.entities
    assertEquals(own, ownEntities.single { it.entity_id == entityId }.survey_id)
  }

  @Test
  fun dataMutation_withoutAnOuterId_isCheckedAgainstTheRecordItsUpsertNames() = runTest {
    val predefined =
      asCaller(ADMIN) { backend.ListEntities(ListEntitiesRequest(survey_id = KENYA)) }
        .entities
        .first { !it.is_field_created }

    assertDenied(COLLECTOR) {
      backend.MutateData(
        MutateDataRequest(
          survey_id = KENYA,
          mutations =
            listOf(
              DataMutation(
                client_id = "c-blank-id-delete",
                client_seq = 1L,
                entity_mutation =
                  EntityMutation(
                    upsert = EntityRecord(entity_id = predefined.entity_id, is_deleted = true)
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
                client_id = "c-blank-id-replace",
                client_seq = 2L,
                entity_mutation =
                  EntityMutation(
                    upsert = EntityRecord(entity_id = predefined.entity_id, label = "Replaced")
                  ),
              )
            ),
        )
      )
    }
  }

  @Test
  fun acceptSurveyInvite_withATokenThatMatchesNoInvite_showsNothing() = runTest {
    for (caller in listOf(OUTSIDER, COLLECTOR)) {
      assertDenied(caller) {
        backend.AcceptSurveyInvite(
          AcceptSurveyInviteRequest(survey_id = KENYA, invite_token = "made-up")
        )
      }
    }
  }

  @Test
  fun searchOrganizations_showsMembersOnlyToMembers() = runTest {
    val asOutsider =
      asCaller(OUTSIDER) { backend.SearchOrganizations(SearchOrganizationsRequest()) }
    assertTrue(asOutsider.organizations.isNotEmpty())
    assertTrue(asOutsider.organizations.all { it.members.isEmpty() })

    val asMember = asCaller(COLLECTOR) { backend.SearchOrganizations(SearchOrganizationsRequest()) }
    val kfs = asMember.organizations.single { it.organization_id == KENYA_FOREST_SERVICE }
    assertTrue(kfs.members.any { it.email == COLLECTOR.email })
  }
}
