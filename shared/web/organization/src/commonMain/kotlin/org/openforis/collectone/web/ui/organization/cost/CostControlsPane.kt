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
package org.openforis.collectone.web.ui.organization.cost

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationCreationPolicy
import org.openforis.collectone.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.app.domain.model.QuotaTier
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.ElevatedCard
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_cost_controls_save
import org.openforis.collectone.web.resources.org_cost_controls_saved
import org.openforis.collectone.web.resources.org_creation_policy_admins
import org.openforis.collectone.web.resources.org_creation_policy_anyone
import org.openforis.collectone.web.resources.org_creation_policy_body
import org.openforis.collectone.web.resources.org_creation_policy_sponsored
import org.openforis.collectone.web.resources.org_creation_policy_title
import org.openforis.collectone.web.resources.org_limit_acl_collaborators
import org.openforis.collectone.web.resources.org_limit_active_surveys_per_user
import org.openforis.collectone.web.resources.org_limit_adhoc_features_per_user
import org.openforis.collectone.web.resources.org_limit_boundary_vertices
import org.openforis.collectone.web.resources.org_limit_forms_per_survey
import org.openforis.collectone.web.resources.org_limit_photo_questions_per_form
import org.openforis.collectone.web.resources.org_limit_predefined_entities
import org.openforis.collectone.web.resources.org_limit_questions_per_form
import org.openforis.collectone.web.resources.org_limit_submissions_per_feature
import org.openforis.collectone.web.resources.org_limit_surveys_per_owner
import org.openforis.collectone.web.resources.org_limits_collector_title
import org.openforis.collectone.web.resources.org_limits_survey_title
import org.openforis.collectone.web.resources.org_quota_tier_basic
import org.openforis.collectone.web.resources.org_quota_tier_body
import org.openforis.collectone.web.resources.org_quota_tier_inherit
import org.openforis.collectone.web.resources.org_quota_tier_sponsored
import org.openforis.collectone.web.resources.org_quota_tier_title
import org.openforis.collectone.web.ui.common.SectionLabel
import org.openforis.collectone.web.ui.organization.OrganizationLifecycleActions
import org.openforis.collectone.web.ui.organization.OrganizationPaneMaxWidth

