/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.ui.impact

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_impact_all_of_collect_one
import org.openforis.collectone.v2.web.resources.wizard_impact_choose_organizations
import org.openforis.collectone.v2.web.resources.wizard_impact_member
import org.openforis.collectone.v2.web.resources.wizard_impact_no_followed_organizations
import org.openforis.collectone.v2.web.resources.wizard_impact_organization_page
import org.openforis.collectone.v2.web.resources.wizard_impact_organization_published_subtitle
import org.openforis.collectone.v2.web.resources.wizard_impact_organization_subtitle
import org.openforis.collectone.v2.web.resources.wizard_impact_organizations_you_follow
import org.openforis.collectone.v2.web.resources.wizard_impact_overview
import org.openforis.collectone.v2.web.resources.wizard_impact_unfollow
import org.openforis.collectone.v2.web.ui.common.NavItem
import org.openforis.collectone.v2.web.ui.common.SidePanelSeparator
import org.openforis.collectone.v2.web.ui.common.SidePanelSeparatorWidth
import org.openforis.collectone.v2.web.ui.impact.dashboard.ChooseOrganizationsDialog
import org.openforis.collectone.v2.web.ui.impact.dashboard.ImpactOverviewPane
import org.openforis.collectone.v2.web.ui.impact.dashboard.PlatformNotice
import org.openforis.collectone.v2.web.ui.impact.dashboard.PublishedNotice

/**
 * The Impact page (`#impact`): published impact numbers of the organizations the signed-in user
 * chose to follow, and of all of Collect One.
 *
 * Every organization publishes anonymous totals from its surveys to everyone signed in; its
 * submissions, map features, and answers are never shown. Members of an organization also see its
 * full numbers, and can switch to the published view to check what everyone else sees.
 *
 * The page has a resizable left panel with the overview, all of Collect One, and the organizations
 * on the user's dashboard, and the selected view in the content pane.
 *
 * @param header the page header; it receives the click handler of its "Choose organizations"
 *   button.
 * @param onFocus shows a view (its route also updates the URL hash).
 * @param onOpenOrganization opens an organization's page (offered to its members).
 */
@Composable
fun ImpactDashboardPage(
  uiState: ImpactUiState,
  actions: ImpactActions,
  sidePanelWidthDp: Float,
  onSidePanelWidthChange: (Float) -> Unit,
  header: @Composable (onChooseOrganizations: () -> Unit) -> Unit,
  onFocus: (ImpactDashboardFocus) -> Unit = actions::focusDashboard,
  onOpenOrganization: (organizationId: String) -> Unit = {},
) {
  val dashboard = uiState.dashboard
  var isChoosing by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxSize()) {
    header { isChoosing = true }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
      ImpactNavigation(
        uiState = uiState,
        onFocus = onFocus,
        onChooseOrganizations = { isChoosing = true },
        modifier = Modifier.width(sidePanelWidthDp.dp).fillMaxHeight(),
      )
      SidePanelSeparator(
        widthDp = sidePanelWidthDp,
        onWidthChange = onSidePanelWidthChange,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.width(SidePanelSeparatorWidth).fillMaxHeight(),
      )
      Surface(
        modifier = Modifier.weight(1f).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
      ) {
        when (val focus = dashboard.focus) {
          ImpactDashboardFocus.Overview ->
            ImpactOverviewPane(
              uiState = uiState,
              onFocus = onFocus,
              onRemove = actions::removeFromDashboard,
              onChooseOrganizations = { isChoosing = true },
            )
          ImpactDashboardFocus.Platform ->
            GlobalImpactPane(
              summary = uiState.global,
              isLoading = uiState.isLoading,
              onDownload = actions::downloadGlobalSummary,
              banner = { PlatformNotice(isFullView = uiState.global?.isPublished == false) },
            )
          is ImpactDashboardFocus.OrganizationFocus -> {
            val entry = dashboard.organization(focus.organizationId)
            if (entry != null) {
              OrganizationDashboardPane(
                entry = entry,
                uiState = uiState,
                actions = actions,
                onOpenOrganization = onOpenOrganization,
                onRemove = {
                  actions.removeFromDashboard(entry.id)
                  onFocus(ImpactDashboardFocus.Overview)
                },
              )
            }
          }
        }
      }
    }
  }

  if (isChoosing) {
    ChooseOrganizationsDialog(
      available = dashboard.available,
      selectedIds = dashboard.selectedIds,
      onSave = { ids ->
        isChoosing = false
        actions.setDashboardOrganizations(ids)
      },
      onDismiss = { isChoosing = false },
    )
  }
}

