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
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.survey.AcceptSurveyInviteRequest
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.GetOrganizationRequest
import org.openforis.collectone.proto.survey.GetSurveyAclRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.ImagerySource
import org.openforis.collectone.proto.survey.JoinOrganizationRequest
import org.openforis.collectone.proto.survey.ListOrganizationsRequest
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.MembershipStatus
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.OrganizationCreationPolicy
import org.openforis.collectone.proto.survey.OrganizationMember
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.OrganizationRole
import org.openforis.collectone.proto.survey.QuotaLimits
import org.openforis.collectone.proto.survey.QuotaTier
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.proto.survey.XyzTileSource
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
  fun surveyLists_followOwnershipAclEntriesAndOrganizationSharing() = runTest {
    assertEquals(setOf(KENYA), listedSurveys(COLLECTOR))
    assertEquals(setOf(MEKONG), listedSurveys(MEKONG_MEMBER))
    assertEquals(18, listedSurveys(ADMIN).size)
  }

  @Test
  fun lostAccess_appearsAsATombstoneInTheDelta() = runTest {
    val token =
      asCaller(MEKONG_MEMBER) { backend.ListSurveyOverviews(ListSurveyOverviewsRequest()) }
        .next_sync_token
    asCaller(ADMIN) {
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = MEKONG,
          mutations =
            listOf(
              SurveyMutation(
                acl_upsert =
                  SurveyAcl(
                    sharing_policy =
                      org.openforis.collectone.proto.survey.SharingPolicy.SHARING_POLICY_RESTRICTED
                  )
              )
            ),
        )
      )
    }

    val delta =
      asCaller(MEKONG_MEMBER) {
        backend.ListSurveyOverviews(ListSurveyOverviewsRequest(sync_token = token))
      }
    assertEquals(
      listOf(MEKONG to SurveyState.SURVEY_STATE_DELETED),
      delta.overviews.map { it.survey_id to it.state },
    )
    assertDenied(MEKONG_MEMBER) { backend.GetSurvey(GetSurveyRequest(survey_id = MEKONG)) }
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
  fun organizationLists_showOnlyTheCallersOrganizations() = runTest {
    val outsiderOrgs =
      asCaller(OUTSIDER) { backend.ListOrganizations(ListOrganizationsRequest()) }.organizations
    assertTrue(outsiderOrgs.isEmpty())
    val collectorOrgs =
      asCaller(COLLECTOR) { backend.ListOrganizations(ListOrganizationsRequest()) }.organizations
    assertEquals(listOf(KENYA_FOREST_SERVICE), collectorOrgs.map { it.organization_id })
  }

  @Test
  fun joinRequests_returnOnlyTheRequestersOwnMembership() = runTest {
    val response =
      asCaller(OUTSIDER) {
        backend.JoinOrganization(
          JoinOrganizationRequest(
            organization_id = KENYA_FOREST_SERVICE,
            user_id = OUTSIDER.userId,
            email = OUTSIDER.email,
          )
        )
      }

    val members = response.organization!!.members
    assertEquals(listOf(OUTSIDER.email), members.map { it.email })
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_REQUESTED, members.single().status)
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_REQUESTED, response.member?.status)
    // The request is stored alongside the existing members, who stay hidden from the requester.
    val stored =
      asCaller(ADMIN) {
          backend.GetOrganization(GetOrganizationRequest(organization_id = KENYA_FOREST_SERVICE))
        }
        .organization!!
    assertTrue(stored.members.any { it.email == COLLECTOR.email })
    assertTrue(stored.members.any { it.email == OUTSIDER.email })
  }

  private suspend fun join(caller: Caller, inviteToken: String = "") =
    asCaller(caller) {
      backend.JoinOrganization(
        JoinOrganizationRequest(
          organization_id = KENYA_FOREST_SERVICE,
          user_id = caller.userId,
          email = caller.email,
          invite_token = inviteToken,
        )
      )
    }

  private suspend fun storedKenyaForestService(): Organization =
    asCaller(ADMIN) {
        backend.GetOrganization(GetOrganizationRequest(organization_id = KENYA_FOREST_SERVICE))
      }
      .organization!!

  @Test
  fun joinWithAnInviteToken_requiresTheMatchingPendingInvite() = runTest {
    // A made-up token, and the real token used by someone it wasn't sent to.
    assertDenied(OUTSIDER) { join(OUTSIDER, inviteToken = "made-up") }
    assertDenied(OUTSIDER) { join(OUTSIDER, inviteToken = KFS_INVITE_TOKEN) }
    // The invitee, but with the wrong token or an unverified email.
    assertDenied(KFS_INVITEE) { join(KFS_INVITEE, inviteToken = "made-up") }
    assertDenied(KFS_INVITEE.copy(emailVerified = false)) {
      join(KFS_INVITEE.copy(emailVerified = false), inviteToken = KFS_INVITE_TOKEN)
    }

    val stored = storedKenyaForestService()
    assertTrue(stored.members.none { it.email == OUTSIDER.email })
    assertEquals(
      MembershipStatus.MEMBERSHIP_STATUS_INVITED,
      stored.members.single { it.email == KFS_INVITEE.email }.status,
    )
  }

  @Test
  fun joinWithAnInviteToken_activatesTheInviteWithItsRole() = runTest {
    // Invite the outsider as a Manager.
    val current = storedKenyaForestService()
    asCaller(ADMIN) {
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = KENYA_FOREST_SERVICE,
          mutations =
            listOf(
              OrganizationMutation(
                upsert =
                  current.copy(
                    members =
                      current.members +
                        OrganizationMember(
                          email = OUTSIDER.email,
                          role = OrganizationRole.ORGANIZATION_ROLE_MANAGER,
                          status = MembershipStatus.MEMBERSHIP_STATUS_INVITED,
                          invite_token = "outsider-invite",
                        )
                  )
              )
            ),
        )
      )
    }

    val response = join(OUTSIDER, inviteToken = "outsider-invite")

    val member = response.member!!
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_ACTIVE, member.status)
    assertEquals(OrganizationRole.ORGANIZATION_ROLE_MANAGER, member.role)
    assertEquals(OUTSIDER.userId, member.user_id)
    assertEquals("", member.invite_token)
    // Now an active member, the caller sees the whole organization.
    assertTrue(response.organization!!.members.any { it.email == COLLECTOR.email })
    // The token is single-use.
    assertEquals(
      "",
      storedKenyaForestService().members.single { it.email == OUTSIDER.email }.invite_token,
    )
  }

  @Test
  fun joinByAnActiveMember_keepsTheirMembership() = runTest {
    val before = storedKenyaForestService()
    val membership = before.members.single { it.email == COLLECTOR.email }
    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_ACTIVE, membership.status)

    val response = join(COLLECTOR)

    assertEquals(MembershipStatus.MEMBERSHIP_STATUS_ACTIVE, response.member?.status)
    val after = storedKenyaForestService()
    assertEquals(membership, after.members.single { it.email == COLLECTOR.email })
    assertEquals(before.version, after.version)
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
    assertDenied(COLLECTOR) {
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = KENYA_FOREST_SERVICE,
          mutations = listOf(OrganizationMutation(upsert = Organization(name = "Taken"))),
        )
      )
    }
  }

  @Test
  fun organizationWrites_returnTheAdministratorsImplicitManagerMembership() = runTest {
    // The administrator is only a plain Member of this organization in the stored data.
    val request =
      MutateOrganizationRequest(
        organization_id = ADMIN_MEMBER_ORG,
        mutations =
          listOf(
            OrganizationMutation(
              client_id = "c-admin",
              client_seq = 1L,
              upsert =
                Organization(
                  imagery_sources =
                    listOf(
                      ImagerySource(
                        imagery_source_id = "imagery-admin-topo",
                        name = "Topo",
                        xyz_tiles =
                          XyzTileSource(url_template = "https://example.org/{z}/{x}/{y}.png"),
                      )
                    )
                ),
            )
          ),
      )
    fun Organization.adminMembership() =
      members.single { it.email == ADMIN.email }.let { it.role to it.status }
    val expected =
      OrganizationRole.ORGANIZATION_ROLE_MANAGER to MembershipStatus.MEMBERSHIP_STATUS_ACTIVE

    val written = asCaller(ADMIN) { backend.MutateOrganization(request) }.organization!!
    assertTrue(written.imagery_sources.any { it.imagery_source_id == "imagery-admin-topo" })
    assertEquals(expected, written.adminMembership())

    // A replayed (already applied) mutation returns the same view.
    val replayed = asCaller(ADMIN) { backend.MutateOrganization(request) }.organization!!
    assertEquals(expected, replayed.adminMembership())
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
  fun mutateSurvey_requiresMembershipToTargetOrganization() = runTest {
    val createInOrg =
      MutateSurveyRequest(
        survey_id = testId("outsider-survey"),
        mutations =
          listOf(
            SurveyMutation(
              upsert =
                SurveyDef(
                  title = "Outsider Survey",
                  organization_id = KENYA_FOREST_SERVICE,
                )
            )
          ),
      )
    assertDenied(OUTSIDER) { backend.MutateSurvey(createInOrg) }

    // Active member of Kenya Forest Service can create survey in it.
    val created = asCaller(COLLECTOR) { backend.MutateSurvey(createInOrg) }
    assertEquals(KENYA_FOREST_SERVICE, created.survey?.organization_id)

    // Outsider cannot transfer an existing survey to Kenya Forest Service.
    val personalSurveyId = testId("personal-survey")
    asCaller(OUTSIDER) {
      backend.MutateSurvey(
        MutateSurveyRequest(
          survey_id = personalSurveyId,
          mutations = listOf(SurveyMutation(upsert = SurveyDef(title = "Personal"))),
        )
      )
    }
    val transferToOrg =
      MutateSurveyRequest(
        survey_id = personalSurveyId,
        mutations =
          listOf(SurveyMutation(upsert = SurveyDef(organization_id = KENYA_FOREST_SERVICE))),
      )
    assertDenied(OUTSIDER) { backend.MutateSurvey(transferToOrg) }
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

  @Test
  fun organizationCreationPolicy_enforcesAdminsOnlySponsoredUsersAndAnyone() = runTest {
    suspend fun setPolicy(policy: OrganizationCreationPolicy) {
      asCaller(ADMIN) {
        backend.MutateOrganization(
          MutateOrganizationRequest(
            organization_id = ALL_USERS_ORGANIZATION_ID,
            mutations =
              listOf(
                OrganizationMutation(upsert = Organization(organization_creation_policy = policy))
              ),
          )
        )
      }
    }

    suspend fun createOrgAs(caller: Caller, id: String) =
      asCaller(caller) {
        backend.MutateOrganization(
          MutateOrganizationRequest(
            organization_id = id,
            mutations =
              listOf(
                OrganizationMutation(
                  upsert =
                    Organization(
                      organization_id = id,
                      name = "Org $id",
                      members =
                        listOf(
                          OrganizationMember(
                            user_id = caller.userId,
                            email = caller.email,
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

    // Create a Basic-tier organization with a basic-only member.
    val basicOnlyCaller = caller("uid-basic-only", "basic.only@example.org")
    asCaller(ADMIN) {
      backend.MutateOrganization(
        MutateOrganizationRequest(
          organization_id = "00000019-1111-5000-8000-000000000001",
          mutations =
            listOf(
              OrganizationMutation(
                upsert =
                  Organization(
                    organization_id = "00000019-1111-5000-8000-000000000001",
                    name = "Basic Community",
                    quota_limits = QuotaLimits(tier = QuotaTier.QUOTA_TIER_BASIC),
                    members =
                      listOf(
                        OrganizationMember(
                          user_id = basicOnlyCaller.userId,
                          email = basicOnlyCaller.email,
                          role = OrganizationRole.ORGANIZATION_ROLE_MEMBER,
                          status = MembershipStatus.MEMBERSHIP_STATUS_ACTIVE,
                        )
                      ),
                  )
              )
            ),
        )
      )
    }

    // 1. ADMINS_ONLY: only admins can create organizations; non-admins can read policy without
    // seeing admin emails.
    setPolicy(OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_ADMINS_ONLY)
    val allUsersForOutsider =
      asCaller(OUTSIDER) {
          backend.GetOrganization(
            GetOrganizationRequest(organization_id = ALL_USERS_ORGANIZATION_ID)
          )
        }
        .organization!!
    assertEquals(
      OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_ADMINS_ONLY,
      allUsersForOutsider.organization_creation_policy,
    )
    assertTrue(allUsersForOutsider.members.isEmpty())

    assertDenied(OUTSIDER) { createOrgAs(OUTSIDER, "00000019-1111-5000-8000-000000000010") }
    assertDenied(COLLECTOR) { createOrgAs(COLLECTOR, "00000019-1111-5000-8000-000000000011") }
    assertDenied(basicOnlyCaller) {
      createOrgAs(basicOnlyCaller, "00000019-1111-5000-8000-000000000012")
    }
    createOrgAs(ADMIN, "00000019-1111-5000-8000-000000000013")

    // 2. SPONSORED_USERS: admins and active members of Sponsored-tier orgs (like COLLECTOR in KFS)
    // can create organizations; outsiders and Basic-tier-only members cannot.
    setPolicy(OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_SPONSORED_USERS)
    assertDenied(OUTSIDER) { createOrgAs(OUTSIDER, "00000019-1111-5000-8000-000000000020") }
    assertDenied(basicOnlyCaller) {
      createOrgAs(basicOnlyCaller, "00000019-1111-5000-8000-000000000021")
    }
    assertDenied(KFS_INVITEE) { createOrgAs(KFS_INVITEE, "00000019-1111-5000-8000-000000000022") }
    createOrgAs(COLLECTOR, "00000019-1111-5000-8000-000000000023")
    createOrgAs(ADMIN, "00000019-1111-5000-8000-000000000024")

    // 3. ANYONE: outsiders can create organizations again.
    setPolicy(OrganizationCreationPolicy.ORGANIZATION_CREATION_POLICY_ANYONE)
    createOrgAs(OUTSIDER, "00000019-1111-5000-8000-000000000030")
  }

  companion object {
    const val KENYA = "00000033-6b50-51cd-ac94-baea2ea06d65"
    const val PUBLIC = "00000036-1a1c-5c51-997f-28b67d813aa3"
    const val LINK = "00000031-ffc6-5c8e-934c-d14ec07533ad"
    const val MEKONG = "00000035-caf4-571e-b907-f506f92666ab"
    const val KENYA_FOREST_SERVICE = "00000013-31cc-5c95-90ea-379f624a5c72"
    /** An organization where [ADMIN] is stored as a plain active Member. */
    const val ADMIN_MEMBER_ORG = "00000014-1894-5118-9a64-566bbe3875bf"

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
    val MEKONG_MEMBER = caller("uid-minh-nguyen", "minh.nguyen@example.org")
    /** Invited to [KENYA_FOREST_SERVICE] in the seed, with [KFS_INVITE_TOKEN]. */
    val KFS_INVITEE = caller("uid-wanjiku", "wanjiku.m@example.org")
    const val KFS_INVITE_TOKEN = "kfs-7f3a9c"
    /** An administrator through the data (an active manager of the all-users organization). */
    val ADMIN = caller("uid-maya-lin", "maya.lin@collect-one.example.org")
  }
}
