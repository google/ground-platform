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
package org.openforis.collectone.v2.web.ui.organization

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.data.datasource.local.store.seededStore
import org.openforis.collectone.v2.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.v2.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.v2.app.domain.model.CachedProfile
import org.openforis.collectone.v2.app.domain.model.ImagerySourceType
import org.openforis.collectone.v2.app.domain.model.LibraryStatus
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationRole
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.core.ids.RecordIds
import org.openforis.collectone.v2.web.domain.usecase.CreateOrganizationUseCase
import org.openforis.collectone.v2.web.domain.usecase.InviteOrganizationMemberUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageImagerySourcesUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_error_library_managers_only
import org.openforis.collectone.v2.web.resources.org_error_not_found
import org.openforis.collectone.v2.web.resources.org_notice_create_failed
import org.openforis.collectone.v2.web.resources.org_notice_last_manager_leave
import org.openforis.collectone.v2.web.resources.org_notice_last_manager_role
import org.openforis.collectone.v2.web.resources.org_notice_left
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage
import org.openforis.collectone.v2.web.ui.text.organizationMessage

/**
 * Refusals and fallbacks of the organization pages that [OrganizationViewModelTest] doesn't reach:
 * what is recorded about the signed-in user, changes to organizations and library entries that no
 * longer exist, and library actions by people who don't manage the organization.
 */
class OrganizationViewModelRefusalsTest {
  private class Fixture(newOrganizationId: () -> String = RecordIds::newId) {
    val store = seededStore()
    val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    val organizationRepository = OrganizationRepositoryImpl(store)
    val libraryRepository = LibraryRepositoryImpl(store)
    val authRepository = AuthRepositoryImpl()
    val viewModel =
      OrganizationViewModel(
        organizationRepository = organizationRepository,
        surveyRepository = SurveyRepositoryImpl(store),
        authRepository = authRepository,
        createOrganizationUseCase =
          CreateOrganizationUseCase(organizationRepository, newOrganizationId),
        inviteMemberUseCase = InviteOrganizationMemberUseCase(organizationRepository),
        manageImagerySourcesUseCase = ManageImagerySourcesUseCase(organizationRepository),
        libraryRepository = libraryRepository,
        manageLibraryUseCase = ManageLibraryUseCase(libraryRepository),
        resolveLibraryUseCase = ResolveLibraryUseCase(),
        searchConceptsUseCase = SearchConceptsUseCase(),
      )

    init {
      // The organization pages are only reachable once signed in.
      scope.launch { authRepository.signInWithGoogle() }
    }

    val uiState
      get() = viewModel.uiState.value

    val me
      get() = uiState.signedInUserEmail

    fun organization(id: String): Organization = uiState.organization(id)!!

    val kfs
      get() = organization(SampleOrganizationsData.KENYA_FOREST_SERVICE)
  }

  @Test
  fun requestToJoin_andCreateOrganization_recordTheSignedInUsersNameAndPicture() {
    val f = Fixture()
    val expected = CachedProfile(f.uiState.signedInUserName, "avatar:2", "")

    val listed = f.uiState.discoverableOrganizations.first { it.member(f.me) == null }
    f.viewModel.requestToJoin(listed.id)
    assertEquals(expected, f.organization(listed.id).member(f.me)?.profile)

    val created = f.viewModel.createOrganization("Mangrove Watch", "", false)
    assertEquals(expected, f.organization(created).member(f.me)?.profile)
  }

