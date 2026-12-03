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
package org.openforis.collectone.web.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationMember
import org.openforis.collectone.app.domain.model.OrganizationType

class OrganizationEditsTest {
  @Test
  fun toMemberProfile_keepsTheNameAndPicture_andDefaultsAMissingPicture() {
    assertEquals(
      CachedProfile("Maya Lin", "https://example.org/maya.png", ""),
      AuthProfile("Maya Lin", "maya@example.org", "KFS", "https://example.org/maya.png")
        .toMemberProfile(),
    )
    assertEquals(
      CachedProfile("Maya Lin", "avatar:2", ""),
      AuthProfile("Maya Lin", "maya@example.org", "KFS").toMemberProfile(),
    )
    assertEquals(CachedProfile("", "avatar:2", ""), AuthProfile("", "", "").toMemberProfile())
  }

  @Test
  fun withDetails_trimsText_normalizesTheCountry_andKeepsEverythingElse() {
    val members = listOf(OrganizationMember("maya@example.org"))
    val organization =
      Organization(
        id = "org-1",
        name = "Old",
        members = members,
        excludeFromPlatformAggregates = true,
      )

    val edited =
      organization.withDetails(
        name = "  Mangrove Watch ",
        description = " Coastal monitoring ",
        websiteUrl = " https://example.org ",
        isListed = false,
        organizationType = OrganizationType.RESEARCH,
        countryCode = " ke ",
        logoUrl = " https://example.org/logo.png ",
      )

    assertEquals(
      organization.copy(
        name = "Mangrove Watch",
        description = "Coastal monitoring",
        websiteUrl = "https://example.org",
        isListed = false,
        organizationType = OrganizationType.RESEARCH,
        countryCode = "KE",
        logoUrl = "https://example.org/logo.png",
      ),
      edited,
    )
  }

  @Test
  fun withDetails_clearsABlankCountryAndLogo() {
    val organization =
      Organization(
        id = "org-1",
        name = "Old",
        countryCode = "KE",
        logoUrl = "https://example.org/l.png",
      )

    val blank = organization.withDetails("Old", "", "", true, null, "  ", "  ")
    assertNull(blank.countryCode)
    assertNull(blank.logoUrl)
    assertNull(blank.organizationType)

    val absent = organization.withDetails("Old", "", "", true, null, null, null)
    assertNull(absent.countryCode)
    assertNull(absent.logoUrl)
  }

  @Test
  fun withDetails_neverGivesTheSyntheticOrganizationALogo() {
    val allUsers =
      Organization(id = Organization.ALL_USERS_ID, name = "All users", isSynthetic = true)

    val edited =
      allUsers.withDetails("Everyone", "", "", false, null, null, "https://example.org/l.png")

    assertEquals("Everyone", edited.name)
    assertNull(edited.logoUrl)
    assertFalse(edited.isListed)
  }
}
