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

import app.cash.turbine.test
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_error_imagery_invalid_xyz_url
import org.openforis.collectone.web.resources.org_error_imagery_name_required
import org.openforis.collectone.web.resources.org_error_not_found
import org.openforis.collectone.web.ui.text.organizationMessage

/** The organization page's Imagery tab. */
class OrganizationImageryViewModelTest {
  @Test
  fun imagerySources_areValidated_added_edited_toggled_andRemoved() = runTest {
    val f = OrganizationTestFixture()
    f.imageryViewModel.events.test {
      val orgId = f.kfs.id
      val url = "https://tile.opentopomap.org/{z}/{x}/{y}.png"
      assertEquals(
        organizationMessage(Res.string.org_error_imagery_name_required),
        f.imageryViewModel.addImagerySource(orgId, "  ", url),
      )
      assertEquals(
        organizationMessage(Res.string.org_error_imagery_invalid_xyz_url),
        f.imageryViewModel.addImagerySource(orgId, "Topo", "https://example.org/tiles"),
      )
      assertEquals(
        organizationMessage(Res.string.org_error_not_found),
        f.imageryViewModel.addImagerySource("org-missing", "Topo", url),
      )

      val before = f.kfs.imagerySources.size
      assertNull(
        f.imageryViewModel.addImagerySource(orgId, " Topo ", " $url ", allowOfflineDownload = true)
      )
      val added = f.kfs.imagerySources.last()
      assertEquals(before + 1, f.kfs.imagerySources.size)
      assertEquals("imagery-${f.kfs.id}-topo", added.id)
      assertEquals("Topo", added.name)
      assertEquals(url, added.urlTemplate)
      assertTrue(added.allowOfflineDownload)

      assertNotNull(f.imageryViewModel.updateImagerySource(orgId, added.id, "Topo", "nope", false))
      assertNull(f.imageryViewModel.updateImagerySource(orgId, added.id, "Topo 2", url, false))
      val edited = f.kfs.imagerySources.first { it.id == added.id }
      assertEquals("Topo 2", edited.name)
      assertFalse(edited.allowOfflineDownload)

      f.imageryViewModel.setImagerySourceOfflineAllowed(orgId, added.id, true)
      assertTrue(f.kfs.imagerySources.first { it.id == added.id }.allowOfflineDownload)

      f.imageryViewModel.removeImagerySource(orgId, added.id)
      assertTrue(f.kfs.imagerySources.none { it.id == added.id })
      val removed = assertIs<OrganizationEvent.ImagerySourceRemoved>(expectMostRecentItem())
      assertEquals(added.id, removed.sourceId)
    }
  }
}
