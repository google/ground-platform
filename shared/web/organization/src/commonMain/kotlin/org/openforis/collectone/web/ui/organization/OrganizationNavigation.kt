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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_nav_cost_quotas
import org.openforis.collectone.web.resources.org_nav_global_library
import org.openforis.collectone.web.resources.org_nav_governance
import org.openforis.collectone.web.resources.org_platform_admins
import org.openforis.collectone.web.ui.common.NavItem
import org.openforis.collectone.web.ui.common.SectionLabel

/** Left panel listing the page's sections, styled like the survey editor's navigation. */
@Composable
internal fun OrganizationNavigation(
  organization: Organization,
  surveyCount: Int,
  library: OrganizationLibraryUiState,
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
      NavItem(
        label = stringResource(OrganizationTab.IMAGERY_SOURCES.label),
        icon = Icons.Outlined.Layers,
        selected = selected == OrganizationTab.IMAGERY_SOURCES,
        onClick = { onSelect(OrganizationTab.IMAGERY_SOURCES) },
        trailing = "${organization.imagerySources.size}",
      )
      if (organization.isSynthetic) {
        Spacer(Modifier.height(8.dp))
        SectionLabel(stringResource(Res.string.org_nav_global_library))
      }
      NavItem(
        label = stringResource(OrganizationTab.PURPOSES.label),
        icon = Icons.Outlined.Flag,
        selected = selected == OrganizationTab.PURPOSES,
        onClick = { onSelect(OrganizationTab.PURPOSES) },
        trailing = "${library.purposePacks.size}",
      )
      NavItem(
        label = stringResource(OrganizationTab.TEMPLATES.label),
        icon = Icons.Outlined.Description,
        selected = selected == OrganizationTab.TEMPLATES,
        onClick = { onSelect(OrganizationTab.TEMPLATES) },
        trailing = "${library.formTemplates.size}",
      )
      NavItem(
        label = stringResource(OrganizationTab.DICTIONARY.label),
        icon = Icons.Outlined.Book,
        selected = selected == OrganizationTab.DICTIONARY,
        onClick = { onSelect(OrganizationTab.DICTIONARY) },
        trailing = "${library.totalConceptCount}",
      )
      OrganizationGovernanceNavSection(
        isSynthetic = organization.isSynthetic,
        isManager = isManager,
        selected = selected,
        onSelect = onSelect,
      )
    }
  }
}

@Composable
private fun OrganizationGovernanceNavSection(
  isSynthetic: Boolean,
  isManager: Boolean,
  selected: OrganizationTab,
  onSelect: (OrganizationTab) -> Unit,
) {
  if (isSynthetic) {
    Spacer(Modifier.height(8.dp))
    SectionLabel(stringResource(Res.string.org_nav_cost_quotas))
    NavItem(
      label = stringResource(OrganizationTab.COST_CONTROLS.label),
      icon = Icons.Outlined.Tune,
      selected = selected == OrganizationTab.COST_CONTROLS,
      onClick = { onSelect(OrganizationTab.COST_CONTROLS) },
    )
    NavItem(
      label = stringResource(OrganizationTab.COST_TRACKING.label),
      icon = Icons.Outlined.Insights,
      selected = selected == OrganizationTab.COST_TRACKING,
      onClick = { onSelect(OrganizationTab.COST_TRACKING) },
    )
    NavItem(
      label = stringResource(OrganizationTab.MOBILE_APP.label),
      icon = Icons.Outlined.SystemUpdate,
      selected = selected == OrganizationTab.MOBILE_APP,
      onClick = { onSelect(OrganizationTab.MOBILE_APP) },
    )
    NavItem(
      label = stringResource(OrganizationTab.FEEDBACK.label),
      icon = Icons.Outlined.Feedback,
      selected = selected == OrganizationTab.FEEDBACK,
      onClick = { onSelect(OrganizationTab.FEEDBACK) },
    )
  } else if (isManager) {
    Spacer(Modifier.height(8.dp))
    SectionLabel(stringResource(Res.string.org_nav_governance))
    NavItem(
      label = stringResource(OrganizationTab.COST_CONTROLS.label),
      icon = Icons.Outlined.Tune,
      selected = selected == OrganizationTab.COST_CONTROLS,
      onClick = { onSelect(OrganizationTab.COST_CONTROLS) },
    )
  }
}

/** Whether [OrganizationNavigation] offers this section for [organization]. */
internal fun OrganizationTab.isShownFor(organization: Organization, isManager: Boolean): Boolean =
  when (this) {
    OrganizationTab.DETAILS,
    OrganizationTab.SURVEYS -> !organization.isSynthetic
    OrganizationTab.COST_CONTROLS -> organization.isSynthetic || isManager
    OrganizationTab.COST_TRACKING,
    OrganizationTab.MOBILE_APP,
    OrganizationTab.FEEDBACK -> organization.isSynthetic
    OrganizationTab.MEMBERS,
    OrganizationTab.IMAGERY_SOURCES,
    OrganizationTab.PURPOSES,
    OrganizationTab.DICTIONARY,
    OrganizationTab.TEMPLATES -> true
  }
