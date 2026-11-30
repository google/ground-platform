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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.v2.app.domain.model.Organization

/**
 * The library tabs list the library of the organization the organization page shows, which
 * [OrganizationViewModel] records in the open-organization repository.
 */
class OrganizationOpenOrganizationTest {
  private val kfs = SampleOrganizationsData.KENYA_FOREST_SERVICE

  @Test
  fun openingAnOrganization_recordsIt_andTheLibraryListsIt() {
    val f = OrganizationTestFixture()
    assertNull(f.openOrganizationRepository.openOrganizationId.value)
    assertEquals("", f.library.organizationId)

    f.viewModel.openOrganization(kfs)

    assertEquals(kfs, f.openOrganizationRepository.openOrganizationId.value)
    assertEquals(kfs, f.library.organizationId)
    assertFalse(f.library.isGlobalLibrary)
  }

  @Test
  fun openingTheAdminPanel_recordsAllUsers_andTheLibraryIsTheGlobalOne() {
    val f = OrganizationTestFixture()

    f.viewModel.openAdminPanel()

    assertEquals(Organization.ALL_USERS_ID, f.openOrganizationRepository.openOrganizationId.value)
    assertEquals(Organization.ALL_USERS_ID, f.library.organizationId)
    assertTrue(f.library.isGlobalLibrary)
  }

  @Test
  fun returningToTheDirectory_keepsTheOrganizationOpen_soTheLibraryStillListsIt() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(kfs)

    f.viewModel.openOrganizations()

    assertEquals(kfs, f.uiState.openOrganizationId)
    assertEquals(kfs, f.openOrganizationRepository.openOrganizationId.value)
    assertEquals(kfs, f.library.organizationId)
  }

  @Test
  fun deletingTheOpenOrganization_recordsNone_andTheLibraryIsEmpty() {
    val f = OrganizationTestFixture()
    val id = f.viewModel.createOrganization("Temp", "", true)
    assertEquals(id, f.openOrganizationRepository.openOrganizationId.value)
    assertEquals(id, f.library.organizationId)

    f.viewModel.deleteOrganization(id)

    assertNull(f.openOrganizationRepository.openOrganizationId.value)
    assertEquals(OrganizationLibraryUiState(), f.library)
  }

  @Test
  fun reset_recordsNone_andTheLibraryIsEmpty() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(kfs)

    f.viewModel.reset()

    assertNull(f.openOrganizationRepository.openOrganizationId.value)
    assertEquals("", f.library.organizationId)
  }

  @Test
  fun libraryReset_clearsTheDictionarySearch_andKeepsTheOpenOrganization() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(kfs)
    f.libraryViewModel.setDictionaryQuery("tree")
    assertEquals("tree", f.library.dictionaryQuery)

    f.libraryViewModel.reset()

    assertEquals("", f.library.dictionaryQuery)
    assertEquals(kfs, f.library.organizationId)
    assertEquals(kfs, f.uiState.openOrganizationId)
  }

  @Test
  fun libraryWrites_leaveNeitherViewModelSaving() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(kfs)

    assertNull(f.libraryViewModel.createPurposePack(kfs, title = "Canopy Monitoring"))

    assertTrue(f.library.purposePacks.any { it.entry.title.text == "Canopy Monitoring" })
    assertFalse(f.library.isSaving)
    assertFalse(f.uiState.isSaving)
  }

  @Test
  fun imageryWrites_leaveNoViewModelSaving() {
    val f = OrganizationTestFixture()

    assertNull(
      f.imageryViewModel.addImagerySource(
        kfs,
        "Topo",
        "https://tile.opentopomap.org/{z}/{x}/{y}.png",
      )
    )

    assertTrue(f.organization(kfs).imagerySources.any { it.name == "Topo" })
    assertFalse(f.imageryViewModel.uiState.value.isSaving)
    assertFalse(f.uiState.isSaving)
    assertFalse(f.library.isSaving)
  }
}
