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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.ImagerySourceType
import org.openforis.collectone.app.domain.model.OrganizationRole
import org.openforis.collectone.app.domain.model.library.LibraryStatus
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_error_imagery_invalid_xyz_url
import org.openforis.collectone.web.resources.org_error_imagery_name_required
import org.openforis.collectone.web.resources.org_error_library_managers_only
import org.openforis.collectone.web.resources.org_error_not_found
import org.openforis.collectone.web.resources.org_notice_create_failed
import org.openforis.collectone.web.resources.org_notice_left
import org.openforis.collectone.web.ui.text.organizationMessage

/**
 * Refusals and fallbacks of the organization pages that [OrganizationViewModelTest] doesn't reach:
 * what is recorded about the signed-in user, changes to organizations and library entries that no
 * longer exist, and library actions by people who don't manage the organization.
 */
class OrganizationViewModelRefusalsTest {
  @Test
  fun requestToJoin_andCreateOrganization_recordTheSignedInUsersNameAndPicture() {
    val f = OrganizationTestFixture()
    val expected = CachedProfile(f.uiState.signedInUserName, "avatar:2", "")

    val listed = f.uiState.discoverableOrganizations.first { it.member(f.me) == null }
    f.membersViewModel.requestToJoin(listed.id)
    assertEquals(expected, f.organization(listed.id).member(f.me)?.profile)

    val created = f.viewModel.createOrganization("Mangrove Watch", "", false)
    assertEquals(expected, f.organization(created).member(f.me)?.profile)
  }

  @Test
  fun createOrganization_withATakenId_storesNothing_andNotices() {
    val f =
      OrganizationTestFixture(newOrganizationId = { SampleOrganizationsData.KENYA_FOREST_SERVICE })
    val before = f.uiState.organizations
    f.viewModel.openOrganization(SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE)

    val id = f.viewModel.createOrganization("Mangrove Watch", "", false)

    assertEquals(SampleOrganizationsData.KENYA_FOREST_SERVICE, id)
    assertEquals(before, f.uiState.organizations)
    assertEquals(SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE, f.uiState.openOrganizationId)
    assertEquals(
      organizationMessage(Res.string.org_notice_create_failed, "Mangrove Watch"),
      f.uiState.notice,
    )
  }

  @Test
  fun setMemberRole_andRemoveMember_inAMissingOrganization_showNotFoundNotice() {
    val f = OrganizationTestFixture()
    f.membersViewModel.setMemberRole("org-missing", f.me, OrganizationRole.MEMBER)
    assertEquals(organizationMessage(Res.string.org_error_not_found), f.uiState.notice)

    f.membersViewModel.removeMember("org-missing", f.me)
    assertEquals(organizationMessage(Res.string.org_error_not_found), f.uiState.notice)
  }

  @Test
  fun removeMember_treatsTheSignedInUsersAddressInAnotherCaseAsLeaving() {
    val f = OrganizationTestFixture()
    val orgId = f.kfs.id
    val name = f.kfs.name
    f.viewModel.openOrganization(orgId)

    f.membersViewModel.removeMember(orgId, f.me.uppercase())

    assertNull(f.uiState.openOrganizationId)
    assertEquals(organizationMessage(Res.string.org_notice_left, name), f.uiState.notice)
  }

  @Test
  fun updateImagerySource_validatesTheUrlByTheSourcesType() {
    val f = OrganizationTestFixture()
    val orgId = f.kfs.id
    assertNull(
      f.imageryViewModel.addImagerySource(orgId, "Canopy", type = ImagerySourceType.EARTH_ENGINE)
    )
    val source = f.kfs.imagerySources.last()
    assertEquals(ImagerySourceType.EARTH_ENGINE, source.type)

    // An Earth Engine source has no URL, so a blank one is accepted.
    assertNull(f.imageryViewModel.updateImagerySource(orgId, source.id, " Canopy 2 ", "", true))
    val edited = f.kfs.imagerySources.first { it.id == source.id }
    assertEquals("Canopy 2", edited.name)
    assertTrue(edited.allowOfflineDownload)
    assertEquals(
      organizationMessage(Res.string.org_error_imagery_name_required),
      f.imageryViewModel.updateImagerySource(orgId, source.id, " ", "", true),
    )

    // A source or organization that isn't there is validated as an XYZ tile source.
    val xyzError = organizationMessage(Res.string.org_error_imagery_invalid_xyz_url)
    assertEquals(
      xyzError,
      f.imageryViewModel.updateImagerySource(orgId, "missing", "Canopy", "", true),
    )
    assertEquals(
      xyzError,
      f.imageryViewModel.updateImagerySource("org-missing", source.id, "Canopy", "", true),
    )
    val sources = f.kfs.imagerySources
    assertNull(
      f.imageryViewModel.updateImagerySource(
        orgId,
        "missing",
        "Canopy",
        "https://tile.opentopomap.org/{z}/{x}/{y}.png",
        true,
      )
    )
    assertEquals(sources, f.kfs.imagerySources)
  }

