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
package org.openforis.collectone.v2.web.ui.timeseries

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.SurveyAreaGeometry
import org.openforis.collectone.v2.app.domain.model.editor.formatFixed
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_time_series_area
import org.openforis.collectone.v2.web.resources.web_time_series_band_picker
import org.openforis.collectone.v2.web.resources.web_time_series_elevation
import org.openforis.collectone.v2.web.resources.web_time_series_elevation_range
import org.openforis.collectone.v2.web.resources.web_time_series_population
import org.openforis.collectone.v2.web.resources.web_time_series_population_density
import org.openforis.collectone.v2.web.resources.web_time_series_source_picker

@Composable
internal fun PlotSummaryRow(
  plot: TimeSeriesPlot,
  statistics: Loadable<PlotStatistics>,
  uiState: TimeSeriesUiState,
  actions: TimeSeriesActions,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = plot.label,
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.widthIn(max = 220.dp),
    )
    val facts = buildList {
      if (plot.geometryType == GeometryType.POLYGON) {
        add(stringResource(Res.string.web_time_series_area, formatHectares(plot.areaHectares)))
      }
      val loaded = (statistics as? Loadable.Loaded)?.value
      if (loaded != null) {
        elevationText(loaded)?.let(::add)
        populationText(loaded)?.let(::add)
      }
    }
    Text(
      text = facts.joinToString("  ·  "),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (statistics == Loadable.Loading) {
      CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
    }
    SeriesPickers(uiState, actions)
  }
}

/** The imagery source and band menus; the band's color is also its chart's. */
@Composable
private fun SeriesPickers(uiState: TimeSeriesUiState, actions: TimeSeriesActions) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    TimeSeriesPicker(
      title = stringResource(Res.string.web_time_series_source_picker),
      options =
        TimeSeriesUiState.SOURCES.map { source ->
          val style = TimeSeriesStyles.source(source)
          PickerOption(
            value = source,
            label = stringResource(style.name),
            detail = stringResource(style.detail),
            icon = style.icon,
            color = style.color.current(),
          )
        },
      selected = uiState.source,
      onSelect = actions::selectSource,
    )
    var previousGroup: BandGroup? = null
    TimeSeriesPicker(
      title = stringResource(Res.string.web_time_series_band_picker),
      options =
        uiState.bands.map { band ->
          val style = TimeSeriesStyles.band(band)
          val heading =
            if (style.group != previousGroup) stringResource(style.group.heading) else null
          previousGroup = style.group
          PickerOption(
            value = band,
            label = bandLabel(band),
            detail = style.detail?.let { stringResource(it) }.orEmpty(),
            icon = style.icon,
            color = style.color.current(),
            sectionHeading = heading,
          )
        },
      selected = uiState.band,
      onSelect = actions::selectBand,
    )
  }
}

@Composable
private fun elevationText(statistics: PlotStatistics): String? {
  val min = statistics.elevationMinMeters ?: return null
  val max = statistics.elevationMaxMeters ?: min
  val minText = formatFixed(min, 0)
  val maxText = formatFixed(max, 0)
  return if (minText == maxText) {
    stringResource(Res.string.web_time_series_elevation, minText)
  } else {
    stringResource(Res.string.web_time_series_elevation_range, minText, maxText)
  }
}

@Composable
private fun populationText(statistics: PlotStatistics): String? {
  val density = statistics.populationDensityPerKm2 ?: return null
  val densityText = SurveyAreaGeometry.groupThousands(kotlin.math.round(density).toLong())
  val population = statistics.population
  return if (population == null) {
    stringResource(
      Res.string.web_time_series_population_density,
      densityText,
      statistics.populationYear,
    )
  } else {
    stringResource(
      Res.string.web_time_series_population,
      SurveyAreaGeometry.groupThousands(kotlin.math.round(population).toLong()),
      densityText,
      statistics.populationYear,
    )
  }
}

private fun formatHectares(hectares: Double): String =
  if (hectares < 10) formatFixed(hectares, 2)
  else SurveyAreaGeometry.groupThousands(kotlin.math.round(hectares).toLong())
