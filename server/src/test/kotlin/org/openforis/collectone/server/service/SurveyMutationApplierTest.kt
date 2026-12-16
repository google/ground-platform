/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.server.service

import com.squareup.wire.ofEpochSecond
import io.grpc.Status
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.proto.common.AuditInfo
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.MembershipStatus
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationRole
import org.openforis.collectone.proto.survey.QuotaLimits
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.survey.SurveyOutcome
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.proto.userdata.SurveySeed
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.data.InMemoryDataStore
import org.openforis.collectone.server.data.UserAccount
import org.openforis.collectone.server.web.FailedPreconditionException

private val SURVEY_ID = testId("applier-survey")
private val ORG_ID = testId("applier-org")
private val CREATOR =
  Caller(
    userId = "u-creator",
    email = "creator@example.org",
    emailVerified = true,
    displayName = "Creator",
  )
private val ADMIN =
  Caller(userId = "u-admin", email = "admin@example.org", emailVerified = true, isAdmin = true)
private val DEFAULT_CALLER =
  Caller(
    userId = "u-dev",
    email = "dev@example.org",
    emailVerified = true,
    isDefault = true,
    isAdmin = true,
  )

private fun newStore(
  surveys: List<SurveySeed> = emptyList(),
  organizations: List<Organization> = emptyList(),
) = InMemoryDataStore(UserDataSeed(surveys = surveys, organizations = organizations))

private suspend fun InMemoryDataStore.applyMutations(
  vararg mutations: SurveyMutation,
  id: String = SURVEY_ID,
  workingCopy: Boolean = false,
  baseVersion: String = "",
  caller: Caller? = CREATOR,
): AppliedSurveyMutations = write { tx ->
  val list = mutations.toList()
  val req =
    MutateSurveyRequest(
      survey_id = id,
      working_copy = workingCopy,
      base_version = baseVersion,
      mutations = list,
    )
  SurveyMutationApplier(tx, req, caller, list).apply()
}
  .value

private fun seededSurvey(
  id: String = SURVEY_ID,
  title: String = "Baseline",
  version: String = "1",
  state: SurveyState = SurveyState.SURVEY_STATE_PUBLISHED,
  ownerId: String = CREATOR.userId,
  orgId: String = "",
  savedRevision: Long = 1L,
  recordVersion: Long = 1L,
  quotaLimits: QuotaLimits? = null,
  workingCopy: SurveyDef? = null,
  acl: SurveyAcl? = null,
) =
  SurveySeed(
    survey =
      SurveyDef(
        survey_id = id,
        title = title,
        version = version,
        state = state,
        owner_id = ownerId,
        organization_id = orgId,
        saved_revision_number = savedRevision,
        record_version = recordVersion,
        quota_limits = quotaLimits,
        audit_info =
          AuditInfo(
            created_by = "u-origin",
            create_time = ofEpochSecond(10L, 0L),
            last_modified_by = "u-origin",
            last_modify_time = ofEpochSecond(10L, 0L),
          ),
      ),
    working_copy = workingCopy,
    acl = acl,
  )

private fun orgWithMember(name: String, userId: String, email: String, role: OrganizationRole) =
  Organization(
    organization_id = ORG_ID,
    name = name,
    members =
      listOf(
        OrganizationMember(
          user_id = userId,
          email = email,
          role = role,
          status = MembershipStatus.MEMBERSHIP_STATUS_ACTIVE,
        )
      ),
  )

private fun pendingInvite(email: String, role: Role = Role.ROLE_DATA_COLLECTOR, token: String) =
  AclEntry(
    email = email,
    role = role,
    invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_PENDING,
    invite_token = token,
  )

/** Direct unit tests for [SurveyMutationApplier] against [InMemoryDataStore]. */
class SurveyMutationApplierTest {

