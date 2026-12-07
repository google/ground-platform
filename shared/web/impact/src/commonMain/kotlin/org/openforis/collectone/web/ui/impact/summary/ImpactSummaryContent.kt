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
package org.openforis.collectone.web.ui.impact.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.web.domain.model.ImpactFormat
import org.openforis.collectone.web.domain.model.ImpactSummary
import org.openforis.collectone.web.domain.model.ImpactSummaryScope
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_impact_detail_covering
import org.openforis.collectone.web.resources.wizard_impact_duplicates_counted_once
import org.openforis.collectone.web.resources.wizard_impact_how_data_was_used
import org.openforis.collectone.web.resources.wizard_impact_map_features
import org.openforis.collectone.web.resources.wizard_impact_no_plot_mapped_twice
import org.openforis.collectone.web.resources.wizard_impact_own_indicators
import org.openforis.collectone.web.resources.wizard_impact_own_indicators_supporting
import org.openforis.collectone.web.resources.wizard_impact_plots_and_map_features
import org.openforis.collectone.web.resources.wizard_impact_producers_registered
import org.openforis.collectone.web.resources.wizard_impact_producers_registered_detail
import org.openforis.collectone.web.resources.wizard_impact_suggested_indicators
import org.openforis.collectone.web.resources.wizard_impact_suggested_indicators_supporting
import org.openforis.collectone.web.resources.wizard_impact_unique_hectares_mapped
import org.openforis.collectone.web.resources.wizard_impact_unique_hectares_mapped_detail
import org.openforis.collectone.web.resources.wizard_impact_your_indicators
import org.openforis.collectone.web.resources.wizard_impact_your_indicators_supporting
import org.openforis.collectone.web.ui.text.activityLabelRes
import org.openforis.collectone.web.ui.text.impactMeasurementText
import org.openforis.collectone.web.ui.text.resolve

internal val ImpactContentMaxWidth = 1040.dp

/** Everything in [summary], from totals to how the data was used and what couldn't be counted. */
@Composable
internal fun ImpactSummaryContent(summary: ImpactSummary) {
  Column(
    modifier = Modifier.widthIn(max = ImpactContentMaxWidth),
    verticalArrangement = Arrangement.spacedBy(28.dp),
  ) {
    if (summary.isBelowPublicationThreshold) {
      BelowThresholdCard()
      return@Column
    }
    if (summary.hints.isNotEmpty()) HintsCard(summary)
    Totals(summary)
    summary.goals.forEach { goal ->
      ImpactSection(goal.title.resolve()) { IndicatorRow(goal.indicators) }
    }
    if (summary.ownIndicators.isNotEmpty()) OwnIndicatorsSection(summary)
    if (summary.suggestedIndicators.isNotEmpty()) SuggestedIndicatorsSection(summary)
    DataUsageSection(summary)
    if (summary.scope == ImpactSummaryScope.GLOBAL) GlobalPrivacy(summary)
    if (summary.diagnostics.isNotEmpty()) Diagnostics(summary)
  }
}

@Composable
private fun OwnIndicatorsSection(summary: ImpactSummary) {
  ImpactSection(
    stringResource(
      if (summary.isPublished) Res.string.wizard_impact_own_indicators
      else Res.string.wizard_impact_your_indicators
    ),
    stringResource(
      if (summary.isPublished) Res.string.wizard_impact_own_indicators_supporting
      else Res.string.wizard_impact_your_indicators_supporting
    ),
  ) {
    IndicatorRow(summary.ownIndicators)
  }
}

@Composable
private fun SuggestedIndicatorsSection(summary: ImpactSummary) {
  ImpactSection(
    stringResource(Res.string.wizard_impact_suggested_indicators),
    stringResource(Res.string.wizard_impact_suggested_indicators_supporting),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      summary.suggestedIndicators.forEach { group ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "${group.goalTitle.resolve()} · ${group.organizationName}",
            style = MaterialTheme.typography.titleSmall,
          )
          IndicatorRow(group.indicators)
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DataUsageSection(summary: ImpactSummary) {
  ImpactSection(stringResource(Res.string.wizard_impact_how_data_was_used)) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      summary.activity.forEach { item ->
        StatCard(
          label = stringResource(item.type.activityLabelRes),
          value = ImpactFormat.count(item.count),
          detail =
            if (item.featureCount > 0) {
              stringResource(
                Res.string.wizard_impact_detail_covering,
                mapFeatures(item.featureCount),
              )
            } else {
              null
            },
          modifier = Modifier.width(200.dp),
        )
      }
    }
    Spacer(Modifier.height(12.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutcomesCard(summary)
      AttributionCard(summary)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Totals(summary: ImpactSummary) {
  val features = summary.features
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    StatCard(
      label = stringResource(Res.string.wizard_impact_unique_hectares_mapped),
      value = impactMeasurementText(ImpactFormat.hectares(features.areaHa)).resolve(),
      detail = stringResource(Res.string.wizard_impact_unique_hectares_mapped_detail),
      emphasized = true,
      modifier = Modifier.width(240.dp),
    )
    StatCard(
      label = stringResource(Res.string.wizard_impact_plots_and_map_features),
      value = ImpactFormat.count(features.uniqueCount),
      detail =
        if (features.duplicateCount > 0) {
          pluralStringResource(
            Res.plurals.wizard_impact_duplicates_counted_once,
            features.duplicateCount.toQuantity(),
            ImpactFormat.count(features.duplicateCount),
          )
        } else {
          stringResource(Res.string.wizard_impact_no_plot_mapped_twice)
        },
      emphasized = true,
      modifier = Modifier.width(240.dp),
    )
    summary.producerCount?.let { producers ->
      StatCard(
        label = stringResource(Res.string.wizard_impact_producers_registered),
        value = ImpactFormat.count(producers),
        detail = stringResource(Res.string.wizard_impact_producers_registered_detail),
        emphasized = true,
        modifier = Modifier.width(240.dp),
      )
    }
  }
}

@Composable
internal fun ImpactSection(
  title: String,
  supporting: String? = null,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Column {
      Text(title, style = MaterialTheme.typography.titleLarge)
      supporting?.let {
        Text(
          it,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    content()
  }
}

/** "N map features", for [count]. */
@Composable
private fun mapFeatures(count: Long): String =
  pluralStringResource(
    Res.plurals.wizard_impact_map_features,
    count.toQuantity(),
    ImpactFormat.count(count),
  )

internal fun Long.toQuantity(): Int = coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
