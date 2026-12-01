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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.CostTrackingCalculator
import org.openforis.collectone.v2.app.domain.model.QuotaTier
import org.openforis.collectone.v2.app.ui.common.FlatFilterChip
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_cost_budget_alerts
import org.openforis.collectone.v2.web.resources.org_cost_by_collector
import org.openforis.collectone.v2.web.resources.org_cost_by_organization
import org.openforis.collectone.v2.web.resources.org_cost_by_survey
import org.openforis.collectone.v2.web.resources.org_cost_exceeded
import org.openforis.collectone.v2.web.resources.org_cost_photos
import org.openforis.collectone.v2.web.resources.org_cost_submissions
import org.openforis.collectone.v2.web.resources.org_cost_total_entities
import org.openforis.collectone.v2.web.resources.org_cost_tracked_surveys
import org.openforis.collectone.v2.web.resources.org_cost_within
import org.openforis.collectone.v2.web.resources.org_count_active_in_surveys
import org.openforis.collectone.v2.web.resources.org_count_entities
import org.openforis.collectone.v2.web.resources.org_count_generated
import org.openforis.collectone.v2.web.resources.org_count_photos
import org.openforis.collectone.v2.web.resources.org_count_predefined
import org.openforis.collectone.v2.web.resources.org_count_submissions
import org.openforis.collectone.v2.web.resources.org_count_surveys
import org.openforis.collectone.v2.web.resources.org_quota_tier_basic
import org.openforis.collectone.v2.web.resources.org_quota_tier_sponsored
import org.openforis.collectone.v2.web.ui.organization.OrganizationPaneMaxWidth
import org.openforis.collectone.v2.web.ui.organization.OrganizationUiState

// ---------------------------------------------------------------------------------------------
// Cost Controls & Quotas
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CostTrackingPane(uiState: OrganizationUiState, isLoading: Boolean = false) {
  if (isLoading && uiState.surveys.isEmpty()) {
    Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
      CircularProgressIndicator()
    }
    return
  }
  val report =
    remember(uiState.surveys, uiState.organizations) {
      CostTrackingCalculator.calculatePlatformReport(
        organizations = uiState.organizations,
        surveys = uiState.surveys,
      )
    }
  val quotaViolations =
    remember(report) {
      report.surveys.flatMap { s -> s.violations.map { "${s.surveyTitle}: $it" } }
    }
  var selectedTab by remember { mutableStateOf(0) }

  Column(
    modifier = Modifier.widthIn(max = OrganizationPaneMaxWidth).padding(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CostSummaryCard(
        label = stringResource(Res.string.org_cost_tracked_surveys),
        value = "${report.totalSurveysCount}",
      )
      CostSummaryCard(
        label = stringResource(Res.string.org_cost_total_entities),
        value = "${report.totalEntitiesCount}",
      )
      CostSummaryCard(
        label = stringResource(Res.string.org_cost_submissions),
        value = "${report.totalSubmissionsCount}",
      )
      CostSummaryCard(
        label = stringResource(Res.string.org_cost_photos),
        value = "${report.totalPhotosCount}",
      )
    }

    if (quotaViolations.isNotEmpty()) {
      ElevatedCard(
        colors =
          CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
          ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            stringResource(Res.string.org_cost_budget_alerts, quotaViolations.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
          quotaViolations.forEach { alert ->
            Text(
              "• $alert",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      FlatFilterChip(
        selected = selectedTab == 0,
        onClick = { selectedTab = 0 },
        label = {
          Text(stringResource(Res.string.org_cost_by_organization, report.organizations.size))
        },
      )
      FlatFilterChip(
        selected = selectedTab == 1,
        onClick = { selectedTab = 1 },
        label = { Text(stringResource(Res.string.org_cost_by_survey, report.surveys.size)) },
      )
      FlatFilterChip(
        selected = selectedTab == 2,
        onClick = { selectedTab = 2 },
        label = { Text(stringResource(Res.string.org_cost_by_collector, report.users.size)) },
      )
    }

    when (selectedTab) {
      0 -> {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          report.organizations.forEach { item ->
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    item.organizationName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    costCountsText(
                      pluralStringResource(
                        Res.plurals.org_count_surveys,
                        item.surveyCount,
                        item.surveyCount,
                      ),
                      (item.predefinedEntityCount + item.generatedEntityCount).let {
                        pluralStringResource(Res.plurals.org_count_entities, it, it)
                      },
                      submissionCount = item.submissionCount,
                      photoCount = item.photoCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Column(
                  horizontalAlignment = Alignment.End,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    if (item.tier == QuotaTier.SPONSORED)
                      stringResource(Res.string.org_quota_tier_sponsored)
                    else stringResource(Res.string.org_quota_tier_basic),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  if (item.hasViolations) {
                    TonalBadge(
                      text = stringResource(Res.string.org_cost_exceeded),
                      tone = BadgeTone.ERROR,
                    )
                  } else {
                    TonalBadge(
                      text = stringResource(Res.string.org_cost_within),
                      tone = BadgeTone.NEUTRAL,
                    )
                  }
                }
              }
            }
          }
        }
      }
      1 -> {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          report.surveys.forEach { item ->
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    item.surveyTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    costCountsText(
                      stringResource(Res.string.org_count_predefined, item.predefinedEntityCount),
                      stringResource(Res.string.org_count_generated, item.generatedEntityCount),
                      submissionCount = item.submissionCount,
                      photoCount = item.photoCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Column(
                  horizontalAlignment = Alignment.End,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    if (item.effectiveQuotaLimits.tier == QuotaTier.SPONSORED)
                      stringResource(Res.string.org_quota_tier_sponsored)
                    else stringResource(Res.string.org_quota_tier_basic),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  if (item.hasViolations) {
                    TonalBadge(
                      text = stringResource(Res.string.org_cost_exceeded),
                      tone = BadgeTone.ERROR,
                    )
                  } else {
                    TonalBadge(
                      text = stringResource(Res.string.org_cost_within),
                      tone = BadgeTone.NEUTRAL,
                    )
                  }
                }
              }
            }
          }
        }
      }
      2 -> {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          report.users.forEach { item ->
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    item.userEmail,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    costCountsText(
                      pluralStringResource(
                        Res.plurals.org_count_active_in_surveys,
                        item.activeSurveyCount,
                        item.activeSurveyCount,
                      ),
                      submissionCount = item.submissionCount,
                      photoCount = item.photoCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (item.hasViolations) {
                  TonalBadge(
                    text = stringResource(Res.string.org_cost_exceeded),
                    tone = BadgeTone.ERROR,
                  )
                } else {
                  TonalBadge(
                    text = stringResource(Res.string.org_cost_within),
                    tone = BadgeTone.NEUTRAL,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

/**
 * A cost-tracking row's counts, such as `2 surveys · 10 entities · 5 submissions · 3 photos`: the
 * [leading] counts, then the submission and photo counts.
 */
@Composable
private fun costCountsText(vararg leading: String, submissionCount: Int, photoCount: Int): String =
  (leading.toList() +
      pluralStringResource(Res.plurals.org_count_submissions, submissionCount, submissionCount) +
      pluralStringResource(Res.plurals.org_count_photos, photoCount, photoCount))
    .joinToString(" · ")

@Composable
private fun CostSummaryCard(label: String, value: String) {
  OutlinedCard(modifier = Modifier.width(180.dp)) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      Text(
        label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
