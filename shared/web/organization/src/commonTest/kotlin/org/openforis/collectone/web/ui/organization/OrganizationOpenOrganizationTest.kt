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
import kotlin.test.assertNull
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.Organization

/**
 * [OrganizationViewModel] records the currently open organization in [OpenOrganizationRepository].
 */
class OrganizationOpenOrganizationTest {
  private val kfs = SampleOrganizationsData.KENYA_FOREST_SERVICE

  @Test
  fun openingAnOrganization_recordsIt() {
    val f = OrganizationTestFixture()
    assertNull(f.openOrganizationRepository.openOrganizationId.value)

    f.viewModel.openOrganization(kfs)

    assertEquals(kfs, f.openOrganizationRepository.openOrganizationId.value)
  }

  @Test
  fun openingTheAdminPanel_recordsAllUsers() {
    val f = OrganizationTestFixture()

    f.viewModel.openAdminPanel()

    assertEquals(Organization.ALL_USERS_ID, f.openOrganizationRepository.openOrganizationId.value)
  }

  @Test
  fun returningToTheDirectory_keepsTheOrganizationOpen() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(kfs)

    f.viewModel.openOrganizations()

    assertEquals(kfs, f.uiState.openOrganizationId)
    assertEquals(kfs, f.openOrganizationRepository.openOrganizationId.value)
  }

  @Test
  fun deletingTheOpenOrganization_recordsNone() {
    val f = OrganizationTestFixture()
    val id = f.viewModel.createOrganization("Temp", "", true)
    assertEquals(id, f.openOrganizationRepository.openOrganizationId.value)

    f.viewModel.deleteOrganization(id)

    assertNull(f.openOrganizationRepository.openOrganizationId.value)
  }

  @Test
  fun reset_recordsNone() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(kfs)

    f.viewModel.reset()

    assertNull(f.openOrganizationRepository.openOrganizationId.value)
  }
}
