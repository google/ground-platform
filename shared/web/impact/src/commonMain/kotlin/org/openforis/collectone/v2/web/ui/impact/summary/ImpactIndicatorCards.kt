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
package org.openforis.collectone.v2.web.ui.impact.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.web.domain.model.ImpactAttributionLevel
import org.openforis.collectone.v2.web.domain.model.ImpactFormat
import org.openforis.collectone.v2.web.domain.model.ImpactIndicator
import org.openforis.collectone.v2.web.domain.model.ImpactSummary
import org.openforis.collectone.v2.web.domain.model.ImpactSummaryScope
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_impact_closed_not_answered_yet
import org.openforis.collectone.v2.web.resources.wizard_impact_closed_surveys_not_answered
import org.openforis.collectone.v2.web.resources.wizard_impact_global_purpose_by_level
import org.openforis.collectone.v2.web.resources.wizard_impact_how_directly_contributed
import org.openforis.collectone.v2.web.resources.wizard_impact_level_of_five
import org.openforis.collectone.v2.web.resources.wizard_impact_no_global_purpose_surveys
import org.openforis.collectone.v2.web.resources.wizard_impact_no_surveys
import org.openforis.collectone.v2.web.resources.wizard_impact_not_used_yet
import org.openforis.collectone.v2.web.resources.wizard_impact_outcome_yes
import org.openforis.collectone.v2.web.resources.wizard_impact_outcomes_empty
import org.openforis.collectone.v2.web.resources.wizard_impact_outcomes_empty_survey
import org.openforis.collectone.v2.web.resources.wizard_impact_surveys
import org.openforis.collectone.v2.web.resources.wizard_impact_what_happened_with_data
import org.openforis.collectone.v2.web.ui.text.explanationRes
import org.openforis.collectone.v2.web.ui.text.labelRes
import org.openforis.collectone.v2.web.ui.text.resolve

internal val IndicatorCardWidth = 320.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IndicatorRow(indicators: List<ImpactIndicator>) {
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    indicators.forEach { IndicatorCard(it) }
  }
}

@Composable
private fun IndicatorCard(indicator: ImpactIndicator) {
  OutlinedCard(modifier = Modifier.width(IndicatorCardWidth)) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        indicator.label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(indicator.valueText.resolve(), style = MaterialTheme.typography.headlineSmall)
      if (!indicator.detail.isBlank) {
        Text(
          indicator.detail.resolve(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (indicator.breakdown.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        indicator.breakdown.forEach { item ->
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
              Text(
                item.label,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              Text(
                item.valueText.resolve(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            LinearProgressIndicator(
              progress = { item.fraction.coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun StatCard(
  label: String,
  value: String,
  detail: String?,
  modifier: Modifier = Modifier,
  emphasized: Boolean = false,
) {
  ElevatedCard(
    modifier = modifier,
    colors =
      CardDefaults.elevatedCardColors(
        containerColor =
          if (emphasized) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainerLow
          }
      ),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(label, style = MaterialTheme.typography.labelLarge)
      Text(
        value,
        style =
          if (emphasized) {
            MaterialTheme.typography.headlineMedium
          } else {
            MaterialTheme.typography.headlineSmall
          },
      )
      detail?.let {
        Text(
          it,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
internal fun OutcomesCard(summary: ImpactSummary) {
  val outcomes = summary.outcomes
  OutlinedCard(modifier = Modifier.width(IndicatorCardWidth)) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        stringResource(Res.string.wizard_impact_what_happened_with_data),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (outcomes.isEmpty) {
        Text(
          stringResource(
            if (summary.scope == ImpactSummaryScope.SURVEY) {
              Res.string.wizard_impact_outcomes_empty_survey
            } else {
              Res.string.wizard_impact_outcomes_empty
            }
          ),
          style = MaterialTheme.typography.bodyMedium,
        )
      }
      val yes = stringResource(Res.string.wizard_impact_outcome_yes)
      outcomes.uses.forEach { (kind, count) ->
        LabeledCount(
          stringResource(kind.labelRes),
          if (summary.scope == ImpactSummaryScope.SURVEY) yes else ImpactFormat.count(count),
        )
      }
      if (outcomes.notYetCount > 0) {
        LabeledCount(
          stringResource(Res.string.wizard_impact_not_used_yet),
          if (summary.scope == ImpactSummaryScope.SURVEY) yes
          else ImpactFormat.count(outcomes.notYetCount),
        )
      }
      if (outcomes.unansweredCount > 0) {
        LabeledCount(
          stringResource(
            if (summary.scope == ImpactSummaryScope.SURVEY) {
              Res.string.wizard_impact_closed_not_answered_yet
            } else {
              Res.string.wizard_impact_closed_surveys_not_answered
            }
          ),
          if (summary.scope == ImpactSummaryScope.SURVEY) ""
          else ImpactFormat.count(outcomes.unansweredCount),
        )
      }
    }
  }
}

@Composable
internal fun LabeledCount(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    if (value.isNotBlank()) {
      Text(
        value,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
internal fun AttributionCard(summary: ImpactSummary) {
  val attribution = summary.attribution
  OutlinedCard(modifier = Modifier.width(IndicatorCardWidth)) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        stringResource(Res.string.wizard_impact_how_directly_contributed),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      val level = attribution.level
      if (level != null) {
        Text(
          "${stringResource(Res.string.wizard_impact_level_of_five, level.score.toString())} · " +
            stringResource(level.labelRes),
          style = MaterialTheme.typography.titleMedium,
        )
        LinearProgressIndicator(
          progress = { level.score / 5f },
          modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
        )
        Text(
          stringResource(level.explanationRes),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else if (attribution.distribution.isEmpty()) {
        Text(
          stringResource(
            if (summary.scope == ImpactSummaryScope.GLOBAL) {
              Res.string.wizard_impact_no_global_purpose_surveys
            } else {
              Res.string.wizard_impact_no_surveys
            }
          ),
          style = MaterialTheme.typography.bodyMedium,
        )
      } else {
        val total = attribution.distribution.values.sum()
        if (summary.scope == ImpactSummaryScope.GLOBAL) {
          Text(
            stringResource(Res.string.wizard_impact_global_purpose_by_level),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        ImpactAttributionLevel.entries.forEach { lvl ->
          val count = attribution.distribution[lvl] ?: 0
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
              Text(
                "${lvl.score} · ${stringResource(lvl.labelRes)}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              Text(
                pluralStringResource(
                  Res.plurals.wizard_impact_surveys,
                  count.toQuantity(),
                  ImpactFormat.count(count),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            LinearProgressIndicator(
              progress = { if (total > 0) count.toFloat() / total else 0f },
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            )
          }
        }
      }
    }
  }
}