  @Test
  fun updatePurposePack_ofAPackThatIsGone_storesItAsANewPack() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)
    val packId = "org.${f.kfs.id}.gone"
    assertTrue(f.library.purposePacks.none { it.entry.id == packId })

    assertNull(
      f.libraryViewModel.updatePurposePack(
        organizationId = f.kfs.id,
        packId = packId,
        title = " Restoration ",
        description = "Planting",
        icon = "eco",
        pillar = null,
        status = LibraryStatus.STABLE,
        formTemplateIds = listOf("tpl-1"),
      )
    )

    val stored = f.library.purposePacks.first { it.entry.id == packId }.entry
    assertEquals(f.kfs.id, stored.organizationId)
    assertEquals("Restoration", stored.title.text)
    assertEquals("Planting", stored.description.text)
    assertEquals("eco", stored.icon)
    assertEquals(LibraryStatus.STABLE, stored.status)
    assertEquals(listOf("tpl-1"), stored.formTemplateIds)
  }

  @Test
  fun createTemplate_withPurposePacks_listsTheTemplateInThosePacks() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)
    assertNull(f.libraryViewModel.createPurposePack(f.kfs.id, "Audits"))
    val packId = "org.${f.kfs.id}.audits"

    assertNull(
      f.libraryViewModel.createTemplate(f.kfs.id, "Tree audit", "", emptyList(), listOf(packId))
    )

    val template = f.library.formTemplates.first { it.entry.title.text == "Tree audit" }
    val pack = f.library.purposePacks.first { it.entry.id == packId }.entry
    assertEquals(listOf(template.entry.id), pack.formTemplateIds)
  }

  @Test
  fun libraryEdits_inAMissingOrganization_orByANonManager_areRefused() {
    val f = OrganizationTestFixture()
    assertEquals(
      organizationMessage(Res.string.org_error_not_found),
      f.libraryViewModel.updateTemplateDetails("org-missing", "eudr_plot_registration", "Mine", ""),
    )
    val mekong = SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE
    assertEquals(
      organizationMessage(Res.string.org_error_library_managers_only, f.organization(mekong).name),
      f.libraryViewModel.updateTemplateDetails(mekong, "eudr_plot_registration", "Mine", ""),
    )
  }

  @Test
  fun libraryActionsWithoutAResult_byANonManager_changeNothing_andReportPermissionError() {
    val f = OrganizationTestFixture()
    val mekong = SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE
    f.viewModel.openOrganization(mekong)
    val before = f.library
    assertFalse(before.canEdit)
    val template = assertNotNull(before.formTemplates.firstOrNull()).entry
    val pack = assertNotNull(before.purposePacks.firstOrNull()).entry

    f.libraryViewModel.setTemplatePurposePacks(mekong, template.id, emptyList())
    f.libraryViewModel.deleteTemplate(mekong, template.id)
    f.libraryViewModel.deletePurposePack(mekong, pack.id)
    f.libraryViewModel.setGlobalEntryHidden(mekong, template.id, true)

    assertEquals(before, f.library)
    assertEquals(
      organizationMessage(Res.string.org_error_library_managers_only, f.organization(mekong).name),
      f.uiState.notice,
    )
    assertFalse(f.uiState.isSaving)
  }

  @Test
  fun memberActions_onMissingOrganization_reportNotFound() {
    val f = OrganizationTestFixture()
    f.membersViewModel.setMemberRole("org-missing", f.me, OrganizationRole.MEMBER)
    assertEquals(organizationMessage(Res.string.org_error_not_found), f.uiState.notice)

    f.viewModel.dismissNotice()
    f.membersViewModel.removeMember("org-missing", f.me)
    assertEquals(organizationMessage(Res.string.org_error_not_found), f.uiState.notice)
  }
}
