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
package org.openforis.collectone.v2.web.ui.impact.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.web.domain.model.ImpactFormat
import org.openforis.collectone.v2.web.domain.model.ImpactSummary
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_impact_adding_up
import org.openforis.collectone.v2.web.resources.wizard_impact_all_of_collect_one
import org.openforis.collectone.v2.web.resources.wizard_impact_all_of_collect_one_supporting
import org.openforis.collectone.v2.web.resources.wizard_impact_dashboard_subtitle
import org.openforis.collectone.v2.web.resources.wizard_impact_dashboard_title
import org.openforis.collectone.v2.web.resources.wizard_impact_follow_more_organizations
import org.openforis.collectone.v2.web.resources.wizard_impact_map_features_label
import org.openforis.collectone.v2.web.resources.wizard_impact_member
import org.openforis.collectone.v2.web.resources.wizard_impact_no_numbers_yet
import org.openforis.collectone.v2.web.resources.wizard_impact_not_enough_data_short
import org.openforis.collectone.v2.web.resources.wizard_impact_organization
import org.openforis.collectone.v2.web.resources.wizard_impact_stop_following
import org.openforis.collectone.v2.web.resources.wizard_impact_unique_hectares
import org.openforis.collectone.v2.web.resources.wizard_impact_you_manage
import org.openforis.collectone.v2.web.ui.common.people.OrganizationAvatar
import org.openforis.collectone.v2.web.ui.impact.ImpactDashboardFocus
import org.openforis.collectone.v2.web.ui.impact.ImpactDashboardOrganization
import org.openforis.collectone.v2.web.ui.impact.ImpactUiState
import org.openforis.collectone.v2.web.ui.text.impactMeasurementText

/** Headline published numbers of all of Collect One and of every organization the user follows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImpactOverviewPane(
  uiState: ImpactUiState,
  onFocus: (ImpactDashboardFocus) -> Unit,
  onRemove: (organizationId: String) -> Unit,
  onChooseOrganizations: () -> Unit,
) {
  val dashboard = uiState.dashboard
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
    verticalArrangement = Arrangement.spacedBy(24.dp),
  ) {
    Column(modifier = Modifier.widthIn(max = OverviewMaxWidth)) {
      Text(
        stringResource(Res.string.wizard_impact_dashboard_title),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
      )
      Text(
        stringResource(Res.string.wizard_impact_dashboard_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Box(modifier = Modifier.widthIn(max = OverviewMaxWidth)) { PublishingExplainer() }
    FlowRow(
      modifier = Modifier.widthIn(max = OverviewMaxWidth),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OverviewCard(
        title = stringResource(Res.string.wizard_impact_all_of_collect_one),
        supporting = stringResource(Res.string.wizard_impact_all_of_collect_one_supporting),
        summary = uiState.global,
        isLoading = uiState.isLoading,
        avatar = {
          Icon(
            Icons.Outlined.Public,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(32.dp),
          )
        },
        onClick = { onFocus(ImpactDashboardFocus.Platform) },
      )
      dashboard.selected.forEach { entry ->
        OverviewCard(
          title = entry.organization.name,
          supporting = organizationLine(entry),
          summary = entry.published.summary,
          isLoading = uiState.isLoading,
          avatar = {
            OrganizationAvatar(
              name = entry.organization.name,
              logoUrl = entry.organization.logoUrl,
              size = 32.dp,
            )
          },
          onClick = { onFocus(ImpactDashboardFocus.OrganizationFocus(entry.organization.id)) },
          onRemove = { onRemove(entry.organization.id) },
        )
      }
      OutlinedCard(
        modifier = Modifier.width(OverviewCardWidth).heightIn(min = 160.dp),
        onClick = onChooseOrganizations,
      ) {
        Column(
          modifier = Modifier.fillMaxSize().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(Icons.Outlined.Add, contentDescription = null)
          Text(
            stringResource(Res.string.wizard_impact_follow_more_organizations),
            style = MaterialTheme.typography.titleSmall,
          )
        }
      }
    }
  }
}

private val OverviewMaxWidth = 1040.dp

private val OverviewCardWidth = 320.dp

/** One organization's (or the platform's) headline published numbers, opening its full view. */
@Composable
private fun OverviewCard(
  title: String,
  supporting: String,
  summary: ImpactSummary?,
  isLoading: Boolean,
  avatar: @Composable () -> Unit,
  onClick: () -> Unit,
  onRemove: (() -> Unit)? = null,
) {
  OutlinedCard(
    modifier = Modifier.width(OverviewCardWidth).heightIn(min = 160.dp),
    onClick = onClick,
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        avatar()
        Column(modifier = Modifier.weight(1f)) {
          Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            supporting,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (onRemove != null) {
          IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(
              Icons.Outlined.Close,
              contentDescription = stringResource(Res.string.wizard_impact_stop_following, title),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
      when {
        summary == null ->
          Text(
            stringResource(
              if (isLoading) Res.string.wizard_impact_adding_up
              else Res.string.wizard_impact_no_numbers_yet
            ),
            style = MaterialTheme.typography.bodyMedium,
          )
        summary.isBelowPublicationThreshold ->
          Text(
            stringResource(Res.string.wizard_impact_not_enough_data_short),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        else ->
          Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            HeadlineNumber(
              impactMeasurementText(ImpactFormat.hectares(summary.features.areaHa)).resolve(),
              stringResource(Res.string.wizard_impact_unique_hectares),
            )
            HeadlineNumber(
              ImpactFormat.count(summary.features.uniqueCount),
              stringResource(Res.string.wizard_impact_map_features_label),
            )
          }
      }
    }
  }
}

@Composable
private fun HeadlineNumber(value: String, label: String) {
  Column {
    Text(value, style = MaterialTheme.typography.headlineSmall)
    Text(
      label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** E.g. `"NGO · Kenya · Member"`. */
@Composable
internal fun organizationLine(entry: ImpactDashboardOrganization): String =
  listOfNotNull(
      entry.organization.organizationType?.labelRes?.let { stringResource(it) },
      entry.organization.country?.name,
      when {
        entry.isManager -> stringResource(Res.string.wizard_impact_you_manage)
        entry.isMember -> stringResource(Res.string.wizard_impact_member)
        else -> null
      },
    )
    .joinToString(" · ")
    .ifEmpty { stringResource(Res.string.wizard_impact_organization) }
