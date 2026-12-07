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
package org.openforis.collectone.app.ui.datacollection.whisp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.whisp.WhispYearlyCategory
import org.openforis.collectone.app.domain.model.whisp.WhispYearlySeries
import org.openforis.collectone.core.forms.ui.AppAccentColors
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.clickable

/** Distinct, colorblind-conscious palette for overlaid Whisp yearly series. */
internal val WhispChartPalette =
  listOf(
    AppAccentColors.AlertRed, // Forest loss red
    AppAccentColors.DeepPurple, // Deforestation purple
    AppAccentColors.DegradationOrange, // Degradation / fire orange
    AppAccentColors.Teal, // Radar alerts teal
    AppAccentColors.OpticalBlue, // Optical alerts blue
    AppAccentColors.SettlementOrange, // Fire vermilion
    AppAccentColors.Indigo, // Indigo
    AppAccentColors.BlueSlate, // Slate
  )

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WhispChartLegend(
  allSeries: List<WhispYearlySeries>,
  seriesColors: Map<String, Color>,
  hiddenKeys: Set<String>,
  onToggleSeries: (String) -> Unit,
) {
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    allSeries.forEach { series ->
      val color = seriesColors[series.key] ?: WhispChartPalette.first()
      WhispChartLegendChip(
        label = series.label,
        color = color,
        isEnabled = series.key !in hiddenKeys,
        onClick = { onToggleSeries(series.key) },
      )
    }
  }
}

@Composable
private fun WhispChartLegendChip(
  label: String,
  color: Color,
  isEnabled: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.extraSmall,
    color =
      if (isEnabled) color.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
    modifier = Modifier.clip(MaterialTheme.shapes.extraSmall).clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Box(
        modifier =
          Modifier.size(8.dp)
            .background(
              if (isEnabled) color else MaterialTheme.colorScheme.outline,
              CircleShape,
            )
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color =
          if (isEnabled) MaterialTheme.colorScheme.onSurface
          else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

internal fun colorForSeries(series: WhispYearlySeries, index: Int): Color =
  when (series.category) {
    WhispYearlyCategory.FOREST_LOSS ->
      if (index % 2 == 0) WhispChartPalette[0] else WhispChartPalette[1]
    WhispYearlyCategory.DEGRADATION_AND_ALERTS -> WhispChartPalette[2 + (index % 3)]
    WhispYearlyCategory.FIRE -> WhispChartPalette[5]
    WhispYearlyCategory.OTHER -> WhispChartPalette[index % WhispChartPalette.size]
  }
