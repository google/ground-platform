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
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.domain.model.ImagerySourceType
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.proto.earthengine.Expression
import org.openforis.collectone.proto.earthengine.ValueNode

class ManageImagerySourcesUseCaseTest {
  private val url = "https://tile.opentopomap.org/{z}/{x}/{y}.png"

  @Test
  fun validationError_requiresANameAndAnXyzTemplate() {
    val useCase = ManageImagerySourcesUseCase(OrganizationRepositoryImpl(seededStore()))
    assertEquals(
      ManageImagerySourcesUseCase.ValidationError.NAME_REQUIRED,
      useCase.validationError("  ", url, ImagerySourceType.XYZ_TILES),
    )
    assertEquals(
      ManageImagerySourcesUseCase.ValidationError.INVALID_XYZ_URL,
      useCase.validationError("Topo", "https://example.org/{z}/{x}", ImagerySourceType.XYZ_TILES),
    )
    assertNull(useCase.validationError("Topo", " $url ", ImagerySourceType.XYZ_TILES))
    assertNull(useCase.validationError("EE Layer", "", ImagerySourceType.EARTH_ENGINE))
  }

  @Test
  fun uniqueSourceId_combinesOrganizationAndName_andAddsANumericSuffixWhenTaken() {
    val org = Organization(id = "org-kfs", name = "KFS")
    assertEquals(
      "imagery-kfs-usgs-topo",
      ManageImagerySourcesUseCase.uniqueSourceId(org, "USGS Topo!", emptySet()),
    )
    assertEquals(
      "imagery-kfs-source",
      ManageImagerySourcesUseCase.uniqueSourceId(org, "###", emptySet()),
    )
    assertEquals(
      "imagery-kfs-topo-2",
      ManageImagerySourcesUseCase.uniqueSourceId(org, "Topo", setOf("imagery-kfs-topo")),
    )
  }

  @Test
  fun newSource_trimsFields_andAvoidsIdsTakenByAnyOrganization() {
    val useCase = ManageImagerySourcesUseCase(OrganizationRepositoryImpl(seededStore()))
    val kfs = Organization(id = "org-kfs", name = "KFS")
    val other =
      Organization(
        id = "org-other",
        name = "Other",
        imagerySources = listOf(ImagerySource("imagery-kfs-topo", "Taken", url)),
      )
    val source =
      useCase.newSource(
        kfs,
        listOf(kfs, other),
        " Topo ",
        " $url ",
        ImagerySourceType.XYZ_TILES,
        true,
      )
    assertEquals("imagery-kfs-topo-2", source.id)
    assertEquals("Topo", source.name)
    assertEquals(url, source.urlTemplate)
    assertTrue(source.allowOfflineDownload)
  }

  @Test
  fun add_update_setOfflineAllowed_andRemove_writeThroughTheRepository() {
    val repository = OrganizationRepositoryImpl(seededStore())
    val useCase = ManageImagerySourcesUseCase(repository)
    val orgId = SampleOrganizationsData.KENYA_FOREST_SERVICE
    val source = ImagerySource("imagery-kfs-topo", "Topo", url, allowOfflineDownload = false)

    val added = assertNotNull(runNow { useCase.add(orgId, source) })
    assertEquals(source, added.imagerySources.last())

    val updated =
      assertNotNull(runNow { useCase.update(orgId, source.id, " Topo 2 ", " $url ", true) })
    val edited = updated.imagerySources.first { it.id == source.id }
    assertEquals("Topo 2", edited.name)
    assertEquals(url, edited.urlTemplate)
    assertTrue(edited.allowOfflineDownload)

    val toggled = assertNotNull(runNow { useCase.setOfflineAllowed(orgId, source.id, false) })
    assertFalse(toggled.imagerySources.first { it.id == source.id }.allowOfflineDownload)

    val removed = assertNotNull(runNow { useCase.remove(orgId, source.id) })
    assertTrue(removed.imagerySources.none { it.id == source.id })
    assertEquals(added.imagerySources.size - 1, removed.imagerySources.size)
  }

  @Test
  fun newSource_createsEarthEngineSourceWithExpression() {
    val useCase = ManageImagerySourcesUseCase(OrganizationRepositoryImpl(seededStore()))
    val org = Organization(id = "org-test", name = "Test Org")
    val expr =
      Expression(
        values = mapOf("node" to ValueNode(constant_value = "val")),
        result = "node",
      )
    val source =
      useCase.newSource(
        organization = org,
        allOrganizations = listOf(org),
        name = "EE Forest Map",
        type = ImagerySourceType.EARTH_ENGINE,
        allowOfflineDownload = false,
        expression = expr,
      )
    assertEquals("imagery-test-ee-forest-map", source.id)
    assertEquals("EE Forest Map", source.name)
    assertEquals(ImagerySourceType.EARTH_ENGINE, source.type)
    assertEquals(expr, source.expression)
    assertEquals("", source.urlTemplate)
    assertFalse(source.allowOfflineDownload)
  }

  @Test
  fun updateError_checksTheUrlForTheSourcesOwnType() {
    val useCase = ManageImagerySourcesUseCase(OrganizationRepositoryImpl(seededStore()))
    val organization =
      Organization(
        id = "org-1",
        name = "Mangrove Watch",
        imagerySources =
          listOf(
            ImagerySource(
              id = "xyz",
              name = "Topo",
              urlTemplate = "https://tiles.example.org/{z}/{x}/{y}.png",
            ),
            ImagerySource(id = "ee", name = "Canopy", type = ImagerySourceType.EARTH_ENGINE),
          ),
      )
    val xyzError = ManageImagerySourcesUseCase.ValidationError.INVALID_XYZ_URL
    val url = " https://tiles.example.org/{z}/{x}/{y}.png "

    assertNull(useCase.updateError(organization, "xyz", "Topo 2", url))
    assertEquals(xyzError, useCase.updateError(organization, "xyz", "Topo 2", ""))
    // An Earth Engine source has no URL: only its name is checked.
    assertNull(useCase.updateError(organization, "ee", "Canopy 2", ""))
    assertEquals(
      ManageImagerySourcesUseCase.ValidationError.NAME_REQUIRED,
      useCase.updateError(organization, "ee", "  ", ""),
    )
    // A source or organization that isn't there is checked as an XYZ tile source.
    assertEquals(xyzError, useCase.updateError(organization, "missing", "Topo", ""))
    assertNull(useCase.updateError(organization, "missing", "Topo", url))
    assertEquals(xyzError, useCase.updateError(null, "ee", "Canopy", ""))
    assertNull(useCase.updateError(null, "xyz", "Topo", url))
  }
}