/** Left panel: overview, all of Collect One, and the organizations on the user's dashboard. */
@Composable
private fun ImpactNavigation(
  uiState: ImpactUiState,
  onFocus: (ImpactDashboardFocus) -> Unit,
  onChooseOrganizations: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val dashboard = uiState.dashboard
  Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainerLow) {
    Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      NavItem(
        label = stringResource(Res.string.wizard_impact_overview),
        icon = Icons.Outlined.Dashboard,
        selected = dashboard.focus == ImpactDashboardFocus.Overview,
        onClick = { onFocus(ImpactDashboardFocus.Overview) },
      )
      NavItem(
        label = stringResource(Res.string.wizard_impact_all_of_collect_one),
        icon = Icons.Outlined.Public,
        selected = dashboard.focus == ImpactDashboardFocus.Platform,
        onClick = { onFocus(ImpactDashboardFocus.Platform) },
      )
      Spacer(Modifier.height(12.dp))
      Text(
        stringResource(Res.string.wizard_impact_organizations_you_follow),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
      )
      dashboard.selected.forEach { entry ->
        NavItem(
          label = entry.organization.name,
          icon = if (entry.isMember) Icons.Outlined.Groups else Icons.Outlined.Insights,
          selected =
            dashboard.focus == ImpactDashboardFocus.OrganizationFocus(entry.organization.id),
          onClick = { onFocus(ImpactDashboardFocus.OrganizationFocus(entry.organization.id)) },
          trailing = if (entry.isMember) stringResource(Res.string.wizard_impact_member) else null,
        )
      }
      if (dashboard.selected.isEmpty() && !uiState.isLoading) {
        Text(
          stringResource(Res.string.wizard_impact_no_followed_organizations),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
      }
      TextButton(onClick = onChooseOrganizations, modifier = Modifier.padding(start = 4.dp)) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.wizard_impact_choose_organizations))
      }
    }
  }
}

/** One organization's numbers: the full view for members, the published view for everyone else. */
@Composable
private fun OrganizationDashboardPane(
  entry: ImpactDashboardOrganization,
  uiState: ImpactUiState,
  actions: ImpactActions,
  onOpenOrganization: (String) -> Unit,
  onRemove: () -> Unit,
) {
  val id = entry.organization.id
  val name = entry.organization.name
  val isFullView = entry.isMember && !uiState.dashboard.isPreviewingPublished
  OrganizationImpactPane(
    state = if (isFullView) uiState.organizations[id] else entry.published,
    isLoading = uiState.isLoading,
    onSurveyFilterChange = { actions.setOrganizationSurveyFilter(id, it) },
    onCountryFilterChange = { actions.setOrganizationCountryFilter(id, it) },
    onDownload = {
      if (isFullView) actions.downloadOrganizationSummary(id)
      else actions.downloadPublishedOrganizationSummary(id)
    },
    title = name,
    subtitle =
      if (isFullView) {
        stringResource(Res.string.wizard_impact_organization_subtitle)
      } else {
        stringResource(Res.string.wizard_impact_organization_published_subtitle, name)
      },
    banner = {
      PublishedNotice(
        entry = entry,
        isFullView = isFullView,
        isPreviewing = uiState.dashboard.isPreviewingPublished,
        onPreviewChange = actions::setPreviewingPublished,
      )
    },
    headerActions = {
      if (entry.isMember) {
        TextButton(onClick = { onOpenOrganization(id) }) {
          Text(stringResource(Res.string.wizard_impact_organization_page))
        }
      }
      TextButton(onClick = onRemove) { Text(stringResource(Res.string.wizard_impact_unfollow)) }
    },
  )
}
