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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.max
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.whisp.WhispAnalysis
import org.openforis.collectone.v2.app.domain.model.whisp.WhispBeforeAfterComparison
import org.openforis.collectone.v2.app.domain.model.whisp.WhispIndicator
import org.openforis.collectone.v2.app.domain.model.whisp.WhispMetric
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_risk_after_2020
import org.openforis.collectone.v2.app.resources.app_risk_before_2020
import org.openforis.collectone.v2.app.resources.app_risk_no_nonzero_layers
import org.openforis.collectone.v2.core.forms.ui.controls.Surface

@Composable
internal fun WhispBeforeAfterSection(
  comparisons: List<WhispBeforeAfterComparison>,
  analysis: WhispAnalysis,
) {
  val maxVal =
    if (analysis.isPercentUnit) 100.0
    else
      comparisons.maxOfOrNull { max(it.before2020 ?: 0.0, it.after2020 ?: 0.0) }?.coerceAtLeast(1.0)
        ?: 1.0

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    comparisons.forEach { item ->
      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = item.label,
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.onSurface,
        )
        item.before2020?.let { before ->
          ProportionBarRow(
            label = stringResource(Res.string.app_risk_before_2020),
            valueText = analysis.formatMetricValue(before),
            fraction = (before / maxVal).toFloat().coerceIn(0f, 1f),
            barColor = MaterialTheme.colorScheme.secondary,
          )
        }
        item.after2020?.let { after ->
          ProportionBarRow(
            label = stringResource(Res.string.app_risk_after_2020),
            valueText = analysis.formatMetricValue(after),
            fraction = (after / maxVal).toFloat().coerceIn(0f, 1f),
            barColor = if (after > 0.0) RiskHighColor else MaterialTheme.colorScheme.outlineVariant,
          )
        }
      }
    }
  }
}

@Composable
internal fun WhispIndicatorRow(indicator: WhispIndicator) {
  val chipBg =
    when (indicator.isFlagged) {
      true -> RiskMoreInfoColor.copy(alpha = 0.16f)
      false -> RiskLowColor.copy(alpha = 0.14f)
      null -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
  val chipFg =
    when (indicator.isFlagged) {
      true -> RiskMoreInfoColor
      false -> RiskLowColor
      null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = indicator.label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    Surface(shape = MaterialTheme.shapes.extraSmall, color = chipBg, contentColor = chipFg) {
      Text(
        text = indicator.rawValue.replaceFirstChar { it.uppercaseChar() },
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
      )
    }
  }
}

@Composable
internal fun WhispMetricBarsSection(metrics: List<WhispMetric>, analysis: WhispAnalysis) {
  val active = metrics.filter { (it.numericValue ?: 1.0) > 0.0 }
  if (active.isEmpty()) {
    Text(
      text = stringResource(Res.string.app_risk_no_nonzero_layers),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  val maxVal =
    if (analysis.isPercentUnit) 100.0
    else active.mapNotNull { it.numericValue }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    active.forEach { metric ->
      val num = metric.numericValue
      if (num != null) {
        ProportionBarRow(
          label = metric.label,
          valueText = analysis.formatMetricValue(num),
          fraction = (num / maxVal).toFloat().coerceIn(0f, 1f),
          barColor = MaterialTheme.colorScheme.primary,
        )
      } else {
        RiskKeyValueRow(metric.label, metric.rawValue)
      }
    }
  }
}

@Composable
private fun ProportionBarRow(
  label: String,
  valueText: String,
  fraction: Float,
  barColor: Color,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      Text(
        text = valueText,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(6.dp)
          .clip(MaterialTheme.shapes.extraSmall)
          .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
      if (fraction > 0f) {
        Box(
          modifier =
            Modifier.fillMaxHeight()
              .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
              .clip(MaterialTheme.shapes.extraSmall)
              .background(barColor)
        )
      }
    }
  }
}
