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
package org.openforis.collectone.v2.app.ui.datacollection.whisp

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.whisp.WhispAnalysis
import org.openforis.collectone.v2.app.domain.model.whisp.WhispPlotContext
import org.openforis.collectone.v2.app.domain.model.whisp.WhispRiskLevel
import org.openforis.collectone.v2.app.domain.model.whisp.WhispRiskVerdict
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_risk_all_fields_toggle
import org.openforis.collectone.v2.app.resources.app_risk_analysis_whisp_intro
import org.openforis.collectone.v2.app.resources.app_risk_before_after_heading
import org.openforis.collectone.v2.app.resources.app_risk_commodities_heading
import org.openforis.collectone.v2.app.resources.app_risk_context_area
import org.openforis.collectone.v2.app.resources.app_risk_context_country
import org.openforis.collectone.v2.app.resources.app_risk_context_heading
import org.openforis.collectone.v2.app.resources.app_risk_context_region
import org.openforis.collectone.v2.app.resources.app_risk_context_waterbody
import org.openforis.collectone.v2.app.resources.app_risk_context_waterbody_no
import org.openforis.collectone.v2.app.resources.app_risk_context_waterbody_yes
import org.openforis.collectone.v2.app.resources.app_risk_indicators_heading
import org.openforis.collectone.v2.app.resources.app_risk_other_metrics_heading
import org.openforis.collectone.v2.app.resources.app_risk_treecover_heading
import org.openforis.collectone.v2.app.resources.app_risk_verdicts_heading
import org.openforis.collectone.v2.app.resources.app_risk_yearly_chart_heading
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable

/**
 * Dedicated Risk analysis tab body for an entity enriched by Open Foris Whisp: risk verdicts, plot
 * context, multi-series overlaid annual disturbance & loss chart, before/after 2020 comparison, key
 * indicators, tree cover & commodity breakdowns, and an expandable raw-field list.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhispRiskAnalysisPane(analysis: WhispAnalysis, modifier: Modifier = Modifier) {
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    WhispAttributionBanner()

    // 1. Risk verdicts
    if (analysis.riskVerdicts.isNotEmpty()) {
      RiskSectionHeading(stringResource(Res.string.app_risk_verdicts_heading))
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        analysis.riskVerdicts.forEach { verdict -> WhispRiskVerdictCard(verdict) }
      }
    }

    // 2. Plot context
    if (!analysis.context.isEmpty) {
      RiskSectionHeading(stringResource(Res.string.app_risk_context_heading))
      WhispPlotContextGrid(analysis.context)
    }

    // 3. Yearly disturbance & loss overlaid chart
    if (analysis.yearlySeries.isNotEmpty()) {
      RiskSectionHeading(stringResource(Res.string.app_risk_yearly_chart_heading))
      WhispYearlyDisturbanceChart(analysis = analysis)
    }

    // 4. Before vs. After 2020 paired summaries
    val activeComparisons = analysis.beforeAfterComparisons.filter { it.hasNonZeroValues }
    if (activeComparisons.isNotEmpty()) {
      RiskSectionHeading(stringResource(Res.string.app_risk_before_after_heading))
      WhispBeforeAfterSection(comparisons = activeComparisons, analysis = analysis)
    }

    // 5. Decision-tree indicators (Ind_*)
    if (analysis.indicators.isNotEmpty()) {
      RiskSectionHeading(stringResource(Res.string.app_risk_indicators_heading))
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        analysis.indicators.forEach { indicator -> WhispIndicatorRow(indicator) }
      }
    }

    // 6. Baseline Tree Cover (2020)
    if (analysis.treeCoverMetrics.isNotEmpty()) {
      RiskSectionHeading(stringResource(Res.string.app_risk_treecover_heading))
      WhispMetricBarsSection(metrics = analysis.treeCoverMetrics, analysis = analysis)
    }

    // 7. Commodities & Land Use
    if (analysis.commodityMetrics.isNotEmpty()) {
      RiskSectionHeading(stringResource(Res.string.app_risk_commodities_heading))
      WhispMetricBarsSection(metrics = analysis.commodityMetrics, analysis = analysis)
    }

    // 8. Other metrics (if any non-zero or non-numeric)
    val visibleOther = analysis.otherMetrics.filter { (it.numericValue ?: 1.0) > 0.0 }
    if (visibleOther.isNotEmpty()) {
      RiskSectionHeading(stringResource(Res.string.app_risk_other_metrics_heading))
      WhispMetricBarsSection(metrics = visibleOther, analysis = analysis)
    }

    // 9. Expandable raw Whisp fields disclosure
    WhispRawFieldsDisclosure(analysis)
  }
}

@Composable
private fun WhispAttributionBanner() {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Forest,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = stringResource(Res.string.app_risk_analysis_whisp_intro),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun WhispRawFieldsDisclosure(analysis: WhispAnalysis) {
  var showAllFields by remember(analysis) { mutableStateOf(false) }

  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .clickable { showAllFields = !showAllFields }
        .padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = stringResource(Res.string.app_risk_all_fields_toggle, analysis.rawEntries.size),
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.primary,
    )
    Icon(
      imageVector = if (showAllFields) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
  }
  AnimatedVisibility(visible = showAllFields) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      analysis.rawEntries.forEach { (key, value) ->
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Text(
            text = WhispAnalysis.humanizeWhispKey(key),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
          )
          Text(
            text = value.ifBlank { "—" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}

@Composable
private fun RiskSectionHeading(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 2.dp),
  )
}

@Composable
private fun WhispRiskVerdictCard(verdict: WhispRiskVerdict) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier =
      Modifier.border(
        width = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
        shape = MaterialTheme.shapes.small,
      ),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = verdict.label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      WhispRiskBadge(
        level = verdict.level,
        label =
          if (verdict.level == WhispRiskLevel.UNKNOWN && verdict.rawValue.isNotBlank()) {
            verdict.rawValue
          } else {
            verdict.level.displayLabel()
          },
        compact = true,
      )
    }
  }
}

@Composable
private fun WhispPlotContextGrid(context: WhispPlotContext) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    context.country?.let { country ->
      val display =
        if (context.producerCountry != null && context.producerCountry != country) {
          "$country (${context.producerCountry})"
        } else {
          country
        }
      RiskKeyValueRow(stringResource(Res.string.app_risk_context_country), display)
    }
    context.adminLevel1?.let {
      RiskKeyValueRow(stringResource(Res.string.app_risk_context_region), it)
    }
    context.areaHa?.let {
      RiskKeyValueRow(stringResource(Res.string.app_risk_context_area), "$it ha")
    }
    context.inWaterbody?.let { inWater ->
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(Res.string.app_risk_context_waterbody),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (inWater) {
            Icon(
              imageVector = Icons.Outlined.WarningAmber,
              contentDescription = null,
              tint = RiskMoreInfoColor,
              modifier = Modifier.size(16.dp),
            )
          }
          Text(
            text =
              stringResource(
                if (inWater) Res.string.app_risk_context_waterbody_yes
                else Res.string.app_risk_context_waterbody_no
              ),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (inWater) FontWeight.SemiBold else FontWeight.Normal,
            color = if (inWater) RiskMoreInfoColor else MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}

@Composable
internal fun RiskKeyValueRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
