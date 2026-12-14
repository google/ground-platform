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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_platform_admins
import org.openforis.collectone.web.ui.common.NavItem

/** Left panel listing the page's sections, styled like the survey editor's navigation. */
@Composable
internal fun OrganizationNavigation(
  organization: Organization,
  surveyCount: Int,
  isManager: Boolean,
  selected: OrganizationTab,
  onSelect: (OrganizationTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val memberCount =
    organization.activeMembers.size + (if (isManager) organization.pendingRequests.size else 0)
  Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
    Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      if (!organization.isSynthetic) {
        NavItem(
          label = stringResource(OrganizationTab.DETAILS.label),
          icon = Icons.Outlined.Info,
          selected = selected == OrganizationTab.DETAILS,
          onClick = { onSelect(OrganizationTab.DETAILS) },
        )
        NavItem(
          label = stringResource(OrganizationTab.SURVEYS.label),
          icon = Icons.Outlined.Map,
          selected = selected == OrganizationTab.SURVEYS,
          onClick = { onSelect(OrganizationTab.SURVEYS) },
          trailing = "$surveyCount",
        )
      }
      NavItem(
        label =
          if (organization.isSynthetic) stringResource(Res.string.org_platform_admins)
          else stringResource(OrganizationTab.MEMBERS.label),
        icon =
          if (organization.isSynthetic) Icons.Outlined.AdminPanelSettings else Icons.Outlined.Group,
        selected = selected == OrganizationTab.MEMBERS,
        onClick = { onSelect(OrganizationTab.MEMBERS) },
        trailing = "$memberCount",
      )
      if (organization.isSynthetic) {
        NavItem(
          label = stringResource(OrganizationTab.MOBILE_APP.label),
          icon = Icons.Outlined.SystemUpdate,
          selected = selected == OrganizationTab.MOBILE_APP,
          onClick = { onSelect(OrganizationTab.MOBILE_APP) },
        )
      }
    }
  }
}

/** Whether [OrganizationNavigation] offers this section for [organization]. */
internal fun OrganizationTab.isShownFor(organization: Organization): Boolean =
  when (this) {
    OrganizationTab.DETAILS,
    OrganizationTab.SURVEYS -> !organization.isSynthetic
    OrganizationTab.MOBILE_APP -> organization.isSynthetic
    OrganizationTab.MEMBERS -> true
  }
