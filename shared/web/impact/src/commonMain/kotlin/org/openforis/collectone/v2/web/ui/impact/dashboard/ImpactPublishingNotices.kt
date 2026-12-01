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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Visibility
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
import org.openforis.collectone.v2.app.ui.common.AdminOnlyBadge
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.Switch
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_impact_explainer_body
import org.openforis.collectone.v2.web.resources.wizard_impact_explainer_title
import org.openforis.collectone.v2.web.resources.wizard_impact_notice_body
import org.openforis.collectone.v2.web.resources.wizard_impact_notice_body_manager
import org.openforis.collectone.v2.web.resources.wizard_impact_notice_full_manager
import org.openforis.collectone.v2.web.resources.wizard_impact_notice_full_member
import org.openforis.collectone.v2.web.resources.wizard_impact_notice_published_by
import org.openforis.collectone.v2.web.resources.wizard_impact_notice_published_member
import org.openforis.collectone.v2.web.resources.wizard_impact_platform_notice_body
import org.openforis.collectone.v2.web.resources.wizard_impact_platform_notice_full
import org.openforis.collectone.v2.web.resources.wizard_impact_platform_notice_published
import org.openforis.collectone.v2.web.resources.wizard_impact_show_published
import org.openforis.collectone.v2.web.ui.impact.ImpactDashboardOrganization
import org.openforis.collectone.v2.web.ui.text.publishedRules

/**
 * Says what an organization publishes, and to whom. Members can switch between their full numbers
 * and the published view everyone else sees.
 */
@Composable
internal fun PublishedNotice(
  entry: ImpactDashboardOrganization,
  isFullView: Boolean,
  isPreviewing: Boolean,
  onPreviewChange: (Boolean) -> Unit,
) {
  val name = entry.organization.name
  NoticeSurface(
    icon = if (isFullView) Icons.Outlined.Groups else Icons.Outlined.Public,
    title =
      when {
        isFullView && entry.isManager ->
          stringResource(Res.string.wizard_impact_notice_full_manager, name)
        isFullView -> stringResource(Res.string.wizard_impact_notice_full_member, name)
        entry.isMember -> stringResource(Res.string.wizard_impact_notice_published_member)
        else -> stringResource(Res.string.wizard_impact_notice_published_by, name)
      },
    body =
      if (entry.isManager) {
        stringResource(Res.string.wizard_impact_notice_body_manager, name, publishedRules())
      } else {
        stringResource(Res.string.wizard_impact_notice_body, publishedRules())
      },
    trailing =
      if (entry.isMember) {
        {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Outlined.Visibility,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Text(
              stringResource(Res.string.wizard_impact_show_published),
              style = MaterialTheme.typography.labelLarge,
            )
            Switch(checked = isPreviewing, onCheckedChange = onPreviewChange)
          }
        }
      } else {
        null
      },
  )
}

/** What the platform-wide view includes. */
@Composable
internal fun PlatformNotice(isFullView: Boolean) {
  NoticeSurface(
    icon = Icons.Outlined.Public,
    title =
      stringResource(
        if (isFullView) Res.string.wizard_impact_platform_notice_full
        else Res.string.wizard_impact_platform_notice_published
      ),
    body = stringResource(Res.string.wizard_impact_platform_notice_body, publishedRules()),
    trailing = if (isFullView) ({ AdminOnlyBadge() }) else null,
  )
}

/** The overview's explanation of what organizations publish. */
@Composable
internal fun PublishingExplainer() {
  NoticeSurface(
    icon = Icons.Outlined.Public,
    title = stringResource(Res.string.wizard_impact_explainer_title),
    body = stringResource(Res.string.wizard_impact_explainer_body, publishedRules()),
  )
}

@Composable
private fun NoticeSurface(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  body: String,
  trailing: (@Composable () -> Unit)? = null,
) {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(icon, contentDescription = null)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(body, style = MaterialTheme.typography.bodyMedium)
      }
      trailing?.invoke()
    }
  }
}
