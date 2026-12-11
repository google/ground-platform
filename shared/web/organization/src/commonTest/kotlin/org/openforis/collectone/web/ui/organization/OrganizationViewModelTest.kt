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
package org.openforis.collectone.web.ui.organization

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.MembershipStatus
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationCreationPolicy
import org.openforis.collectone.app.domain.model.OrganizationRole
import org.openforis.collectone.app.domain.model.OrganizationType
import org.openforis.collectone.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.app.domain.model.QuotaTier
import org.openforis.collectone.web.domain.model.OrganizationRelation
import org.openforis.collectone.web.domain.model.relationTo
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_error_already_invited
import org.openforis.collectone.web.resources.org_error_invalid_email
import org.openforis.collectone.web.resources.org_error_not_found
import org.openforis.collectone.web.resources.org_notice_create_failed
import org.openforis.collectone.web.resources.org_notice_create_failed_country
import org.openforis.collectone.web.resources.org_notice_created
import org.openforis.collectone.web.resources.org_notice_deleted
import org.openforis.collectone.web.resources.org_notice_last_manager_leave
import org.openforis.collectone.web.resources.org_notice_last_manager_role
import org.openforis.collectone.web.resources.org_notice_left
import org.openforis.collectone.web.resources.org_notice_role_all_users
import org.openforis.collectone.web.resources.org_notice_save_failed_country
import org.openforis.collectone.web.ui.text.organizationMessage

/** The organizations directory and an organization's page, details, and members. */
class OrganizationViewModelTest {
  @Test
  fun initialState_hasSeededOrganizations_andNothingOpen() {
    val f = OrganizationTestFixture()
    assertTrue(f.uiState.organizations.isNotEmpty())
    assertTrue(f.uiState.surveys.isNotEmpty())
    assertEquals(SampleOrganizationsData.SIGNED_IN_EMAIL, f.me)
    assertTrue(f.uiState.isSignedIn)
    assertNull(f.uiState.openOrganizationId)
    assertNull(f.uiState.openOrganization)
    assertNull(f.uiState.notice)
    assertTrue(f.uiState.myOrganizations.none { it.isSynthetic })
    assertTrue(f.uiState.organizations.any { it.isSynthetic })
    assertTrue(f.uiState.myOrganizations.any { it.id == f.kfs.id })
    assertTrue(f.uiState.discoverableOrganizations.none { it.isMember(f.me) || it.isSynthetic })
    assertTrue(f.uiState.managesOrganization(f.kfs))
    assertEquals(OrganizationRelation.MANAGER, f.uiState.relationTo(f.kfs))
    assertTrue(f.uiState.surveyCountInOrganization(f.kfs.id) > 0)
    assertEquals(
      f.uiState.surveys.filter { it.organizationId == f.kfs.id },
      f.uiState.surveysInOrganization(f.kfs.id),
    )
    assertFalse(f.uiState.isSaving)
  }

  @Test
  fun isSaving_defaultsToFalse_andIsFalseAfterMutations() {
    val f = OrganizationTestFixture()
    assertFalse(f.uiState.isSaving)

    f.viewModel.updateOrganizationDetails(
      organizationId = f.kfs.id,
      name = "Kenya Forest Service Updated",
      description = f.kfs.description,
      websiteUrl = f.kfs.websiteUrl,
      isListed = f.kfs.isListed,
      organizationType = f.kfs.organizationType,
      countryCode = f.kfs.countryCode,
    )
    assertFalse(f.uiState.isSaving)
    assertEquals("Kenya Forest Service Updated", f.kfs.name)
  }

  @Test
  fun updateOrganizationQuotaLimits_persistsChanges() {
    val f = OrganizationTestFixture()
    val orgId = SampleOrganizationsData.KENYA_FOREST_SERVICE
    val customLimits =
      QuotaLimitsConfig(
        tier = QuotaTier.SPONSORED,
        maxSurveysPerOwner = 15,
        maxFormsPerSurvey = 12,
      )
    f.viewModel.updateOrganizationQuotaLimits(orgId, customLimits)
    val updated = f.organization(orgId)
    assertEquals(QuotaTier.SPONSORED, updated.quotaLimits.tier)
    assertEquals(15, updated.quotaLimits.maxSurveysPerOwner)
    assertEquals(12, updated.quotaLimits.maxFormsPerSurvey)
  }

