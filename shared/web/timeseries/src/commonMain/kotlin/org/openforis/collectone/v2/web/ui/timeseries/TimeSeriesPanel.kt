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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.formatFixed
import org.openforis.collectone.v2.app.ui.common.EARTH_ENGINE_PANEL_BADGE_TAG
import org.openforis.collectone.v2.app.ui.common.PoweredByEarthEngineBadge
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_time_series_chart_description
import org.openforis.collectone.v2.web.resources.web_time_series_chart_hint
import org.openforis.collectone.v2.web.resources.web_time_series_loading
import org.openforis.collectone.v2.web.resources.web_time_series_no_observations
import org.openforis.collectone.v2.web.resources.web_time_series_observations
import org.openforis.collectone.v2.web.resources.web_time_series_select_feature
import org.openforis.collectone.v2.web.resources.web_time_series_selected
import org.openforis.collectone.v2.web.resources.web_time_series_unavailable
import org.openforis.collectone.v2.web.resources.web_time_series_unsupported

/**
 * Content of the dashboard's "Time series & imagery" tab (Collect Earth Online's Geo-Dash): the
 * selected map feature's area, elevation, and population, and a chart of one band's plot means over
 * time from Landsat, Sentinel-2, or Sentinel-1. Selecting an observation shows its scene on the map
 * ([PinnedSceneBanner]).
 */
@Composable
fun TimeSeriesPanel(
  uiState: TimeSeriesUiState,
  actions: TimeSeriesActions,
  modifier: Modifier = Modifier,
) {
  val plot = uiState.plot
  var isChartHintDismissed by remember { mutableStateOf(false) }
  LaunchedEffect(uiState.selectedIndex) {
    if (uiState.selectedIndex != null) isChartHintDismissed = true
  }
  Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
    when {
      !uiState.isAvailable ->
        PanelMessageWithAttribution(stringResource(Res.string.web_time_series_unavailable))
      plot == null ->
        PanelMessageWithAttribution(stringResource(Res.string.web_time_series_select_feature))
      !plot.isSupported ->
        PanelMessageWithAttribution(stringResource(Res.string.web_time_series_unsupported))
      else -> {
        PlotSummaryRow(plot = plot, statistics = uiState.statistics, uiState = uiState, actions)
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
          SeriesContent(
            uiState = uiState,
            actions = actions,
            showHintBalloon = !isChartHintDismissed && uiState.selectedIndex == null,
            onDismissHintBalloon = { isChartHintDismissed = true },
            modifier = Modifier.fillMaxSize(),
          )
        }
        SelectionFooter(uiState)
      }
    }
  }
}

@Composable
private fun SeriesContent(
  uiState: TimeSeriesUiState,
  actions: TimeSeriesActions,
  showHintBalloon: Boolean,
  onDismissHintBalloon: () -> Unit,
  modifier: Modifier = Modifier,
) {
  when (val series = uiState.series) {
    Loadable.Idle,
    Loadable.Loading ->
      Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
          text = stringResource(Res.string.web_time_series_loading),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    is Loadable.Failed -> FailureMessage(series, actions, modifier)
    is Loadable.Loaded -> {
      val values = series.value.values(uiState.band)
      val count = series.value.validCount(uiState.band)
      val label = bandLabel(uiState.band)
      if (count == 0) {
        PanelMessage(stringResource(Res.string.web_time_series_no_observations, label), modifier)
      } else {
        Box(modifier = modifier) {
          TimeSeriesChart(
            timesMs = series.value.timesMs,
            values = values,
            selectedIndex = uiState.selectedIndex,
            onSelect = actions::selectObservation,
            onStep = actions::stepObservation,
            onClear = actions::clearPinnedScene,
            color = TimeSeriesStyles.band(uiState.band).color.current(),
            contentDescription =
              stringResource(Res.string.web_time_series_chart_description, label, count),
            modifier = Modifier.fillMaxSize().padding(vertical = 4.dp),
          )
          AnimatedVisibility(
            visible = showHintBalloon,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier =
              Modifier.align(Alignment.TopCenter).padding(top = 12.dp, start = 52.dp, end = 16.dp),
          ) {
            ChartHintBalloon(onDismiss = onDismissHintBalloon)
          }
        }
      }
    }
  }
}

@Composable
private fun SelectionFooter(uiState: TimeSeriesUiState) {
  val series = uiState.loadedSeries
  val selected = uiState.selectedObservation
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text =
        if (selected != null) {
          stringResource(
            Res.string.web_time_series_selected,
            selected.date,
            selected.platformLabel,
            bandLabel(uiState.band),
            formatFixed(selected.value, 3),
          )
        } else if (series != null) {
          stringResource(Res.string.web_time_series_chart_hint)
        } else {
          ""
        },
      style = MaterialTheme.typography.bodySmall,
      color =
        if (selected != null) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1.2f),
    )
    if (series != null) {
      Text(
        text =
          stringResource(
            Res.string.web_time_series_observations,
            series.validCount(uiState.band),
            series.windowLabel,
          ) + "  ·  " + series.attributions.joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.End,
        modifier = Modifier.weight(1f),
      )
    }
    PoweredByEarthEngineBadge(modifier = Modifier.testTag(EARTH_ENGINE_PANEL_BADGE_TAG))
  }
}
