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
package org.openforis.collectone.v2.web.ui.organization.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Switch
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_ask_manager_change
import org.openforis.collectone.v2.web.resources.org_platform_numbers_exclude
import org.openforis.collectone.v2.web.resources.org_platform_numbers_help
import org.openforis.collectone.v2.web.resources.org_platform_numbers_title
import org.openforis.collectone.v2.web.resources.org_published_body
import org.openforis.collectone.v2.web.resources.org_published_manager
import org.openforis.collectone.v2.web.resources.org_published_member
import org.openforis.collectone.v2.web.resources.org_published_see
import org.openforis.collectone.v2.web.resources.org_published_title
import org.openforis.collectone.v2.web.ui.organization.DetailsCard
import org.openforis.collectone.v2.web.ui.text.publishedRules

/**
 * What the organization publishes: anonymous totals from its surveys, which anyone signed in to
 * Collect One can follow on the Impact page. Every organization publishes them; this card makes
 * that clear to its members and links to what's published.
 */
@Composable
internal fun PublishedNumbersCard(
  organization: Organization,
  isManager: Boolean,
  onOpenImpact: () -> Unit,
) {
  DetailsCard(stringResource(Res.string.org_published_title)) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Icon(
        Icons.Outlined.Public,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          if (isManager) {
            stringResource(Res.string.org_published_manager, organization.name)
          } else {
            stringResource(Res.string.org_published_member, organization.name)
          },
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          stringResource(Res.string.org_published_body, publishedRules()),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    OutlinedButton(onClick = onOpenImpact) {
      Icon(Icons.Outlined.Insights, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(stringResource(Res.string.org_published_see))
    }
  }
}

/**
 * Whether the organization's data counts toward platform-wide impact numbers
 * (`Organization.exclude_from_platform_aggregates`). Managers switch it; others see it.
 */
@Composable
internal fun PlatformNumbersCard(
  organization: Organization,
  isManager: Boolean,
  onExcludeChange: (Boolean) -> Unit,
) {
  DetailsCard(stringResource(Res.string.org_platform_numbers_title)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          stringResource(Res.string.org_platform_numbers_exclude),
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          stringResource(Res.string.org_platform_numbers_help),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.width(12.dp))
      Switch(
        checked = organization.excludeFromPlatformAggregates,
        onCheckedChange = if (isManager) onExcludeChange else null,
        enabled = isManager,
      )
    }
    if (!isManager) {
      Text(
        stringResource(Res.string.org_ask_manager_change),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
