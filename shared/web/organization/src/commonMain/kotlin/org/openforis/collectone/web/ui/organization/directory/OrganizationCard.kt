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
package org.openforis.collectone.web.ui.organization.directory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.ui.controls.Card
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.domain.model.OrganizationRelation
import org.openforis.collectone.web.domain.model.relationTo
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_badge_synthetic
import org.openforis.collectone.web.resources.org_card_all_users_summary
import org.openforis.collectone.web.resources.org_count_imagery
import org.openforis.collectone.web.resources.org_count_members
import org.openforis.collectone.web.resources.org_count_requests
import org.openforis.collectone.web.resources.org_count_surveys
import org.openforis.collectone.web.resources.org_no_description
import org.openforis.collectone.web.resources.org_request_to_join
import org.openforis.collectone.web.resources.org_unlisted
import org.openforis.collectone.web.ui.common.people.OrganizationAvatar
import org.openforis.collectone.web.ui.organization.OrganizationActions
import org.openforis.collectone.web.ui.organization.OrganizationMembershipActions
import org.openforis.collectone.web.ui.organization.OrganizationUiState
import org.openforis.collectone.web.ui.text.labelRes

internal val OrganizationCardWidth = 320.dp
internal val OrganizationCardHeight = 172.dp

/**
 * The summary of an organization's counts, such as `3 members · 2 surveys · 1 imagery`: its
 * members, its surveys, and, when given, its imagery sources, pending requests, and unlisted
 * status.
 */
@Composable
internal fun organizationCountsText(
  memberCount: Int,
  surveyCount: Int,
  imageryCount: Int? = null,
  requestCount: Int? = null,
  isUnlisted: Boolean = false,
): String =
  listOfNotNull(
      pluralStringResource(Res.plurals.org_count_members, memberCount, memberCount),
      pluralStringResource(Res.plurals.org_count_surveys, surveyCount, surveyCount),
      imageryCount?.let { stringResource(Res.string.org_count_imagery, it) },
      requestCount?.let { pluralStringResource(Res.plurals.org_count_requests, it, it) },
      if (isUnlisted) stringResource(Res.string.org_unlisted) else null,
    )
    .joinToString(" · ")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OrganizationSection(
  title: String,
  emptyText: String,
  organizations: List<Organization>,
  uiState: OrganizationUiState,
  actions: OrganizationActions,
  membershipActions: OrganizationMembershipActions,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      Text(
        "${organizations.size}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (organizations.isEmpty()) {
      Text(
        emptyText,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      organizations.forEach { organization ->
        OrganizationCard(
          organization = organization,
          relation = uiState.relationTo(organization),
          surveyCount = uiState.surveyCountInOrganization(organization.id),
          onOpen = { actions.openOrganization(organization.id) },
          onRequestToJoin = { membershipActions.requestToJoin(organization.id) },
          modifier = Modifier.fillMaxRowHeight(),
        )
      }
    }
  }
}

@Composable
private fun OrganizationCard(
  organization: Organization,
  relation: OrganizationRelation,
  surveyCount: Int,
  onOpen: () -> Unit,
  onRequestToJoin: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isMember = relation == OrganizationRelation.MANAGER || relation == OrganizationRelation.MEMBER
  Card(
    onClick = onOpen,
    modifier = modifier.width(OrganizationCardWidth).heightIn(min = OrganizationCardHeight),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        OrganizationAvatar(
          name = organization.name,
          logoUrl = organization.logoUrl,
          size = 48.dp,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            organization.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            organization.description.ifBlank { stringResource(Res.string.org_no_description) },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 16.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
      Spacer(modifier = Modifier.weight(1f))
      OrganizationCardFooter(
        organization = organization,
        relation = relation,
        isMember = isMember,
        surveyCount = surveyCount,
        onRequestToJoin = onRequestToJoin,
      )
    }
  }
}

@Composable
private fun OrganizationCardFooter(
  organization: Organization,
  relation: OrganizationRelation,
  isMember: Boolean,
  surveyCount: Int,
  onRequestToJoin: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val summaryText =
      if (organization.isSynthetic) {
        val count = organization.imagerySources.size
        pluralStringResource(Res.plurals.org_card_all_users_summary, count, count)
      } else {
        organizationCountsText(
          memberCount = organization.activeMembers.size,
          surveyCount = surveyCount,
          imageryCount = organization.imagerySources.size.takeIf { it > 0 },
          requestCount =
            organization.pendingRequests.size.takeIf {
              relation == OrganizationRelation.MANAGER && it > 0
            },
        )
      }
    Text(
      summaryText,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
    )
    when {
      organization.isSynthetic -> SyntheticOrgBadge()
      isMember ||
        relation == OrganizationRelation.REQUESTED ||
        relation == OrganizationRelation.INVITED -> RelationBadge(relation)
      else ->
        OutlinedButton(onClick = onRequestToJoin, modifier = Modifier.height(32.dp)) {
          Text(
            stringResource(Res.string.org_request_to_join),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
          )
        }
    }
  }
}

@Composable
private fun SyntheticOrgBadge() {
  Surface(
    shape = MaterialTheme.shapes.extraSmall,
    color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
  ) {
    Text(
      stringResource(Res.string.org_badge_synthetic),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onTertiaryContainer,
      fontWeight = FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}

@Composable
internal fun RelationBadge(relation: OrganizationRelation) {
  val isManager = relation == OrganizationRelation.MANAGER
  val contentColor =
    if (isManager) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
  Surface(
    shape = MaterialTheme.shapes.extraSmall,
    color =
      if (isManager) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = contentColor,
  ) {
    Text(
      relation.labelRes?.let { stringResource(it) }.orEmpty(),
      style = MaterialTheme.typography.labelSmall,
      color = contentColor,
      fontWeight = FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}
