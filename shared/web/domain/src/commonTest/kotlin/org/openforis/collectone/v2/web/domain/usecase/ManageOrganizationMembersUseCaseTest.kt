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
package org.openforis.collectone.v2.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.datasource.local.store.runNow
import org.openforis.collectone.v2.app.data.datasource.local.store.seededStore
import org.openforis.collectone.v2.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.v2.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.v2.app.domain.model.CachedProfile
import org.openforis.collectone.v2.app.domain.model.MembershipStatus
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationRole
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase.MemberRemoval
import org.openforis.collectone.v2.web.domain.usecase.ManageOrganizationMembersUseCase.RoleChangeRefusal

class ManageOrganizationMembersUseCaseTest {
  private val repository = OrganizationRepositoryImpl(seededStore())
  private val useCase = ManageOrganizationMembersUseCase(repository)
  private val kfs = SampleOrganizationsData.KENYA_FOREST_SERVICE
  private val me = SampleOrganizationsData.SIGNED_IN_EMAIL

  private fun stored(organizationId: String) =
    assertNotNull(runNow { repository.getOrganization(organizationId) })

  @Test
  fun requestToJoin_thenApproveRequest_makesAnActiveMember_withTheGivenProfile() {
    val email = "newcomer@example.org"
    val profile = CachedProfile("New Comer", "avatar:2", "")

    val requested = assertNotNull(runNow { useCase.requestToJoin(kfs, email, profile) })
    assertEquals(MembershipStatus.REQUESTED, requested.member(email)?.status)
    assertEquals(profile, requested.member(email)?.profile)

    val approved = assertNotNull(runNow { useCase.approveRequest(kfs, email) })
    assertEquals(MembershipStatus.ACTIVE, approved.member(email)?.status)
    assertEquals(OrganizationRole.MEMBER, approved.member(email)?.role)
    assertEquals(approved, stored(kfs))

    assertNull(runNow { useCase.requestToJoin("org-missing", email, profile) })
    assertNull(runNow { useCase.approveRequest("org-missing", email) })
  }

  @Test
  fun setMemberRole_changesTheRole_andReturnsNullWhenRefused() {
    val member = stored(kfs).activeMembers.first { it.role == OrganizationRole.MEMBER }

    val updated =
      assertNotNull(runNow { useCase.setMemberRole(kfs, member.email, OrganizationRole.MANAGER) })
    assertEquals(OrganizationRole.MANAGER, updated.roleOf(member.email))

    // Demote everyone: the last Manager stays.
    val managers = stored(kfs).managers
    val results = managers.map {
      runNow { useCase.setMemberRole(kfs, it.email, OrganizationRole.MEMBER) }
    }
    assertNull(results.last())
    assertEquals(listOf(managers.last().email), stored(kfs).managers.map { it.email })

    assertNull(runNow { useCase.setMemberRole("org-missing", me, OrganizationRole.MEMBER) })
  }

  @Test
  fun roleChangeRefusal_namesEveryoneBeingAMemberOnlyForOtherRolesInTheSyntheticOrganization() {
    val allUsers = Organization(Organization.ALL_USERS_ID, "All users", isSynthetic = true)
    val regular = Organization("org-1", "Mangrove Watch")

    assertEquals(
      RoleChangeRefusal.EveryoneIsMember("All users"),
      useCase.roleChangeRefusal(allUsers, OrganizationRole.MEMBER),
    )
    assertEquals(
      RoleChangeRefusal.LastManager,
      useCase.roleChangeRefusal(allUsers, OrganizationRole.MANAGER),
    )
    for (role in OrganizationRole.entries) {
      assertEquals(RoleChangeRefusal.LastManager, useCase.roleChangeRefusal(regular, role))
      // An organization that no longer exists is reported like a last Manager.
      assertEquals(RoleChangeRefusal.LastManager, useCase.roleChangeRefusal(null, role))
    }
  }

  @Test
  fun removeMember_removesSomeoneElse_andSaysItWasNotTheSignedInUser() {
    val other = stored(kfs).activeMembers.first { it.email != me }

    val removal =
      assertIs<MemberRemoval.Removed>(runNow { useCase.removeMember(kfs, other.email, me) })

    assertFalse(removal.wasSelf)
    assertNull(removal.organization.member(other.email))
    assertEquals(removal.organization, stored(kfs))
  }

  @Test
  fun removeMember_ofTheSignedInUser_isLeaving_whateverTheCaseOfTheAddress() {
    assertTrue(stored(kfs).managers.any { it.email != me })

    val removal =
      assertIs<MemberRemoval.Removed>(runNow { useCase.removeMember(kfs, me, me.uppercase()) })

    assertTrue(removal.wasSelf)
    assertFalse(stored(kfs).isMember(me))
  }

  @Test
  fun removeMember_isRefused_forTheLastManager_andForAMissingOrganization() {
    stored(kfs)
      .managers
      .filter { it.email != me }
      .forEach {
        runNow { useCase.setMemberRole(kfs, it.email, OrganizationRole.MEMBER) }
      }

    assertEquals(MemberRemoval.Refused, runNow { useCase.removeMember(kfs, me, me) })
    assertTrue(stored(kfs).isMember(me))
    assertEquals(MemberRemoval.Refused, runNow { useCase.removeMember("org-missing", me, me) })
  }
}