  @Test
  fun createSurvey_assignsOwnerAndStampsServerOwnedFields() = runTest {
    val store = newStore()
    val forged = AuditInfo(created_by = "forged", create_time = ofEpochSecond(1L, 0L))
    val applied =
      store.applyMutations(
        SurveyMutation(
          upsert =
            SurveyDef(
              survey_id = "ignored",
              title = "New Survey",
              saved_revision_number = 99L,
              audit_info = forged,
            )
        )
      )

    assertTrue(applied.definitionChanged)
    assertEquals(SURVEY_ID, applied.saved.survey_id)
    assertEquals("New Survey", applied.saved.title)
    assertEquals(CREATOR.userId, applied.saved.owner_id)
    assertEquals(1L, applied.saved.saved_revision_number)
    assertEquals(1L, applied.saved.record_version)
    assertEquals(CREATOR.userId, applied.saved.audit_info?.created_by)
    assertEquals(CREATOR.userId, applied.saved.audit_info?.last_modified_by)
    assertNotNull(applied.saved.audit_info?.create_time)
    assertNull(applied.workingCopy)
    assertEquals(1L, applied.acl.record_version)
    assertEquals("New Survey", store.read { it.survey(SURVEY_ID)?.title })
  }

  @Test
  fun createSurvey_respectsExplicitOwnerAndSkipsDefaultCaller() = runTest {
    val store = newStore()
    val explicit =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(title = "T", owner_id = "other")),
        id = testId("s-explicit"),
      )
    assertEquals("other", explicit.saved.owner_id)
    assertEquals(SurveyState.SURVEY_STATE_PUBLISHED, explicit.saved.state)

    val byDefault =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(title = "Dev")),
        id = testId("s-default"),
        caller = DEFAULT_CALLER,
      )
    assertEquals("", byDefault.saved.owner_id)
    assertEquals("", byDefault.saved.audit_info?.created_by)

    val wcCreate =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(title = "Draft")),
        id = testId("s-wc"),
        workingCopy = true,
      )
    assertEquals(CREATOR.userId, wcCreate.saved.owner_id)
    assertEquals(CREATOR.userId, wcCreate.workingCopy?.owner_id)
  }

  @Test
  fun sparseUpdate_foldsSequentiallyAndWorkingCopyLeavesSavedUnchanged() = runTest {
    val store = newStore(surveys = listOf(seededSurvey(title = "Saved")))
    val wcApplied =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(title = "Draft 1", description = "Desc")),
        SurveyMutation(delete = SurveyDef(description = "Desc")),
        SurveyMutation(upsert = SurveyDef(title = "Draft 2")),
        workingCopy = true,
      )

    assertFalse(wcApplied.definitionChanged)
    assertEquals("Saved", wcApplied.saved.title)
    assertEquals("u-origin", wcApplied.saved.audit_info?.last_modified_by)
    assertEquals("Draft 2", wcApplied.workingCopy?.title)
    assertEquals("", wcApplied.workingCopy?.description)
    assertEquals("u-origin", wcApplied.workingCopy?.audit_info?.created_by)
    assertEquals(CREATOR.userId, wcApplied.workingCopy?.audit_info?.last_modified_by)
    assertEquals(2L, wcApplied.saved.record_version)
    assertEquals(2L, wcApplied.workingCopy?.record_version)
  }

  @Test
  fun saveAndDiscardWorkingCopy_manageRevisionsAndPersistence() = runTest {
    val store = newStore(surveys = listOf(seededSurvey(title = "V1", savedRevision = 2L)))

    val noWc = store.applyMutations(SurveyMutation(save_working_copy = true))
    assertEquals(2L, noWc.saved.saved_revision_number)

    store.applyMutations(SurveyMutation(upsert = SurveyDef(title = "V2")), workingCopy = true)
    val saved = store.applyMutations(SurveyMutation(save_working_copy = true), workingCopy = true)
    assertTrue(saved.definitionChanged)
    assertEquals("V2", saved.saved.title)
    assertEquals(3L, saved.saved.saved_revision_number)
    assertEquals("3", saved.saved.version)
    assertNull(saved.workingCopy)
    assertEquals("V2", store.read { it.surveyRevision(SURVEY_ID, "3")?.title })

    store.applyMutations(SurveyMutation(upsert = SurveyDef(title = "Scratch")), workingCopy = true)
    val discarded =
      store.applyMutations(SurveyMutation(discard_working_copy = true), workingCopy = true)
    assertFalse(discarded.definitionChanged)
    assertNull(discarded.workingCopy)
    assertEquals("V2", discarded.saved.title)
    assertNull(store.read { it.workingCopy(SURVEY_ID) })
  }

  @Test
  fun softDeleteAndRestore_stampServerClockPreserveFirstTrashTimeAndDropWorkingCopy() = runTest {
    val wc = SurveyDef(survey_id = SURVEY_ID, title = "Unsaved")
    val store =
      newStore(
        surveys = listOf(seededSurvey(state = SurveyState.SURVEY_STATE_DRAFT, workingCopy = wc))
      )
    val clientTime = ofEpochSecond(123L, 0L)

    val trashed =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(trash_time = clientTime)),
        workingCopy = true,
      )
    assertTrue(trashed.definitionChanged)
    val firstTrashTime = assertNotNull(trashed.saved.trash_time)
    assertNotEquals(clientTime, firstTrashTime)
    assertNull(trashed.workingCopy)

    val retrash =
      store.applyMutations(SurveyMutation(upsert = SurveyDef(trash_time = ofEpochSecond(999L, 0L))))
    assertEquals(firstTrashTime, retrash.saved.trash_time)

    val restored =
      store.applyMutations(
        SurveyMutation(delete = SurveyDef(trash_time = firstTrashTime)),
        workingCopy = true,
      )
    assertTrue(restored.definitionChanged)
    assertNull(restored.saved.trash_time)
    assertEquals(SurveyState.SURVEY_STATE_DRAFT, restored.saved.state)
  }

  @Test
  fun wholeRecordUpsert_enforcesBaseVersionAgainstSavedOrWorkingCopy() = runTest {
    val wc = SurveyDef(survey_id = SURVEY_ID, title = "Draft", version = "wc-2")
    val store = newStore(surveys = listOf(seededSurvey(version = "5", workingCopy = wc)))

    assertFailsWith<FailedPreconditionException> {
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(survey_id = SURVEY_ID, title = "Replace")),
        baseVersion = "4",
      )
    }
    val replaced =
      store.applyMutations(
        SurveyMutation(
          upsert = SurveyDef(survey_id = SURVEY_ID, title = "Replaced", version = "6")
        ),
        baseVersion = "5",
      )
    assertEquals("Replaced", replaced.saved.title)

    assertFailsWith<FailedPreconditionException> {
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(survey_id = SURVEY_ID, title = "WC")),
        workingCopy = true,
        baseVersion = "6",
      )
    }
    val wcReplaced =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(survey_id = SURVEY_ID, title = "WC")),
        workingCopy = true,
        baseVersion = "wc-2",
      )
    assertEquals("WC", wcReplaced.workingCopy?.title)

    assertFailsWith<FailedPreconditionException> {
      store.applyMutations(
        SurveyMutation(acl_upsert = SurveyAcl(survey_id = SURVEY_ID)),
        baseVersion = "stale",
      )
    }
    val sparse =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(description = "Sparse OK")),
        baseVersion = "stale",
      )
    assertEquals("Sparse OK", sparse.saved.description)
  }

  @Test
  fun acl_rejectsOrganizerDefaultRoleAndBindsVerifiedUserOnInvite() = runTest {
    val org =
      orgWithMember(
        "Forest Service",
        CREATOR.userId,
        CREATOR.email,
        OrganizationRole.ORGANIZATION_ROLE_MANAGER,
      )
    val store =
      newStore(surveys = listOf(seededSurvey(orgId = ORG_ID)), organizations = listOf(org))
    store.write { tx ->
      tx.putUser(UserAccount(userId = "u-ana", email = "ana@example.org", emailVerified = true))
    }

    assertFailsWith<IllegalArgumentException> {
      store.applyMutations(
        SurveyMutation(acl_upsert = SurveyAcl(default_role = Role.ROLE_SURVEY_ORGANIZER))
      )
    }

    val accepted =
      AclEntry(
        email = "accepted@example.org",
        role = Role.ROLE_VIEWER,
        invitation_status = AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED,
        invite_token = "tok-2",
      )
    val invited =
      store.applyMutations(
        SurveyMutation(
          acl_upsert =
            SurveyAcl(
              sharing_policy = SharingPolicy.SHARING_POLICY_RESTRICTED,
              entries = listOf(pendingInvite(" Ana@Example.org ", token = "tok-1"), accepted),
            )
        ),
        workingCopy = true,
      )

    assertTrue(invited.definitionChanged)
    assertEquals("u-ana", invited.acl.entries.first().user_id)
    val notice = invited.invites.single()
    assertEquals("survey:$SURVEY_ID:ana@example.org:tok-1", notice.idempotencyKey)
    assertEquals("Ana@Example.org", notice.recipientEmail)
    assertEquals("Baseline", notice.surveyTitle)
    assertEquals("Forest Service", notice.organizationName)
    assertEquals(CREATOR.email, notice.inviterEmail)
    assertEquals(CREATOR.displayName, notice.inviterDisplayName)
  }

  @Test
  fun acl_emitsInviteOnlyWhenTokenChanges() = runTest {
    val initialAcl =
      SurveyAcl(
        survey_id = SURVEY_ID,
        entries = listOf(pendingInvite("ana@example.org", token = "tok-1")),
      )
    val store = newStore(surveys = listOf(seededSurvey(acl = initialAcl)))

    val sameToken =
      store.applyMutations(
        SurveyMutation(
          acl_upsert =
            SurveyAcl(entries = listOf(pendingInvite("ana@example.org", Role.ROLE_VIEWER, "tok-1")))
        )
      )
    assertEquals(emptyList(), sameToken.invites)

    val rotated =
      store.applyMutations(
        SurveyMutation(
          acl_upsert =
            SurveyAcl(entries = listOf(pendingInvite("ana@example.org", token = "tok-new")))
        )
      )
    assertEquals("tok-new", rotated.invites.single().inviteToken)
  }

  @Test
  fun closedAndArchivedSurveys_enforceLifecycleOnlyAndAllowReopen() = runTest {
    val wc = SurveyDef(survey_id = SURVEY_ID, title = "Leftover")
    val store =
      newStore(
        surveys = listOf(seededSurvey(state = SurveyState.SURVEY_STATE_CLOSED, workingCopy = wc))
      )

    val err =
      assertFailsWith<StatusException> {
        store.applyMutations(SurveyMutation(upsert = SurveyDef(title = "Nope")))
      }
    assertEquals(Status.Code.FAILED_PRECONDITION, err.status.code)
    assertFailsWith<StatusException> {
      store.applyMutations(SurveyMutation(upsert = SurveyDef(title = "Nope")), workingCopy = true)
    }
    assertFailsWith<StatusException> {
      store.applyMutations(SurveyMutation(save_working_copy = true))
    }
    assertFailsWith<StatusException> {
      store.applyMutations(
        SurveyMutation(acl_upsert = SurveyAcl(sharing_policy = SharingPolicy.SHARING_POLICY_PUBLIC))
      )
    }

    assertNull(
      store
        .applyMutations(SurveyMutation(discard_working_copy = true), workingCopy = true)
        .workingCopy
    )
    val archived =
      store.applyMutations(
        SurveyMutation(
          upsert =
            SurveyDef(
              state = SurveyState.SURVEY_STATE_ARCHIVED,
              outcome = SurveyOutcome(outcomes = listOf(SurveyOutcome.Outcome.OUTCOME_NOT_YET)),
            )
        )
      )
    assertEquals(SurveyState.SURVEY_STATE_ARCHIVED, archived.saved.state)

    assertFailsWith<StatusException> {
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(state = SurveyState.SURVEY_STATE_CLOSED))
      )
    }
    val reopened =
      store.applyMutations(
        SurveyMutation(
          upsert = SurveyDef(state = SurveyState.SURVEY_STATE_DRAFT, title = "Reopened")
        )
      )
    assertEquals(SurveyState.SURVEY_STATE_DRAFT, reopened.saved.state)
    assertEquals("Reopened", reopened.saved.title)
  }

  @Test
  fun organizationMembership_rejectsNonMemberAndAllowsActiveMemberOrAdmin() = runTest {
    val org =
      orgWithMember(
        "Coop",
        "u-member",
        "member@example.org",
        OrganizationRole.ORGANIZATION_ROLE_MEMBER,
      )
    val store = newStore(organizations = listOf(org))

    val denied =
      assertFailsWith<StatusException> {
        store.applyMutations(
          SurveyMutation(upsert = SurveyDef(title = "S", organization_id = ORG_ID))
        )
      }
    assertEquals(Status.Code.PERMISSION_DENIED, denied.status.code)

    val member = Caller(userId = "u-member", email = "member@example.org", emailVerified = true)
    val byMember =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(title = "M", organization_id = ORG_ID)),
        id = testId("s-member"),
        caller = member,
      )
    assertEquals(ORG_ID, byMember.saved.organization_id)

    val byAdmin =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(title = "A", organization_id = ORG_ID)),
        id = testId("s-admin"),
        caller = ADMIN,
      )
    assertEquals(ORG_ID, byAdmin.saved.organization_id)
  }

  @Test
  fun quotas_countEmailOwnedSurveysAndExemptOnlyAuthenticatedAdmin() = runTest {
    val limitOne = QuotaLimits(max_surveys_per_owner = 1)
    val store =
      newStore(
        surveys =
          listOf(
            seededSurvey(id = testId("owned-1"), ownerId = CREATOR.email, quotaLimits = limitOne)
          )
      )

    val err =
      assertFailsWith<StatusException> {
        store.applyMutations(
          SurveyMutation(upsert = SurveyDef(title = "Second", quota_limits = limitOne)),
          id = testId("owned-2"),
        )
      }
    assertEquals(Status.Code.RESOURCE_EXHAUSTED, err.status.code)
    assertNull(store.read { it.survey(testId("owned-2")) })

    // Authenticated admin is exempt; default caller with isAdmin=true is not.
    store.applyMutations(
      SurveyMutation(upsert = SurveyDef(title = "A1", quota_limits = limitOne)),
      id = testId("a1"),
      caller = ADMIN,
    )
    val a2 =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(title = "A2", quota_limits = limitOne)),
        id = testId("a2"),
        caller = ADMIN,
      )
    assertEquals("A2", a2.saved.title)

    val devStore =
      newStore(surveys = listOf(seededSurvey(id = testId("d1"), ownerId = DEFAULT_CALLER.email)))
    assertFailsWith<StatusException> {
      devStore.applyMutations(
        SurveyMutation(
          upsert = SurveyDef(title = "D2", owner_id = DEFAULT_CALLER.email, quota_limits = limitOne)
        ),
        id = testId("d2"),
        caller = DEFAULT_CALLER,
      )
    }
  }

  @Test
  fun quotas_skipSwitchToDraftWithoutDesignChanges() = runTest {
    val overQuotaForm =
      FormDef(
        form_id = "f1",
        model =
          ModelDef(
            bindings =
              listOf(
                FieldBinding(field_path = "/a", type = DataType.DATA_TYPE_STRING),
                FieldBinding(field_path = "/b", type = DataType.DATA_TYPE_STRING),
              )
          ),
      )
    val store =
      newStore(
        surveys =
          listOf(
            SurveySeed(
              survey =
                SurveyDef(
                  survey_id = SURVEY_ID,
                  state = SurveyState.SURVEY_STATE_PUBLISHED,
                  quota_limits = QuotaLimits(max_questions_per_form = 1),
                  forms = listOf(overQuotaForm),
                )
            )
          )
      )

    val switched =
      store.applyMutations(
        SurveyMutation(upsert = SurveyDef(state = SurveyState.SURVEY_STATE_DRAFT))
      )
    assertEquals(SurveyState.SURVEY_STATE_DRAFT, switched.saved.state)
  }

  @Test
  fun recordVersionAndIdempotencyWatermarks_bumpFromMaxAndFilterReplays() = runTest {
    val store =
      newStore(
        surveys =
          listOf(
            seededSurvey(
              recordVersion = 3L,
              acl = SurveyAcl(survey_id = SURVEY_ID, record_version = 7L),
            )
          )
      )
    val m1 = SurveyMutation(client_id = "c1", client_seq = 2L, upsert = SurveyDef(title = "T1"))
    val m2 =
      SurveyMutation(client_id = "c1", client_seq = 5L, upsert = SurveyDef(description = "D"))
    val applied = store.applyMutations(m1, m2, SurveyMutation(client_id = "", client_seq = 9L))

    assertEquals(8L, applied.saved.record_version)
    assertEquals(8L, applied.acl.record_version)

    val scope = "surveys/$SURVEY_ID"
    val watermark = store.read { it.appliedWatermarks("c1").single { w -> w.scope == scope } }
    assertEquals(5L, watermark.client_seq)

    val fresh = SurveyMutation(client_id = "c1", client_seq = 6L)
    val remaining = store.read { r ->
      r.newMutations(scope, listOf(m1, m2, fresh)) { MutationIdentity(it.client_id, it.client_seq) }
    }
    assertEquals(listOf(fresh), remaining)
  }
}