  @Test
  fun updateOrganizationCostControls_persistsCreationPolicyOnlyOnAllUsers() {
    val f = OrganizationTestFixture()
    val limits = QuotaLimitsConfig(tier = QuotaTier.BASIC, maxSurveysPerOwner = 7)

    f.viewModel.updateOrganizationCostControls(
      organizationId = SampleOrganizationsData.ALL_USERS,
      limits = limits,
      creationPolicy = OrganizationCreationPolicy.SPONSORED_USERS,
    )
    assertEquals(
      OrganizationCreationPolicy.SPONSORED_USERS,
      f.organization(SampleOrganizationsData.ALL_USERS).organizationCreationPolicy,
    )
    assertEquals(
      7,
      f.organization(SampleOrganizationsData.ALL_USERS).quotaLimits.maxSurveysPerOwner,
    )

    f.viewModel.updateOrganizationCostControls(
      organizationId = SampleOrganizationsData.KENYA_FOREST_SERVICE,
      limits = limits,
      creationPolicy = OrganizationCreationPolicy.ADMINS_ONLY,
    )
    assertEquals(
      OrganizationCreationPolicy.ANYONE,
      f.organization(SampleOrganizationsData.KENYA_FOREST_SERVICE).organizationCreationPolicy,
    )
  }

  @Test
  fun canCreateOrganization_respectsPolicyAndBlocksUnauthorizedCreation() {
    val f = OrganizationTestFixture()
    val outsider = "outsider@example.org"
    val sponsoredMember = "member@example.org"
    val basicMember = "basic@example.org"

    runTest {
      f.organizationRepository.createOrganization(
        organization =
          Organization(
            id = "org-sponsored-only",
            name = "Sponsored Partner",
            quotaLimits = QuotaLimitsConfig.SPONSORED,
          ),
        creatorEmail = sponsoredMember,
      )
      f.organizationRepository.createOrganization(
        organization =
          Organization(
            id = "org-basic-only",
            name = "Community Group",
            quotaLimits = QuotaLimitsConfig.BASIC,
          ),
        creatorEmail = basicMember,
      )
    }

    // ADMINS_ONLY: only platform admins can create organizations.
    f.viewModel.updateOrganizationCostControls(
      organizationId = SampleOrganizationsData.ALL_USERS,
      limits = QuotaLimitsConfig.BASIC,
      creationPolicy = OrganizationCreationPolicy.ADMINS_ONLY,
    )
    assertTrue(f.uiState.canCreateOrganization)
    assertFalse(f.uiState.copy(signedInUserEmail = sponsoredMember).canCreateOrganization)
    assertFalse(f.uiState.copy(signedInUserEmail = basicMember).canCreateOrganization)
    assertFalse(f.uiState.copy(signedInUserEmail = outsider).canCreateOrganization)

    // SPONSORED_USERS: admins and active members of Sponsored-tier orgs can create organizations.
    f.viewModel.updateOrganizationCostControls(
      organizationId = SampleOrganizationsData.ALL_USERS,
      limits = QuotaLimitsConfig.BASIC,
      creationPolicy = OrganizationCreationPolicy.SPONSORED_USERS,
    )
    assertTrue(f.uiState.canCreateOrganization)
    assertTrue(f.uiState.copy(signedInUserEmail = sponsoredMember).canCreateOrganization)
    assertFalse(f.uiState.copy(signedInUserEmail = basicMember).canCreateOrganization)
    assertFalse(f.uiState.copy(signedInUserEmail = outsider).canCreateOrganization)

    // ANYONE: any signed-in user can create organizations.
    f.viewModel.updateOrganizationCostControls(
      organizationId = SampleOrganizationsData.ALL_USERS,
      limits = QuotaLimitsConfig.BASIC,
      creationPolicy = OrganizationCreationPolicy.ANYONE,
    )
    assertTrue(f.uiState.copy(signedInUserEmail = outsider).canCreateOrganization)

    // Signed-out users cannot create organizations.
    assertFalse(f.uiState.copy(isSignedIn = false).canCreateOrganization)

    // Guard in createOrganization blocks creation when signed-in user is not permitted.
    f.viewModel.updateOrganizationCostControls(
      organizationId = SampleOrganizationsData.ALL_USERS,
      limits = QuotaLimitsConfig.BASIC,
      creationPolicy = OrganizationCreationPolicy.ADMINS_ONLY,
    )
    runTest { f.authRepository.signOut() }
    val countBefore = f.uiState.organizations.size
    f.viewModel.createOrganization("Blocked Org", "", true)
    assertEquals(countBefore, f.uiState.organizations.size)
    assertEquals(
      organizationMessage(Res.string.org_notice_create_failed, "Blocked Org"),
      f.uiState.notice,
    )
  }

