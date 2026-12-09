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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import kotlin.test.Test
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationMember
import org.openforis.collectone.app.domain.model.OrganizationRole
import org.openforis.collectone.app.domain.model.OrganizationType
import org.openforis.collectone.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.web.ui.organization.directory.OrganizationCardHeight
import org.openforis.collectone.web.ui.organization.directory.OrganizationSection

/** Layout invariants for organization cards in [OrganizationSection]. */
@OptIn(ExperimentalTestApi::class)
class OrganizationCardLayoutTest {
  private val manager =
    OrganizationMember(email = "ada@example.org", role = OrganizationRole.MANAGER)

  private val organizations =
    listOf(
      Organization(
        id = "org-1",
        name = "Kenya Forest Service",
        description =
          "National forest monitoring, agroforestry extension, and EUDR traceability programs " +
            "across Kenya's forests and landscapes.",
        members = listOf(manager),
      ),
      Organization(
        id = "org-2",
        name = "Mekong Delta Mangrove Alliance",
        description =
          "Coalition of provincial agencies and NGOs restoring intertidal mangrove belts in the " +
            "Mekong Delta.",
        members = listOf(manager),
      ),
      Organization(
        id = "org-3",
        name = "Short Org",
        description = "",
        members = listOf(manager),
      ),
      Organization(
        id = "org-4",
        name = "Template testers",
        description = "Sandbox organization preseeded with one survey for each global template.",
        isListed = true,
      ),
    )

  @Test
  fun organizationCards_haveUniformHeightAcrossRowsAndContentLengths() =
    runDesktopComposeUiTest(width = 1200, height = 600) {
      val uiState =
        OrganizationUiState(organizations = organizations, signedInUserEmail = manager.email)
      setContent {
        MaterialTheme {
          Box(Modifier.width(1040.dp).padding(16.dp)) {
            OrganizationSection(
              title = "Your organizations",
              emptyText = "None",
              organizations = organizations,
              uiState = uiState,
              actions = NoOpOrganizationActions,
              membershipActions = NoOpMembershipActions,
            )
          }
        }
      }
      waitForIdle()

      val bounds = organizations.map { org ->
        org.name to
          onNode(hasClickAction() and hasText(org.name, substring = true))
            .getUnclippedBoundsInRoot()
      }

      val referenceHeight = bounds.first().second.height
      assertTrue(
        referenceHeight >= OrganizationCardHeight,
        "Card height ($referenceHeight) should be at least $OrganizationCardHeight",
      )
      bounds.forEach { (name, cardBounds) ->
        assertTrue(
          (cardBounds.height - referenceHeight).value in -1f..1f,
          "Card '$name' height (${cardBounds.height}) should match reference ($referenceHeight)",
        )
      }

      // First three cards share row 1, so their tops and bottoms must match.
      val row1 = bounds.take(3)
      val row1Top = row1.first().second.top
      val row1Bottom = row1.first().second.bottom
      row1.forEach { (name, cardBounds) ->
        assertTrue(
          (cardBounds.top - row1Top).value in -1f..1f,
          "Card '$name' top (${cardBounds.top}) should match row 1 top ($row1Top)",
        )
        assertTrue(
          (cardBounds.bottom - row1Bottom).value in -1f..1f,
          "Card '$name' bottom (${cardBounds.bottom}) should match row 1 bottom ($row1Bottom)",
        )
      }
    }

  private object NoOpOrganizationActions : OrganizationActions {
    override fun openOrganization(organizationId: String) = Unit

    override fun openAdminPanel() = Unit

    override fun openOrganizations() = Unit

    override fun dismissNotice() = Unit

    override fun createOrganization(
      name: String,
      description: String,
      isListed: Boolean,
      organizationType: OrganizationType?,
      countryCode: String?,
    ): String = ""

    override fun updateOrganizationDetails(
      organizationId: String,
      name: String,
      description: String,
      websiteUrl: String,
      isListed: Boolean,
      organizationType: OrganizationType?,
      countryCode: String?,
      logoUrl: String?,
    ) = Unit

    override fun setExcludeFromPlatformAggregates(organizationId: String, exclude: Boolean) = Unit

    override fun updateOrganizationQuotaLimits(
      organizationId: String,
      limits: QuotaLimitsConfig,
    ) = Unit

    override fun deleteOrganization(organizationId: String) = Unit
  }

  private object NoOpMembershipActions : OrganizationMembershipActions {
    override fun inviteMember(
      organizationId: String,
      email: String,
      role: OrganizationRole,
    ) = null

    override fun resetInviteLink(organizationId: String, email: String) = Unit

    override fun requestToJoin(organizationId: String) = Unit

    override fun approveRequest(organizationId: String, email: String) = Unit

    override fun setMemberRole(
      organizationId: String,
      email: String,
      role: OrganizationRole,
    ) = Unit

    override fun removeMember(organizationId: String, email: String) = Unit
  }
}