  @Test
  fun createOrganization_withATakenId_storesNothing_andNotices() {
    val f = Fixture(newOrganizationId = { SampleOrganizationsData.KENYA_FOREST_SERVICE })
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
  fun setMemberRole_andRemoveMember_inAMissingOrganization_showTheLastManagerNotices() {
    val f = Fixture()
    f.viewModel.setMemberRole("org-missing", f.me, OrganizationRole.MEMBER)
    assertEquals(organizationMessage(Res.string.org_notice_last_manager_role), f.uiState.notice)

    f.viewModel.removeMember("org-missing", f.me)
    assertEquals(organizationMessage(Res.string.org_notice_last_manager_leave), f.uiState.notice)
  }

  @Test
  fun removeMember_treatsTheSignedInUsersAddressInAnotherCaseAsLeaving() {
    val f = Fixture()
    val orgId = f.kfs.id
    val name = f.kfs.name
    f.viewModel.openOrganization(orgId)

    f.viewModel.removeMember(orgId, f.me.uppercase())

    assertNull(f.uiState.openOrganizationId)
    assertEquals(organizationMessage(Res.string.org_notice_left, name), f.uiState.notice)
  }

  @Test
  fun updateImagerySource_validatesTheUrlByTheSourcesType() {
    val f = Fixture()
    val orgId = f.kfs.id
    assertNull(f.viewModel.addImagerySource(orgId, "Canopy", type = ImagerySourceType.EARTH_ENGINE))
    val source = f.kfs.imagerySources.last()
    assertEquals(ImagerySourceType.EARTH_ENGINE, source.type)

    // An Earth Engine source has no URL, so a blank one is accepted.
    assertNull(f.viewModel.updateImagerySource(orgId, source.id, " Canopy 2 ", "", true))
    val edited = f.kfs.imagerySources.first { it.id == source.id }
    assertEquals("Canopy 2", edited.name)
    assertTrue(edited.allowOfflineDownload)
    assertEquals(
      OrganizationMessage.Text("Enter a name for the imagery source."),
      f.viewModel.updateImagerySource(orgId, source.id, " ", "", true),
    )

    // A source or organization that isn't there is validated as an XYZ tile source.
    val xyzError =
      OrganizationMessage.Text("Enter an http(s):// XYZ tile URL containing {z}, {x}, and {y}.")
    assertEquals(xyzError, f.viewModel.updateImagerySource(orgId, "missing", "Canopy", "", true))
    assertEquals(
      xyzError,
      f.viewModel.updateImagerySource("org-missing", source.id, "Canopy", "", true),
    )
    val sources = f.kfs.imagerySources
    assertNull(
      f.viewModel.updateImagerySource(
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
    val f = Fixture()
    f.viewModel.openOrganization(f.kfs.id)
    val packId = "org.${f.kfs.id}.gone"
    assertTrue(f.uiState.library.purposePacks.none { it.entry.id == packId })

    assertNull(
      f.viewModel.updatePurposePack(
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

    val stored = f.uiState.library.purposePacks.first { it.entry.id == packId }.entry
    assertEquals(f.kfs.id, stored.organizationId)
    assertEquals("Restoration", stored.title.text)
    assertEquals("Planting", stored.description.text)
    assertEquals("eco", stored.icon)
    assertEquals(LibraryStatus.STABLE, stored.status)
    assertEquals(listOf("tpl-1"), stored.formTemplateIds)
  }

  @Test
  fun createTemplate_withPurposePacks_listsTheTemplateInThosePacks() {
    val f = Fixture()
    f.viewModel.openOrganization(f.kfs.id)
    assertNull(f.viewModel.createPurposePack(f.kfs.id, "Audits"))
    val packId = "org.${f.kfs.id}.audits"

    assertNull(f.viewModel.createTemplate(f.kfs.id, "Tree audit", "", emptyList(), listOf(packId)))

    val template = f.uiState.library.formTemplates.first { it.entry.title.text == "Tree audit" }
    val pack = f.uiState.library.purposePacks.first { it.entry.id == packId }.entry
    assertEquals(listOf(template.entry.id), pack.formTemplateIds)
  }

  @Test
  fun libraryEdits_inAMissingOrganization_orByANonManager_areRefused() {
    val f = Fixture()
    assertEquals(
      organizationMessage(Res.string.org_error_not_found),
      f.viewModel.renameTemplate("org-missing", "eudr_plot_registration", "Mine", ""),
    )
    val mekong = SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE
    assertEquals(
      organizationMessage(Res.string.org_error_library_managers_only, f.organization(mekong).name),
      f.viewModel.renameTemplate(mekong, "eudr_plot_registration", "Mine", ""),
    )
  }

  @Test
  fun libraryActionsWithoutAResult_byANonManager_changeNothing_andShowNoNotice() {
    val f = Fixture()
    val mekong = SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE
    f.viewModel.openOrganization(mekong)
    val before = f.uiState.library
    assertFalse(before.canEdit)
    val template = assertNotNull(before.formTemplates.firstOrNull()).entry
    val pack = assertNotNull(before.purposePacks.firstOrNull()).entry

    f.viewModel.setTemplatePurposePacks(mekong, template.id, emptyList())
    f.viewModel.deleteTemplate(mekong, template.id)
    f.viewModel.deletePurposePack(mekong, pack.id)
    f.viewModel.setGlobalEntryHidden(mekong, template.id, true)

    assertEquals(before, f.uiState.library)
    assertNull(f.uiState.notice)
    assertFalse(f.uiState.isSaving)
  }
}
