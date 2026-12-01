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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.whisp.WhispAnalysis
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_risk_yearly_chart_cutoff_label
import org.openforis.collectone.v2.app.resources.app_risk_yearly_chart_no_activity
import org.openforis.collectone.v2.core.forms.ui.controls.Surface

/**
 * Multi-series overlaid annual disturbance, loss, and fire chart with a vertical 2020 EUDR cutoff
 * reference line and interactive legend chips to toggle individual categories.
 */
@Composable
internal fun WhispYearlyDisturbanceChart(analysis: WhispAnalysis) {
  val allSeries = analysis.chartSeries
  if (allSeries.isEmpty()) return

  if (!analysis.hasYearlyActivity) {
    WhispNoYearlyActivityNotice()
    return
  }

  var hiddenKeys by remember(analysis) { mutableStateOf(emptySet<String>()) }
  val visibleSeries = allSeries.filter { it.key !in hiddenKeys }.ifEmpty { allSeries }
  val seriesColors =
    remember(allSeries) {
      allSeries.mapIndexed { idx, s -> s.key to colorForSeries(s, idx) }.toMap()
    }
  val allYears =
    remember(allSeries) {
      allSeries.flatMap { s -> s.points.map { it.first } }.distinct().sorted()
    }
  val minYear = allYears.first()
  val maxYear = allYears.last()
  val yMax = niceAxisMax(visibleSeries.maxOfOrNull { it.maxValue } ?: 1.0, analysis.isPercentUnit)
  val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
  val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(modifier = Modifier.fillMaxWidth().height(144.dp)) {
        WhispChartYAxis(analysis = analysis, yMax = yMax, axisLabelColor = axisLabelColor)
        WhispChartCanvas(
          visibleSeries = visibleSeries,
          seriesColors = seriesColors,
          minYear = minYear,
          maxYear = maxYear,
          yMax = yMax,
          gridColor = gridColor,
          cutoffColor = RiskMoreInfoColor,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )
      }
      WhispChartXAxis(
        minYear = minYear,
        maxYear = maxYear,
        axisLabelColor = axisLabelColor,
        cutoffColor = RiskMoreInfoColor,
      )
      WhispChartLegend(
        allSeries = allSeries,
        seriesColors = seriesColors,
        hiddenKeys = hiddenKeys,
        onToggleSeries = { key ->
          hiddenKeys = toggleHiddenSeriesKey(hiddenKeys, key, totalSeriesCount = allSeries.size)
        },
      )
    }
  }
}

private fun toggleHiddenSeriesKey(
  hiddenKeys: Set<String>,
  key: String,
  totalSeriesCount: Int,
): Set<String> =
  if (key !in hiddenKeys) {
    if (totalSeriesCount - hiddenKeys.size > 1) hiddenKeys + key else hiddenKeys
  } else {
    hiddenKeys - key
  }

@Composable
private fun WhispNoYearlyActivityNotice() {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Text(
      text = stringResource(Res.string.app_risk_yearly_chart_no_activity),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.fillMaxWidth().padding(12.dp),
    )
  }
}

@Composable
private fun WhispChartYAxis(analysis: WhispAnalysis, yMax: Double, axisLabelColor: Color) {
  Column(
    modifier = Modifier.width(38.dp).fillMaxHeight().padding(end = 4.dp),
    verticalArrangement = Arrangement.SpaceBetween,
    horizontalAlignment = Alignment.End,
  ) {
    listOf(yMax, yMax / 2.0, 0.0).forEach { tick ->
      Text(
        text = analysis.formatMetricValue(tick),
        style = MaterialTheme.typography.labelSmall,
        color = axisLabelColor,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun WhispChartXAxis(
  minYear: Int,
  maxYear: Int,
  axisLabelColor: Color,
  cutoffColor: Color,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(start = 38.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = minYear.toString(),
      style = MaterialTheme.typography.labelSmall,
      color = axisLabelColor,
    )
    if (2020 in (minYear + 1) until maxYear) {
      Text(
        text = stringResource(Res.string.app_risk_yearly_chart_cutoff_label),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = cutoffColor,
      )
    }
    Text(
      text = maxYear.toString(),
      style = MaterialTheme.typography.labelSmall,
      color = axisLabelColor,
    )
  }
}

internal fun niceAxisMax(rawMax: Double, isPercent: Boolean): Double {
  if (rawMax <= 0.0) return if (isPercent) 10.0 else 1.0
  val target =
    when {
      rawMax <= 1.0 -> 1.0
      rawMax <= 5.0 -> ceil(rawMax)
      rawMax <= 20.0 -> ceil(rawMax / 5.0) * 5.0
      rawMax <= 50.0 -> ceil(rawMax / 10.0) * 10.0
      else -> ceil(rawMax / 25.0) * 25.0
    }
  return if (isPercent) target.coerceAtMost(100.0) else target
}