  @Test
  fun openOrganization_andOpenOrganizations_publishNavigationEvents_andClearTheNotice() = runTest {
    val f = OrganizationTestFixture()
    f.viewModel.events.test {
      f.viewModel.openOrganization(f.kfs.id)
      assertEquals(f.kfs.id, f.uiState.openOrganizationId)
      assertEquals(f.kfs, f.uiState.openOrganization)
      assertEquals(OrganizationEvent.OrganizationOpened(f.kfs.id), expectMostRecentItem())

      f.viewModel.openOrganizations()
      assertEquals(OrganizationEvent.OrganizationsOpened, expectMostRecentItem())
      // The directory keeps the last open ID so `#organization/<id>` can be restored.
      assertEquals(f.kfs.id, f.uiState.openOrganizationId)
    }
  }

  @Test
  fun createOrganization_storesItWithTheCreatorAsManager_opensIt_andNotices() = runTest {
    val f = OrganizationTestFixture()
    f.viewModel.events.test {
      val before = f.uiState.organizations.size
      val id = f.viewModel.createOrganization("  Mangrove Watch ", " Coastal monitoring ", false)
      val created = f.organization(id)
      assertEquals(before + 1, f.uiState.organizations.size)
      assertEquals("Mangrove Watch", created.name)
      assertEquals("Coastal monitoring", created.description)
      assertFalse(created.isListed)
      assertTrue(created.isManager(f.me))
      assertEquals(id, f.uiState.openOrganizationId)
      assertEquals(
        organizationMessage(Res.string.org_notice_created, "Mangrove Watch"),
        f.uiState.notice,
      )
      assertEquals(OrganizationEvent.OrganizationOpened(id), expectMostRecentItem())

      f.viewModel.dismissNotice()
      assertNull(f.uiState.notice)

      // A second organization with the same name gets its own random ID.
      assertNotEquals(id, f.viewModel.createOrganization("Mangrove Watch", "", true))
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun updateOrganizationDetails_trimsFields() {
    val f = OrganizationTestFixture()
    f.viewModel.updateOrganizationDetails(
      f.kfs.id,
      " KFS ",
      " Forests ",
      " https://forestry.example.org ",
      false,
      OrganizationType.GOVERNMENT_AGENCY,
      "KE",
    )
    val updated = f.kfs
    assertEquals("KFS", updated.name)
    assertEquals("Forests", updated.description)
    assertEquals("https://forestry.example.org", updated.websiteUrl)
    assertFalse(updated.isListed)
  }

  @Test
  fun createOrganization_persistsTheTypeAndCountry() {
    val f = OrganizationTestFixture()
    val id =
      f.viewModel.createOrganization(
        name = "Sahel Growers",
        description = "",
        isListed = true,
        organizationType = OrganizationType.COOPERATIVE,
        countryCode = "sn",
      )
    val created = f.organization(id)
    assertEquals(OrganizationType.COOPERATIVE, created.organizationType)
    assertEquals("SN", created.countryCode)
    assertEquals("Senegal", created.country?.name)

    // Both are optional.
    val plain = f.organization(f.viewModel.createOrganization("Plain", "", true))
    assertNull(plain.organizationType)
    assertNull(plain.countryCode)
  }

  @Test
  fun createOrganization_withAnUnknownCountry_storesNothing_andNotices() {
    val f = OrganizationTestFixture()
    val before = f.uiState.organizations.size
    val id = f.viewModel.createOrganization("Nowhere", "", true, OrganizationType.OTHER, "QQ")
    assertNull(f.uiState.organization(id))
    assertEquals(before, f.uiState.organizations.size)
    assertEquals(
      organizationMessage(Res.string.org_notice_create_failed_country, "Nowhere"),
      f.uiState.notice,
    )
    assertNull(f.uiState.openOrganizationId)
  }

  @Test
  fun updateOrganizationDetails_persistsTypeAndCountry_andBlankClearsTheCountry() {
    val f = OrganizationTestFixture()
    val kfs = f.kfs
    f.viewModel.updateOrganizationDetails(
      kfs.id,
      kfs.name,
      kfs.description,
      kfs.websiteUrl,
      kfs.isListed,
      OrganizationType.RESEARCH,
      " ug ",
    )
    assertEquals(OrganizationType.RESEARCH, f.kfs.organizationType)
    assertEquals("UG", f.kfs.countryCode)

    f.viewModel.updateOrganizationDetails(
      kfs.id,
      kfs.name,
      kfs.description,
      kfs.websiteUrl,
      kfs.isListed,
      null,
      "",
    )
    assertNull(f.kfs.organizationType)
    assertNull(f.kfs.countryCode)
  }

  @Test
  fun updateOrganizationDetails_persistsAndClearsLogoUrl() {
    val f = OrganizationTestFixture()
    val kfs = f.kfs
    val logoDataUrl = "data:image/png;base64,iVBORw0KGgo="

    f.viewModel.updateOrganizationDetails(
      organizationId = kfs.id,
      name = kfs.name,
      description = kfs.description,
      websiteUrl = kfs.websiteUrl,
      isListed = kfs.isListed,
      organizationType = kfs.organizationType,
      countryCode = kfs.countryCode,
      logoUrl = "  $logoDataUrl  ",
    )
    assertEquals(logoDataUrl, f.kfs.logoUrl)

    f.viewModel.updateOrganizationDetails(
      organizationId = kfs.id,
      name = kfs.name,
      description = kfs.description,
      websiteUrl = kfs.websiteUrl,
      isListed = kfs.isListed,
      organizationType = kfs.organizationType,
      countryCode = kfs.countryCode,
      logoUrl = null,
    )
    assertNull(f.kfs.logoUrl)
  }

  @Test
  fun updateOrganizationDetails_withAnUnknownCountry_savesNothing_andNotices() {
    val f = OrganizationTestFixture()
    val before = f.kfs
    f.viewModel.updateOrganizationDetails(
      before.id,
      "Renamed",
      before.description,
      before.websiteUrl,
      before.isListed,
      OrganizationType.NGO,
      "Kenya",
    )
    assertEquals(before, f.kfs)
    assertEquals(organizationMessage(Res.string.org_notice_save_failed_country), f.uiState.notice)
  }

  @Test
  fun allUsers_hidesTypeAndCountry_andIgnoresEditsToThem() {
    val f = OrganizationTestFixture()
    val allUsers = f.organization(SampleOrganizationsData.ALL_USERS)
    assertFalse(allUsers.hasTypeAndCountry)
    assertTrue(f.kfs.hasTypeAndCountry)

    f.viewModel.updateOrganizationDetails(
      allUsers.id,
      allUsers.name,
      "Platform-wide",
      allUsers.websiteUrl,
      allUsers.isListed,
      OrganizationType.NGO,
      "KE",
    )
    val updated = f.organization(SampleOrganizationsData.ALL_USERS)
    assertEquals("Platform-wide", updated.description)
    assertNull(updated.organizationType)
    assertNull(updated.countryCode)
  }

  @Test
  fun excludeFromPlatformAggregates_isOffByDefault_andOnlyManagersChangeIt() {
    val f = OrganizationTestFixture()
    assertFalse(f.kfs.excludeFromPlatformAggregates)
    // The sample Open Foris Community keeps its data out of platform-wide numbers.
    assertTrue(
      f.organization(SampleOrganizationsData.OPEN_FORIS_COMMUNITY).excludeFromPlatformAggregates
    )

    f.viewModel.setExcludeFromPlatformAggregates(f.kfs.id, true)
    assertTrue(f.kfs.excludeFromPlatformAggregates)
    f.viewModel.setExcludeFromPlatformAggregates(f.kfs.id, false)
    assertFalse(f.kfs.excludeFromPlatformAggregates)

    // The signed-in user is only a Member of the Mekong alliance, and "All users" never opts out.
    val mekong = SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE
    f.viewModel.setExcludeFromPlatformAggregates(mekong, true)
    assertFalse(f.organization(mekong).excludeFromPlatformAggregates)
    f.viewModel.setExcludeFromPlatformAggregates(SampleOrganizationsData.ALL_USERS, true)
    assertFalse(f.organization(SampleOrganizationsData.ALL_USERS).excludeFromPlatformAggregates)
  }

  @Test
  fun deleteOrganization_returnsToTheDirectory_andNotices() = runTest {
    val f = OrganizationTestFixture()
    f.viewModel.events.test {
      val name = f.kfs.name
      f.viewModel.openOrganization(f.kfs.id)
      f.viewModel.deleteOrganization(f.kfs.id)
      assertNull(f.uiState.organization(SampleOrganizationsData.KENYA_FOREST_SERVICE))
      assertNull(f.uiState.openOrganizationId)
      assertEquals(organizationMessage(Res.string.org_notice_deleted, name), f.uiState.notice)
      assertEquals(OrganizationEvent.OrganizationsOpened, expectMostRecentItem())
    }
  }

  @Test
  fun inviteMember_validatesTheAddress_thenAddsAnInvite_whichCanBeReset() {
    val f = OrganizationTestFixture()
    val orgId = f.kfs.id
    assertEquals(
      organizationMessage(Res.string.org_error_invalid_email),
      f.membersViewModel.inviteMember(orgId, "nope", OrganizationRole.MEMBER),
    )
    assertNotNull(f.membersViewModel.inviteMember(orgId, f.me, OrganizationRole.MEMBER))
    assertEquals(
      organizationMessage(Res.string.org_error_not_found),
      f.membersViewModel.inviteMember("org-missing", "a@example.org", OrganizationRole.MEMBER),
    )

    assertNull(
      f.membersViewModel.inviteMember(orgId, " New.Person@Example.org ", OrganizationRole.MANAGER)
    )
    val invited = f.kfs.member("new.person@example.org")!!
    assertEquals(MembershipStatus.INVITED, invited.status)
    assertEquals(OrganizationRole.MANAGER, invited.role)
    val token = assertNotNull(invited.inviteToken)
    assertEquals(
      organizationMessage(Res.string.org_error_already_invited, invited.email),
      f.membersViewModel.inviteMember(orgId, invited.email, OrganizationRole.MEMBER),
    )

    // Re-issuing the link keeps the invite pending but replaces its token, invalidating the old
    // link (see InviteOrganizationMemberUseCase.resetInviteLink).
    f.membersViewModel.resetInviteLink(orgId, invited.email)
    val reset = f.kfs.member(invited.email)!!
    assertEquals(MembershipStatus.INVITED, reset.status)
    assertNotEquals(token, assertNotNull(reset.inviteToken))
  }

  @Test
  fun requestToJoin_thenApprove_makesTheSignedInUserAMember() {
    val f = OrganizationTestFixture()
    val listed = f.uiState.discoverableOrganizations.first { it.member(f.me) == null }
    f.membersViewModel.requestToJoin(listed.id)
    assertEquals(MembershipStatus.REQUESTED, f.organization(listed.id).member(f.me)?.status)
    assertEquals(OrganizationRelation.REQUESTED, f.uiState.relationTo(f.organization(listed.id)))

    f.membersViewModel.approveRequest(listed.id, f.me)
    assertTrue(f.organization(listed.id).isMember(f.me))
    assertTrue(f.uiState.signedInUserOrganizations.any { it.id == listed.id })
  }

  @Test
  fun setMemberRole_refusesToDemoteTheLastManager_withANotice() {
    val f = OrganizationTestFixture()
    val orgId = f.kfs.id
    // Demote every other Manager first so the signed-in user is the last one.
    f.kfs.managers
      .filter { it.email != f.me }
      .forEach { f.membersViewModel.setMemberRole(orgId, it.email, OrganizationRole.MEMBER) }
    assertEquals(listOf(f.me), f.kfs.managers.map { it.email })
    assertNull(f.uiState.notice)

    f.membersViewModel.setMemberRole(orgId, f.me, OrganizationRole.MEMBER)
    assertEquals(OrganizationRole.MANAGER, f.kfs.roleOf(f.me))
    assertEquals(
      organizationMessage(Res.string.org_notice_last_manager_role),
      f.uiState.notice,
    )
  }

  @Test
  fun removeMember_removesOthers_andLeavingReturnsToTheDirectory() = runTest {
    val f = OrganizationTestFixture()
    f.membersViewModel.events.test {
      val orgId = f.kfs.id
      val other = f.kfs.activeMembers.first { it.email != f.me && !it.isActiveManager }
      f.membersViewModel.removeMember(orgId, other.email)
      assertNull(f.kfs.member(other.email))

      // Leaving as the last Manager is refused.
      f.kfs.managers
        .filter { it.email != f.me }
        .forEach { f.membersViewModel.setMemberRole(orgId, it.email, OrganizationRole.MEMBER) }
      f.viewModel.openOrganization(orgId)
      f.membersViewModel.removeMember(orgId, f.me)
      assertTrue(f.kfs.isMember(f.me))
      assertEquals(orgId, f.uiState.openOrganizationId)
      assertEquals(organizationMessage(Res.string.org_notice_last_manager_leave), f.uiState.notice)

      // Hand over, then leave.
      val successor = f.kfs.activeMembers.first { it.email != f.me }
      f.membersViewModel.setMemberRole(orgId, successor.email, OrganizationRole.MANAGER)
      val name = f.kfs.name
      f.membersViewModel.removeMember(orgId, f.me)
      assertFalse(f.kfs.isMember(f.me))
      assertNull(f.uiState.openOrganizationId)
      assertEquals(organizationMessage(Res.string.org_notice_left, name), f.uiState.notice)
      assertEquals(OrganizationEvent.OrganizationsOpened, expectMostRecentItem())
    }
  }

  @Test
  fun reset_clearsTheOpenOrganizationAndNotice() {
    val f = OrganizationTestFixture()
    f.viewModel.createOrganization("Temp", "", true)
    assertNotNull(f.uiState.openOrganizationId)
    assertNotNull(f.uiState.notice)
    f.viewModel.reset()
    assertNull(f.uiState.openOrganizationId)
    assertNull(f.uiState.notice)
  }

  @Test
  fun allUsers_onlyInvitesManagers_andRefusesDemotionWithANotice() {
    val f = OrganizationTestFixture()
    val allUsers = Organization.ALL_USERS_ID
    assertNotNull(
      f.membersViewModel.inviteMember(allUsers, "new@example.org", OrganizationRole.MEMBER)
    )
    assertNull(
      f.membersViewModel.inviteMember(allUsers, "new@example.org", OrganizationRole.MANAGER)
    )
    f.membersViewModel.setMemberRole(allUsers, f.me, OrganizationRole.MEMBER)
    assertEquals(
      organizationMessage(Res.string.org_notice_role_all_users, f.organization(allUsers).name),
      f.uiState.notice,
    )
  }

  @Test
  fun openAdminPanel_routesToAllUsersOrganization_andExcludesFromMyOrganizations() = runTest {
    val f = OrganizationTestFixture()
    f.viewModel.events.test {
      assertTrue(f.uiState.isPlatformAdmin)
      assertTrue(f.uiState.myOrganizations.none { it.id == Organization.ALL_USERS_ID })

      f.viewModel.openAdminPanel()

      assertEquals(Organization.ALL_USERS_ID, f.uiState.openOrganizationId)
      assertEquals(OrganizationEvent.AdminPanelOpened, expectMostRecentItem())

      // Calling openOrganization with ALL_USERS_ID normalizes to openAdminPanel
      f.viewModel.openOrganization(Organization.ALL_USERS_ID)
      assertEquals(Organization.ALL_USERS_ID, f.uiState.openOrganizationId)
      assertEquals(OrganizationEvent.AdminPanelOpened, expectMostRecentItem())
    }
  }
}
