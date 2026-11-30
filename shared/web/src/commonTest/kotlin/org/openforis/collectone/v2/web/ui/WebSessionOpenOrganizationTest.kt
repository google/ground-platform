/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.openforis.collectone.v2.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.v2.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.v2.web.domain.repository.OpenOrganizationRepository

/**
 * Which organization is open belongs to one console session: its organization pages and library
 * tabs share it through the session graph's [OpenOrganizationRepository], and other sessions don't
 * see it.
 */
class WebSessionOpenOrganizationTest {
  private val kfs = SampleOrganizationsData.KENYA_FOREST_SERVICE

  private fun session(): WebAppState =
    WebAppState(dataHolder = sampleDataHolder()).apply {
      viewModels.onboarding.signInWithGoogle(ignoreOffline = true)
      viewModels.onboarding.acceptTermsOfService()
    }

  private val WebAppState.openOrganizationRepository: OpenOrganizationRepository
    get() = dataHolder.koin.get()

  @Test
  fun aSessionsLibrary_followsTheOrganizationItsPageOpens() {
    val state = session()
    assertSame(state.openOrganizationRepository, state.openOrganizationRepository)

    state.organization.openOrganization(kfs)

    assertEquals(kfs, state.openOrganizationRepository.openOrganizationId.value)
    assertEquals(kfs, state.organizationLibrary.uiState.value.organizationId)
  }

  @Test
  fun twoSessions_doNotShareTheOpenOrganization() {
    val first = session()
    val second = session()
    assertNotSame(first.openOrganizationRepository, second.openOrganizationRepository)
    // Both sessions' pages and library tabs exist before either opens an organization.
    second.organization
    second.organizationLibrary

    first.organization.openOrganization(kfs)

    assertEquals(kfs, first.organizationLibrary.uiState.value.organizationId)
    assertNull(second.openOrganizationRepository.openOrganizationId.value)
    assertNull(second.organization.uiState.value.openOrganizationId)
    assertEquals("", second.organizationLibrary.uiState.value.organizationId)
  }
}
