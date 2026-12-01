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
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.data.datasource.local.store.runNow
import org.openforis.collectone.v2.app.data.datasource.local.store.seededStore
import org.openforis.collectone.v2.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.v2.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase

class ListOrganizationLibraryUseCaseTest {
  private val useCase =
    ListOrganizationLibraryUseCase(ResolveLibraryUseCase(), SearchConceptsUseCase())
  private val kfsId = SampleOrganizationsData.KENYA_FOREST_SERVICE
  private val kfs = Organization(id = kfsId, name = "Kenya Forest Service")
  private val allUsers = Organization(Organization.ALL_USERS_ID, "All users", isSynthetic = true)

  private val libraries: Map<String, OrganizationLibrary> = runNow {
    val repository = LibraryRepositoryImpl(seededStore())
    listOf(kfsId, Organization.ALL_USERS_ID).associateWith { repository.getLibrary(it) }
  }
  private val own = libraries.getValue(kfsId)
  private val global = libraries.getValue(Organization.ALL_USERS_ID)

  @Test
  fun anOrganizationsCatalog_listsItsOwnEntriesFirst_thenTheGlobalOnes() {
    val catalog = useCase(kfs, libraries, canEdit = true, conceptQuery = "")

    assertEquals(kfsId, catalog.organizationId)
    assertFalse(catalog.isGlobalLibrary)
    assertTrue(catalog.canEdit)
    assertTrue(own.formTemplates.isNotEmpty() && global.formTemplates.isNotEmpty())
    assertEquals(
      own.formTemplates + global.formTemplates,
      catalog.formTemplates.map { it.entry },
    )
    assertEquals(own.purposePacks + global.purposePacks, catalog.purposePacks.map { it.entry })
    assertEquals(
      listOf(false, true),
      catalog.formTemplates.map { it.isGlobal }.distinct(),
    )
    val resolved = ResolveLibraryUseCase()(global = global, organization = own)
    assertEquals(resolved, catalog.resolvedLibrary)
    assertEquals(resolved.concepts.size, catalog.totalConceptCount)
    assertEquals(resolved.concepts.toSet(), catalog.concepts.map { it.entry }.toSet())
    assertTrue(catalog.concepts.any { it.isGlobal } && catalog.concepts.any { !it.isGlobal })
  }

  @Test
  fun aManager_editsTheOrganizationsOwnEntries_andCanOnlyHideGlobalTemplatesAndPacks() {
    val catalog = useCase(kfs, libraries, canEdit = true, conceptQuery = "")

    for (entry in catalog.formTemplates + catalog.purposePacks) {
      assertEquals(!entry.isGlobal, entry.canEdit)
      assertEquals(entry.isGlobal, entry.canHide)
      assertFalse(entry.isHidden)
    }
    for (concept in catalog.concepts) {
      assertEquals(!concept.isGlobal, concept.canEdit)
      assertFalse(concept.canHide)
      assertFalse(concept.isHidden)
    }
  }

  @Test
  fun someoneWhoCannotEdit_canNeitherEditNorHideAnything() {
    val catalog = useCase(kfs, libraries, canEdit = false, conceptQuery = "")

    assertFalse(catalog.canEdit)
    assertTrue(catalog.formTemplates.isNotEmpty() && catalog.concepts.isNotEmpty())
    assertTrue(catalog.formTemplates.none { it.canEdit || it.canHide })
    assertTrue(catalog.purposePacks.none { it.canEdit || it.canHide })
    assertTrue(catalog.concepts.none { it.canEdit || it.canHide })
  }

  @Test
  fun hiddenGlobalEntries_stayListed_markedAsHidden_whoeverLooks() {
    val template = global.formTemplates.first().id
    val pack = global.purposePacks.first().id
    val concept = global.concepts.first().id
    val hiding =
      libraries +
        (kfsId to
          own.copy(
            settings = own.settings.copy(hiddenGlobalEntryIds = setOf(template, pack, concept))
          ))

    for (canEdit in listOf(true, false)) {
      val catalog = useCase(kfs, hiding, canEdit, conceptQuery = "")
      assertEquals(
        listOf(template),
        catalog.formTemplates.filter { it.isHidden }.map { it.entry.id },
      )
      assertEquals(listOf(pack), catalog.purposePacks.filter { it.isHidden }.map { it.entry.id })
      assertEquals(
        own.formTemplates.size + global.formTemplates.size,
        catalog.formTemplates.size,
      )
      // The row of a global concept is marked too, though concepts can't be hidden or shown.
      assertEquals(listOf(concept), catalog.concepts.filter { it.isHidden }.map { it.entry.id })
      assertTrue(catalog.concepts.none { it.canHide })
    }
  }

  @Test
  fun theAllUsersCatalog_isTheGlobalLibrary_editableAndWithNothingToHide() {
    val hiding =
      libraries +
        (Organization.ALL_USERS_ID to
          global.copy(
            settings =
              global.settings.copy(hiddenGlobalEntryIds = setOf(global.formTemplates.first().id))
          ))

    val catalog = useCase(allUsers, hiding, canEdit = true, conceptQuery = "")

    assertTrue(catalog.isGlobalLibrary)
    assertEquals(global.formTemplates, catalog.formTemplates.map { it.entry })
    assertEquals(global.purposePacks, catalog.purposePacks.map { it.entry })
    for (entry in catalog.formTemplates + catalog.purposePacks + catalog.concepts) {
      assertTrue(entry.isGlobal && entry.canEdit)
      assertFalse(entry.canHide || entry.isHidden)
    }
    assertEquals(
      ResolveLibraryUseCase()(
        global = hiding.getValue(Organization.ALL_USERS_ID),
        organization = null,
      ),
      catalog.resolvedLibrary,
    )

    val readOnly = useCase(allUsers, libraries, canEdit = false, conceptQuery = "")
    assertTrue(readOnly.formTemplates.none { it.canEdit || it.canHide })
  }

  @Test
  fun theConceptQuery_filtersTheListedConcepts_butNotTheirCountOrTheResolvedLibrary() {
    val all = useCase(kfs, libraries, canEdit = true, conceptQuery = "")

    val none = useCase(kfs, libraries, canEdit = true, conceptQuery = "zzzz-no-match")
    assertTrue(none.concepts.isEmpty())
    assertEquals(all.totalConceptCount, none.totalConceptCount)
    assertEquals(all.resolvedLibrary, none.resolvedLibrary)
    assertEquals(all.formTemplates, none.formTemplates)

    val label = own.concepts.first().label.text
    val some = useCase(kfs, libraries, canEdit = true, conceptQuery = label)
    assertEquals(own.concepts.first(), some.concepts.first().entry)
    assertTrue(some.concepts.size < all.concepts.size)
  }

  @Test
  fun librariesThatAreNotStored_countAsEmpty() {
    val catalog = useCase(kfs, emptyMap(), canEdit = true, conceptQuery = "")

    assertEquals(kfsId, catalog.organizationId)
    assertTrue(catalog.concepts.isEmpty())
    assertTrue(catalog.formTemplates.isEmpty())
    assertTrue(catalog.purposePacks.isEmpty())
    assertEquals(0, catalog.totalConceptCount)

    val globalOnly = useCase(kfs, libraries - kfsId, canEdit = true, conceptQuery = "")
    assertEquals(global.formTemplates, globalOnly.formTemplates.map { it.entry })
    assertTrue(globalOnly.formTemplates.all { it.isGlobal && it.canHide && !it.canEdit })
  }
}
