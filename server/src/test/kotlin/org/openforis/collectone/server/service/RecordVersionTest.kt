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

import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.withContext
import org.openforis.collectone.proto.data.AcquirePlotLockRequest
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.GetEntityRequest
import org.openforis.collectone.proto.data.GetSubmissionRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.ReleasePlotLockRequest
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.library.GetLibraryRequest
import org.openforis.collectone.proto.library.LibraryMutation
import org.openforis.collectone.proto.library.MutateLibraryRequest
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.library.OrganizationLibrarySettings
import org.openforis.collectone.proto.survey.AcceptSurveyInviteRequest
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.JoinOrganizationRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.server.auth.CallerElement

/**
 * Every write to a synced record strictly increases its version (`docs/technical/sync-engine.md`,
 * "Sync Tokens"), so clients can tell which copy is newer without comparing commit timestamps.
 */
open class RecordVersionTest {
  /** A backend loaded with the bundled sample seed; overridden to test other stores. */
  protected open fun newBackend(): CollectOneBackend = sampleBackend()

  private val backend by lazy { newBackend() }

  private suspend fun entityRevision() =
    backend.GetEntity(GetEntityRequest(survey_id = KENYA, entity_id = ENTITY)).entity!!.revision

  private suspend fun submissionRevision(id: String) =
    backend
      .GetSubmission(GetSubmissionRequest(survey_id = KENYA, submission_id = id))
      .submission!!
      .revision

  private suspend fun mutateEntity(mutation: EntityMutation) =
    backend.MutateData(
      MutateDataRequest(
        survey_id = KENYA,
        mutations = listOf(DataMutation(entity_mutation = mutation)),
      )
    )

  @Test
  fun entityWrites_bumpTheRevision_includingPlotLocks() = devTest {
    var revision = entityRevision()
    suspend fun assertBumped(what: String) {
      val next = entityRevision()
      assertEquals(revision + 1, next, what)
      revision = next
    }

    mutateEntity(
      EntityMutation(
        entity_id = ENTITY,
        dataset_id = DATASET,
        upsert = EntityRecord(label = "L"),
      )
    )
    assertBumped("field patch")

    val stored = backend.GetEntity(GetEntityRequest(survey_id = KENYA, entity_id = ENTITY)).entity!!
    mutateEntity(EntityMutation(entity_id = ENTITY, dataset_id = DATASET, upsert = stored))
    assertBumped("upsert")

    backend.AcquirePlotLock(
      AcquirePlotLockRequest(
        survey_id = KENYA,
        dataset_id = DATASET,
        entity_id = ENTITY,
        user_id = "u1",
      )
    )
    assertBumped("acquire plot lock")

    backend.ReleasePlotLock(
      ReleasePlotLockRequest(
        survey_id = KENYA,
        dataset_id = DATASET,
        entity_id = ENTITY,
        user_id = "u1",
      )
    )
    assertBumped("release plot lock")

    mutateEntity(
      EntityMutation(
        entity_id = ENTITY,
        dataset_id = DATASET,
        upsert = EntityRecord(is_deleted = true),
      )
    )
    assertBumped("delete")
  }

  @Test
  fun submissionWrites_bumpTheRevision() = devTest {
    val id =
      backend
        .ListSubmissions(
          org.openforis.collectone.proto.data.ListSubmissionsRequest(survey_id = KENYA)
        )
        .submissions
        .first()
        .submission_id
    val before = submissionRevision(id)
    backend.MutateData(
      MutateDataRequest(
        survey_id = KENYA,
        mutations =
          listOf(
            DataMutation(
              submission_mutation =
                SubmissionMutation(
                  submission_id = id,
                  upsert = SubmissionRecord(form_version = "v2"),
                )
            ),
            DataMutation(
              submission_mutation =
                SubmissionMutation(
                  submission_id = id,
                  upsert = SubmissionRecord(is_deleted = true),
                )
            ),
          ),
      )
    )
    // Each mutation in the request is its own write.
    assertEquals(before + 2, submissionRevision(id))
  }

  @Test
  fun organizationWrites_bumpTheVersionByOnePerRequest() = devTest {
    suspend fun version() =
      backend.GetOrganization(GetOrganizationRequest(organization_id = ORG)).organization!!.version
    val start = version()

    backend.MutateOrganization(
      MutateOrganizationRequest(
        organization_id = ORG,
        mutations =
          listOf(
            OrganizationMutation(upsert = Organization(description = "a")),
            OrganizationMutation(upsert = Organization(name = "b")),
          ),
      )
    )
    assertEquals(start + 1, version(), "patches")

    val current =
      backend.GetOrganization(GetOrganizationRequest(organization_id = ORG)).organization
    backend.MutateOrganization(
      MutateOrganizationRequest(
        organization_id = ORG,
        // A client-supplied version is ignored: the server owns it.
        mutations = listOf(OrganizationMutation(upsert = current!!.copy(version = 99L))),
      )
    )
    assertEquals(start + 2, version(), "upsert")

    backend.JoinOrganization(
      JoinOrganizationRequest(organization_id = ORG, user_id = "u2", email = "u2@example.com")
    )
    assertEquals(start + 3, version(), "join")

    backend.MutateOrganization(
      MutateOrganizationRequest(
        organization_id = ORG,
        mutations = listOf(OrganizationMutation(upsert = Organization(is_deleted = true))),
      )
    )
    assertEquals(start + 4, version(), "delete")
    val created =
      backend
        .MutateOrganization(
          MutateOrganizationRequest(
            organization_id = testId("org-new"),
            mutations =
              listOf(
                OrganizationMutation(
                  upsert = Organization(organization_id = testId("org-new"), name = "New")
                )
              ),
          )
        )
        .organization!!
    assertEquals(1L, created.version)
  }

