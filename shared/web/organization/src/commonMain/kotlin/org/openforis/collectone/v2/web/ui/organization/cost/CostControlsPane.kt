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
package org.openforis.collectone.v2.web.ui.organization.cost

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.v2.app.domain.model.QuotaTier
import org.openforis.collectone.v2.app.ui.common.FlatFilterChip
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_cost_controls_save
import org.openforis.collectone.v2.web.resources.org_cost_controls_saved
import org.openforis.collectone.v2.web.resources.org_limit_acl_collaborators
import org.openforis.collectone.v2.web.resources.org_limit_active_surveys_per_user
import org.openforis.collectone.v2.web.resources.org_limit_adhoc_features_per_user
import org.openforis.collectone.v2.web.resources.org_limit_boundary_vertices
import org.openforis.collectone.v2.web.resources.org_limit_forms_per_survey
import org.openforis.collectone.v2.web.resources.org_limit_photo_questions_per_form
import org.openforis.collectone.v2.web.resources.org_limit_predefined_entities
import org.openforis.collectone.v2.web.resources.org_limit_questions_per_form
import org.openforis.collectone.v2.web.resources.org_limit_sample_plots
import org.openforis.collectone.v2.web.resources.org_limit_submissions_per_feature
import org.openforis.collectone.v2.web.resources.org_limit_surveys_per_owner
import org.openforis.collectone.v2.web.resources.org_limits_collector_title
import org.openforis.collectone.v2.web.resources.org_limits_survey_title
import org.openforis.collectone.v2.web.resources.org_quota_tier_basic
import org.openforis.collectone.v2.web.resources.org_quota_tier_body
import org.openforis.collectone.v2.web.resources.org_quota_tier_inherit
import org.openforis.collectone.v2.web.resources.org_quota_tier_sponsored
import org.openforis.collectone.v2.web.resources.org_quota_tier_title
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.organization.OrganizationLifecycleActions
import org.openforis.collectone.v2.web.ui.organization.OrganizationPaneMaxWidth

// ---------------------------------------------------------------------------------------------
// Cost Controls & Quotas
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CostControlsPane(
  organization: Organization,
  isManager: Boolean,
  actions: OrganizationLifecycleActions,
) {
  var limits by
    remember(organization.id, organization.quotaLimits) {
      mutableStateOf(organization.quotaLimits)
    }
  var isSaved by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.widthIn(max = OrganizationPaneMaxWidth).padding(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    ElevatedCard(
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        SectionLabel(stringResource(Res.string.org_quota_tier_title))
        Text(
          stringResource(Res.string.org_quota_tier_body),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (!organization.isSynthetic) {
            FlatFilterChip(
              selected = limits.tier == QuotaTier.UNSPECIFIED,
              onClick = {
                if (isManager) limits = limits.copy(tier = QuotaTier.UNSPECIFIED)
              },
              label = { Text(stringResource(Res.string.org_quota_tier_inherit)) },
            )
          }
          FlatFilterChip(
            selected = limits.tier == QuotaTier.BASIC,
            onClick = {
              if (isManager) {
                limits = QuotaLimitsConfig.BASIC
              }
            },
            label = { Text(stringResource(Res.string.org_quota_tier_basic)) },
          )
          FlatFilterChip(
            selected = limits.tier == QuotaTier.SPONSORED,
            onClick = {
              if (isManager) {
                limits = QuotaLimitsConfig.SPONSORED
              }
            },
            label = { Text(stringResource(Res.string.org_quota_tier_sponsored)) },
          )
        }
      }
    }

    ElevatedCard(
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        SectionLabel(stringResource(Res.string.org_limits_survey_title))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedTextField(
            value = limits.maxSurveysPerOwner.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxSurveysPerOwner = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_surveys_per_owner)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = limits.maxFormsPerSurvey.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxFormsPerSurvey = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_forms_per_survey)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedTextField(
            value = limits.maxQuestionsPerForm.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxQuestionsPerForm = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_questions_per_form)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = limits.maxPhotoQuestionsPerForm.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxPhotoQuestionsPerForm = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_photo_questions_per_form)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedTextField(
            value = limits.maxPredefinedEntities.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxPredefinedEntities = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_predefined_entities)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = limits.maxGeneratedEntities.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxGeneratedEntities = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_sample_plots)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedTextField(
            value = limits.maxAreaVertices.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxAreaVertices = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_boundary_vertices)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = limits.maxAclUsers.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxAclUsers = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_acl_collaborators)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    ElevatedCard(
      colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        SectionLabel(stringResource(Res.string.org_limits_collector_title))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedTextField(
            value = limits.maxSurveysPerUser.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxSurveysPerUser = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_active_surveys_per_user)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = limits.maxAdhocEntitiesPerUser.toString(),
            onValueChange = { str ->
              if (isManager) limits = limits.copy(maxAdhocEntitiesPerUser = str.toIntOrNull() ?: 0)
            },
            label = { Text(stringResource(Res.string.org_limit_adhoc_features_per_user)) },
            singleLine = true,
            enabled = isManager,
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = limits.maxSubmissionsPerEntityPerUser.toString(),
          onValueChange = { str ->
            if (isManager) {
              limits = limits.copy(maxSubmissionsPerEntityPerUser = str.toIntOrNull() ?: 0)
            }
          },
          label = { Text(stringResource(Res.string.org_limit_submissions_per_feature)) },
          singleLine = true,
          enabled = isManager,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    if (isManager) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = {
            actions.updateOrganizationQuotaLimits(organization.id, limits)
            isSaved = true
          }
        ) {
          Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(stringResource(Res.string.org_cost_controls_save))
        }
        if (isSaved) {
          Text(
            stringResource(Res.string.org_cost_controls_saved),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Cost Tracking
// ---------------------------------------------------------------------------------------------
