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
package org.openforis.collectone.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.app.domain.model.QuotaTier

class UpdateOrganizationUseCaseTest {
  private val repository = OrganizationRepositoryImpl(seededStore())
  private val useCase = UpdateOrganizationUseCase(repository)
  private val kfs = SampleOrganizationsData.KENYA_FOREST_SERVICE
  private val me = SampleOrganizationsData.SIGNED_IN_EMAIL

  private fun stored(organizationId: String) =
    assertNotNull(runNow { repository.getOrganization(organizationId) })

  @Test
  fun invoke_storesTheTransformedOrganization_andReturnsNullForAMissingOne() {
    val updated =
      assertNotNull(runNow { useCase(kfs) { it.copy(websiteUrl = "https://kfs.example") } })
    assertEquals("https://kfs.example", updated.websiteUrl)
    assertEquals("https://kfs.example", stored(kfs).websiteUrl)

    assertNull(runNow { useCase("org-missing") { it.copy(websiteUrl = "https://kfs.example") } })
  }

  @Test
  fun detailsError_refusesOnlyACountryThatIsNotOnTheList() {
    assertNull(useCase.detailsError(null))
    assertNull(useCase.detailsError("  "))
    assertNull(useCase.detailsError(" ke "))
    assertEquals(
      CreateOrganizationUseCase.CountryCodeError.INVALID,
      useCase.detailsError("Kenya"),
    )
    assertEquals(
      CreateOrganizationUseCase.CountryCodeError.INVALID,
      useCase.detailsError("XX"),
    )
  }

  @Test
  fun canExcludeFromPlatformAggregates_isForManagers_andNeverForTheSyntheticOrganization() {
    assertTrue(useCase.canExcludeFromPlatformAggregates(stored(kfs), me))
    assertFalse(useCase.canExcludeFromPlatformAggregates(stored(kfs), "stranger@example.org"))
    val mekong = stored(SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE)
    assertTrue(mekong.isMember(me))
    assertFalse(useCase.canExcludeFromPlatformAggregates(mekong, me))
    val allUsers = stored(SampleOrganizationsData.ALL_USERS)
    assertTrue(allUsers.isManager(me))
    assertFalse(useCase.canExcludeFromPlatformAggregates(allUsers, me))
  }

  @Test
  fun setExcludeFromPlatformAggregates_storesTheFlag() {
    assertFalse(stored(kfs).excludeFromPlatformAggregates)
    assertNotNull(runNow { useCase.setExcludeFromPlatformAggregates(kfs, true) })
    assertTrue(stored(kfs).excludeFromPlatformAggregates)
    assertNotNull(runNow { useCase.setExcludeFromPlatformAggregates(kfs, false) })
    assertFalse(stored(kfs).excludeFromPlatformAggregates)
    assertNull(runNow { useCase.setExcludeFromPlatformAggregates("org-missing", true) })
  }

  @Test
  fun setQuotaLimits_replacesTheLimits() {
    val limits = QuotaLimitsConfig(tier = QuotaTier.SPONSORED, maxSurveysPerOwner = 15)
    val before = stored(kfs)

    assertNotNull(runNow { useCase.setQuotaLimits(kfs, limits) })

    assertEquals(before.copy(quotaLimits = limits), stored(kfs))
    assertNull(runNow { useCase.setQuotaLimits("org-missing", limits) })
  }
}