  @Test
  fun libraryWrites_bumpTheVersionByOnePerRequest() = devTest {
    suspend fun library() = backend.GetLibrary(GetLibraryRequest(organization_id = ORG)).library!!
    val start = library().version
    backend.MutateLibrary(
      MutateLibraryRequest(
        organization_id = ORG,
        mutations =
          listOf(
            LibraryMutation(
              upsert =
                OrganizationLibraryRecord(
                  settings = OrganizationLibrarySettings(organization_id = ORG)
                )
            )
          ),
      )
    )
    assertEquals(start + 1, library().version, "patch")
    backend.MutateLibrary(
      MutateLibraryRequest(
        organization_id = ORG,
        mutations = listOf(LibraryMutation(upsert = library().copy(version = 50L))),
      )
    )
    assertEquals(start + 2, library().version, "upsert")
  }

  @Test
  fun surveyWrites_bumpTheSharedRecordVersion_butNotTheSavedRevision() = devTest {
    suspend fun saved() = backend.GetSurvey(GetSurveyRequest(survey_id = KENYA))
    suspend fun overview() =
      backend.ListSurveyOverviews(ListSurveyOverviewsRequest()).overviews.single {
        it.survey_id == KENYA
      }
    val start = saved()
    val startVersion = start.survey!!.record_version
    assertEquals(startVersion, overview().record_version)

    // Working-copy edit: every part gets the new record version; the saved revision stays.
    val edited =
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = KENYA,
          working_copy = true,
          mutations = listOf(SurveyMutation(upsert = SurveyDef(title = "Draft"))),
        )
      )
    val afterEdit = saved()
    assertEquals(startVersion + 1, edited.survey!!.record_version)
    assertEquals(startVersion + 1, afterEdit.survey!!.record_version)
    assertEquals(startVersion + 1, afterEdit.acl!!.record_version)
    assertEquals(startVersion + 1, overview().record_version)
    assertEquals(start.survey!!.version, afterEdit.survey!!.version)
    assertEquals(start.survey!!.saved_revision_number, afterEdit.survey!!.saved_revision_number)

    // Access rule change.
    backend.MutateSurvey(
      MutateSurveyRequest(
        survey_id = KENYA,
        mutations =
          listOf(SurveyMutation(acl_upsert = SurveyAcl(collector_consent_required = true))),
      )
    )
    assertEquals(startVersion + 2, overview().record_version)

    // Saving the working copy bumps both the record version and the saved revision.
    backend.MutateSurvey(
      MutateSurveyRequest(
        survey_id = KENYA,
        working_copy = true,
        mutations = listOf(SurveyMutation(save_working_copy = true)),
      )
    )
    val afterSave = saved().survey!!
    assertEquals(startVersion + 3, afterSave.record_version)
    assertEquals(start.survey!!.saved_revision_number + 1, afterSave.saved_revision_number)

    backend.MutateSurvey(
      MutateSurveyRequest(
        survey_id = KENYA,
        working_copy = true,
        mutations =
          listOf(
            SurveyMutation(upsert = SurveyDef(title = "Again")),
            SurveyMutation(discard_working_copy = true),
          ),
      )
    )
    assertEquals(startVersion + 4, overview().record_version, "discard")

    val invitee = AuthorizationTest.caller("uid-version-invitee", "version.invitee@example.org")
    withContext(CallerElement(AuthorizationTest.FIELD_LEAD)) {
      backend.MutateSurvey(inviteRequest(invitee.email, token = "tok"))
    }
    assertEquals(startVersion + 5, saved().acl!!.record_version, "invite")
    withContext(CallerElement(invitee)) {
      backend.AcceptSurveyInvite(AcceptSurveyInviteRequest(survey_id = KENYA, invite_token = "tok"))
    }
    assertEquals(startVersion + 6, saved().acl!!.record_version, "accepted invite")
    assertEquals(startVersion + 6, overview().record_version)

    backend.MutateSurvey(
      MutateSurveyRequest(
        survey_id = KENYA,
        mutations = listOf(SurveyMutation(upsert = SurveyDef(trash_time = ofEpochSecond(1L, 0L)))),
      )
    )
    val trashed =
      backend
        .BatchGetSurveyOverviews(BatchGetSurveyOverviewsRequest(survey_ids = listOf(KENYA)))
        .results
        .single()
        .overview!!
    assertEquals(startVersion + 7, trashed.record_version, "trash")
    assertEquals(start.survey!!.saved_revision_number + 1, trashed.saved_revision_number)
  }

  /** An organizer's request inviting [email] to the survey as a data collector. */
  private fun inviteRequest(email: String, token: String) =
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
                      invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_PENDING,
                      invite_token = token,
                    )
                  )
              )
          )
        ),
    )

  companion object {
    const val KENYA = "00000033-6b50-51cd-ac94-baea2ea06d65"
    const val ENTITY = "00000007-640e-5ed7-9874-4d6b6717f21d"
    const val DATASET = "coffee_parcels"
    const val ORG = "00000013-31cc-5c95-90ea-379f624a5c72"
  }
}
