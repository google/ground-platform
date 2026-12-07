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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationType

class CreateOrganizationUseCaseTest {
  @Test
  fun newOrganization_getsANewRandomUuid_whateverTheName() {
    val useCase = CreateOrganizationUseCase(OrganizationRepositoryImpl(seededStore()))

    val first = useCase.newOrganization("Labs", "", true, emptyList())
    val second = useCase.newOrganization("Labs", "", true, listOf(first))

    val uuid = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
    assertTrue(uuid.matches(first.id), first.id)
    assertTrue(first.id != second.id)
  }

  @Test
  fun newOrganization_trimsFields_defaultsTheName_andLeavesLogoNull() {
    val useCase = CreateOrganizationUseCase(OrganizationRepositoryImpl(seededStore()))
    val existing = List(10) { Organization(id = "org-$it", name = "Org $it") }

    val org = useCase.newOrganization("  Mangrove Watch ", " Coastal ", false, existing)
    assertEquals("Mangrove Watch", org.name)
    assertEquals("Coastal", org.description)
    assertFalse(org.isListed)
    assertNull(org.logoUrl)
    assertTrue(org.members.isEmpty())

    val untitled = useCase.newOrganization("   ", "", true, existing + org)
    assertEquals(CreateOrganizationUseCase.DEFAULT_NAME, untitled.name)
    assertNull(untitled.logoUrl)
  }

  @Test
  fun invoke_storesTheOrganization_withTheCreatorAsItsFirstManager() {
    val repository = OrganizationRepositoryImpl(seededStore())
    val useCase = CreateOrganizationUseCase(repository)
    val existing = runNow { repository.getOrganizations() }
    val org = useCase.newOrganization("Mangrove Watch", "", true, existing)

    val stored = runNow { useCase(org, "maya@example.org", CachedProfile("Maya Lin")) }
    assertNotNull(stored)
    assertTrue(stored.isManager("maya@example.org"))
    assertEquals("Maya Lin", stored.member("maya@example.org")?.displayName)
    assertEquals(existing.size + 1, runNow { repository.getOrganizations() }.size)

    // The ID is now taken.
    assertNull(runNow { useCase(org, "maya@example.org", null) })
  }

  @Test
  fun newOrganization_keepsTheType_andNormalizesTheCountryCode() {
    val useCase = CreateOrganizationUseCase(OrganizationRepositoryImpl(seededStore()))

    val org =
      useCase.newOrganization("Co-op", "", true, emptyList(), OrganizationType.COOPERATIVE, " ke ")
    assertEquals(OrganizationType.COOPERATIVE, org.organizationType)
    assertEquals("KE", org.countryCode)

    val unspecified = useCase.newOrganization("Lab", "", true, emptyList(), null, "   ")
    assertNull(unspecified.organizationType)
    assertNull(unspecified.countryCode)
    // Both default to not specified.
    assertNull(useCase.newOrganization("Lab", "", true, emptyList()).countryCode)
  }

  @Test
  fun invoke_persistsTheTypeAndCountry() {
    val repository = OrganizationRepositoryImpl(seededStore())
    val useCase = CreateOrganizationUseCase(repository)
    val existing = runNow { repository.getOrganizations() }
    val org =
      useCase.newOrganization(
        "Andes Research",
        "",
        true,
        existing,
        OrganizationType.RESEARCH,
        countryCode = "pe",
      )

    val stored = assertNotNull(runNow { useCase(org, "maya@example.org", null) })
    assertEquals(OrganizationType.RESEARCH, stored.organizationType)
    assertEquals("PE", stored.countryCode)
    val reloaded = assertNotNull(runNow { repository.getOrganization(org.id) })
    assertEquals(OrganizationType.RESEARCH, reloaded.organizationType)
    assertEquals("PE", reloaded.countryCode)
    assertEquals("Peru", reloaded.country?.name)
  }

  @Test
  fun invoke_acceptsABlankCountry_asNotSpecified() {
    val repository = OrganizationRepositoryImpl(seededStore())
    val useCase = CreateOrganizationUseCase(repository)

    val stored =
      assertNotNull(
        runNow {
          useCase(Organization(id = "org-x", name = "X", countryCode = " "), "a@example.org", null)
        }
      )
    assertNull(stored.countryCode)
    assertNull(stored.organizationType)
  }

  @Test
  fun invoke_refusesAnUnknownCountryCode_andStoresNothing() {
    val repository = OrganizationRepositoryImpl(seededStore())
    val useCase = CreateOrganizationUseCase(repository)
    val before = runNow { repository.getOrganizations() }.size

    for (code in listOf("XX", "Kenya", "KEN", "UK")) {
      val org = Organization(id = "org-$code", name = code, countryCode = code)
      assertNull(runNow { useCase(org, "a@example.org", null) }, code)
    }
    assertEquals(before, runNow { repository.getOrganizations() }.size)
  }

  @Test
  fun countryCodeError_allowsBlankAndIsoCodes_andRejectsAnythingElse() {
    assertNull(CreateOrganizationUseCase.countryCodeError(null))
    assertNull(CreateOrganizationUseCase.countryCodeError(""))
    assertNull(CreateOrganizationUseCase.countryCodeError("  "))
    assertNull(CreateOrganizationUseCase.countryCodeError("KE"))
    assertNull(CreateOrganizationUseCase.countryCodeError(" vn "))
    assertEquals(
      CreateOrganizationUseCase.CountryCodeError.INVALID,
      CreateOrganizationUseCase.countryCodeError("ZZ"),
    )
    assertEquals(
      CreateOrganizationUseCase.CountryCodeError.INVALID,
      CreateOrganizationUseCase.countryCodeError("Kenya (KE)"),
    )
  }

  @Test
  fun create_saysWhatBecameOfTheOrganization() {
    val repository = OrganizationRepositoryImpl(seededStore())
    val useCase = CreateOrganizationUseCase(repository)
    val before = runNow { repository.getOrganizations() }.size
    val org = Organization(id = "org-new", name = "New", countryCode = " pe ")

    val created =
      assertIs<CreateOrganizationUseCase.Creation.Created>(
        runNow { useCase.create(org, "maya@example.org", CachedProfile("Maya Lin")) }
      )
    assertEquals("PE", created.organization.countryCode)
    assertTrue(created.organization.isManager("maya@example.org"))
    assertEquals(created.organization, runNow { repository.getOrganization("org-new") })

    // The ID is now taken.
    assertEquals(
      CreateOrganizationUseCase.Creation.NotStored,
      runNow { useCase.create(org, "maya@example.org", null) },
    )
    // An unknown country is reported as such, even when the ID is taken too.
    assertEquals(
      CreateOrganizationUseCase.Creation.InvalidCountry,
      runNow { useCase.create(org.copy(countryCode = "Kenya"), "maya@example.org", null) },
    )
    assertEquals(
      CreateOrganizationUseCase.Creation.InvalidCountry,
      runNow {
        useCase.create(
          Organization(id = "org-x", name = "X", countryCode = "XX"),
          "a@example.org",
          null,
        )
      },
    )
    assertEquals(before + 1, runNow { repository.getOrganizations() }.size)
  }
}