// ---------------------------------------------------------------------------------------------
// Cost Controls & Quotas
// ---------------------------------------------------------------------------------------------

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
  var creationPolicy by
    remember(organization.id, organization.organizationCreationPolicy) {
      mutableStateOf(organization.organizationCreationPolicy)
    }
  var isSaved by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.widthIn(max = OrganizationPaneMaxWidth).padding(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    QuotaTierCard(
      organization = organization,
      limits = limits,
      isManager = isManager,
      onLimitsChange = {
        limits = it
        isSaved = false
      },
    )
    if (organization.isSynthetic) {
      OrganizationCreationPolicyCard(
        policy = creationPolicy,
        isManager = isManager,
        onPolicyChange = {
          creationPolicy = it
          isSaved = false
        },
      )
    }
    SurveyLimitsCard(
      limits = limits,
      isManager = isManager,
      onLimitsChange = {
        limits = it
        isSaved = false
      },
    )
    CollectorLimitsCard(
      limits = limits,
      isManager = isManager,
      onLimitsChange = {
        limits = it
        isSaved = false
      },
    )

    if (isManager) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = {
            actions.updateOrganizationCostControls(
              organizationId = organization.id,
              limits = limits,
              creationPolicy = if (organization.isSynthetic) creationPolicy else null,
            )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuotaTierCard(
  organization: Organization,
  limits: QuotaLimitsConfig,
  isManager: Boolean,
  onLimitsChange: (QuotaLimitsConfig) -> Unit,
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

      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!organization.isSynthetic) {
          FlatFilterChip(
            selected = limits.tier == QuotaTier.UNSPECIFIED,
            onClick = { if (isManager) onLimitsChange(limits.copy(tier = QuotaTier.UNSPECIFIED)) },
            label = stringResource(Res.string.org_quota_tier_inherit),
          )
        }
        FlatFilterChip(
          selected = limits.tier == QuotaTier.BASIC,
          onClick = { if (isManager) onLimitsChange(QuotaLimitsConfig.BASIC) },
          label = stringResource(Res.string.org_quota_tier_basic),
        )
        FlatFilterChip(
          selected = limits.tier == QuotaTier.SPONSORED,
          onClick = { if (isManager) onLimitsChange(QuotaLimitsConfig.SPONSORED) },
          label = stringResource(Res.string.org_quota_tier_sponsored),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrganizationCreationPolicyCard(
  policy: OrganizationCreationPolicy,
  isManager: Boolean,
  onPolicyChange: (OrganizationCreationPolicy) -> Unit,
) {
  ElevatedCard(
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      SectionLabel(stringResource(Res.string.org_creation_policy_title))
      Text(
        stringResource(Res.string.org_creation_policy_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FlatFilterChip(
          selected = policy == OrganizationCreationPolicy.ADMINS_ONLY,
          onClick = { if (isManager) onPolicyChange(OrganizationCreationPolicy.ADMINS_ONLY) },
          label = stringResource(Res.string.org_creation_policy_admins),
        )
        FlatFilterChip(
          selected = policy == OrganizationCreationPolicy.SPONSORED_USERS,
          onClick = { if (isManager) onPolicyChange(OrganizationCreationPolicy.SPONSORED_USERS) },
          label = stringResource(Res.string.org_creation_policy_sponsored),
        )
        FlatFilterChip(
          selected = policy == OrganizationCreationPolicy.ANYONE,
          onClick = { if (isManager) onPolicyChange(OrganizationCreationPolicy.ANYONE) },
          label = stringResource(Res.string.org_creation_policy_anyone),
        )
      }
    }
  }
}

@Composable
private fun SurveyLimitsCard(
  limits: QuotaLimitsConfig,
  isManager: Boolean,
  onLimitsChange: (QuotaLimitsConfig) -> Unit,
) {
  ElevatedCard(
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      SectionLabel(stringResource(Res.string.org_limits_survey_title))
      QuotaLimitPairRow(
        leftValue = limits.maxSurveysPerOwner,
        leftLabel = stringResource(Res.string.org_limit_surveys_per_owner),
        onLeftChange = { onLimitsChange(limits.copy(maxSurveysPerOwner = it)) },
        rightValue = limits.maxFormsPerSurvey,
        rightLabel = stringResource(Res.string.org_limit_forms_per_survey),
        onRightChange = { onLimitsChange(limits.copy(maxFormsPerSurvey = it)) },
        enabled = isManager,
      )
      QuotaLimitPairRow(
        leftValue = limits.maxQuestionsPerForm,
        leftLabel = stringResource(Res.string.org_limit_questions_per_form),
        onLeftChange = { onLimitsChange(limits.copy(maxQuestionsPerForm = it)) },
        rightValue = limits.maxPhotoQuestionsPerForm,
        rightLabel = stringResource(Res.string.org_limit_photo_questions_per_form),
        onRightChange = { onLimitsChange(limits.copy(maxPhotoQuestionsPerForm = it)) },
        enabled = isManager,
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        QuotaIntField(
          value = limits.maxPredefinedEntities,
          label = stringResource(Res.string.org_limit_predefined_entities),
          enabled = isManager,
          onValueChange = { onLimitsChange(limits.copy(maxPredefinedEntities = it)) },
          modifier = Modifier.weight(1f),
        )
        QuotaIntField(
          value = limits.maxAreaVertices,
          label = stringResource(Res.string.org_limit_boundary_vertices),
          enabled = isManager,
          onValueChange = { onLimitsChange(limits.copy(maxAreaVertices = it)) },
          modifier = Modifier.weight(1f),
        )
        QuotaIntField(
          value = limits.maxAclUsers,
          label = stringResource(Res.string.org_limit_acl_collaborators),
          enabled = isManager,
          onValueChange = { onLimitsChange(limits.copy(maxAclUsers = it)) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun QuotaLimitPairRow(
  leftValue: Int,
  leftLabel: String,
  onLeftChange: (Int) -> Unit,
  rightValue: Int,
  rightLabel: String,
  onRightChange: (Int) -> Unit,
  enabled: Boolean,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    QuotaIntField(
      value = leftValue,
      label = leftLabel,
      enabled = enabled,
      onValueChange = onLeftChange,
      modifier = Modifier.weight(1f),
    )
    QuotaIntField(
      value = rightValue,
      label = rightLabel,
      enabled = enabled,
      onValueChange = onRightChange,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun CollectorLimitsCard(
  limits: QuotaLimitsConfig,
  isManager: Boolean,
  onLimitsChange: (QuotaLimitsConfig) -> Unit,
) {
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
        QuotaIntField(
          value = limits.maxSurveysPerUser,
          label = stringResource(Res.string.org_limit_active_surveys_per_user),
          enabled = isManager,
          onValueChange = { onLimitsChange(limits.copy(maxSurveysPerUser = it)) },
          modifier = Modifier.weight(1f),
        )
        QuotaIntField(
          value = limits.maxAdhocEntitiesPerUser,
          label = stringResource(Res.string.org_limit_adhoc_features_per_user),
          enabled = isManager,
          onValueChange = { onLimitsChange(limits.copy(maxAdhocEntitiesPerUser = it)) },
          modifier = Modifier.weight(1f),
        )
      }
      QuotaIntField(
        value = limits.maxSubmissionsPerEntityPerUser,
        label = stringResource(Res.string.org_limit_submissions_per_feature),
        enabled = isManager,
        onValueChange = { onLimitsChange(limits.copy(maxSubmissionsPerEntityPerUser = it)) },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun QuotaIntField(
  value: Int,
  label: String,
  enabled: Boolean,
  onValueChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedTextField(
    value = value.toString(),
    onValueChange = { str -> if (enabled) onValueChange(str.toIntOrNull() ?: 0) },
    label = { Text(label) },
    singleLine = true,
    enabled = enabled,
    modifier = modifier,
  )
}

// ---------------------------------------------------------------------------------------------
// Cost Tracking
// ---------------------------------------------------------------------------------------------
