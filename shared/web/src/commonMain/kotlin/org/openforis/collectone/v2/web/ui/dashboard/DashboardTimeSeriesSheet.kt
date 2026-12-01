/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_time_series_close
import org.openforis.collectone.v2.web.resources.web_time_series_collapse
import org.openforis.collectone.v2.web.resources.web_time_series_expand
import org.openforis.collectone.v2.web.resources.web_time_series_open
import org.openforis.collectone.v2.web.resources.web_time_series_tab
import org.openforis.collectone.v2.web.ui.timeseries.TimeSeriesActions
import org.openforis.collectone.v2.web.ui.timeseries.TimeSeriesPanel
import org.openforis.collectone.v2.web.ui.timeseries.TimeSeriesUiState

/** Test tag of the dashboard's dedicated bottom time series sheet ([DashboardTimeSeriesSheet]). */
internal const val DASHBOARD_TIME_SERIES_SHEET_TAG = "dashboard-time-series-sheet"

/**
 * Dedicated bottom sheet for the selected map feature's "Time series & imagery" analysis, shown
 * when triggered from the right-hand place card or (initially collapsed) during data collection.
 */
@Composable
internal fun DashboardTimeSeriesSheet(
  timeSeries: TimeSeriesUiState,
  actions: TimeSeriesActions,
  isExpanded: Boolean,
  onToggleExpanded: () -> Unit,
  onClose: (() -> Unit)?,
  expandedHeight: Dp,
  modifier: Modifier = Modifier,
) {
  val expandedFraction by
    animateFloatAsState(
      targetValue = if (isExpanded) 1f else 0f,
      label = "timeSeriesExpandedFraction",
    )
  val sheetBodyHeight = expandedHeight * expandedFraction
  val isBodyShown = expandedFraction > 0f

  Surface(
    modifier = modifier.fillMaxWidth().testTag(DASHBOARD_TIME_SERIES_SHEET_TAG),
    shape =
      MaterialTheme.shapes.large.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)),
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shadowElevation = 6.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      DashboardTimeSeriesHeader(
        isExpanded = isExpanded,
        onToggleExpanded = onToggleExpanded,
        onClose = onClose,
      )
      if (isBodyShown) {
        Box(modifier = Modifier.fillMaxWidth().height(sheetBodyHeight).clipToBounds()) {
          Column(
            modifier =
              Modifier.wrapContentHeight(Alignment.Top, unbounded = true)
                .fillMaxWidth()
                .height(expandedHeight)
          ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
              TimeSeriesPanel(
                uiState = timeSeries,
                actions = actions,
                modifier = Modifier.fillMaxSize(),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DashboardTimeSeriesHeader(
  isExpanded: Boolean,
  onToggleExpanded: () -> Unit,
  onClose: (() -> Unit)?,
) {
  val headerModifier =
    if (onClose == null) {
      Modifier.fillMaxWidth()
        .height(DashboardTableTabsHeight)
        .clickable { onToggleExpanded() }
        .padding(start = 16.dp, end = 8.dp)
    } else {
      Modifier.fillMaxWidth().height(DashboardTableTabsHeight).padding(start = 16.dp, end = 8.dp)
    }
  Row(modifier = headerModifier, verticalAlignment = Alignment.CenterVertically) {
    Icon(
      imageVector = Icons.Outlined.Timeline,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text =
        stringResource(
          if (isExpanded) Res.string.web_time_series_tab else Res.string.web_time_series_open
        ),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (onClose != null) {
      IconButton(onClick = onClose) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(Res.string.web_time_series_close),
        )
      }
    } else {
      IconButton(onClick = onToggleExpanded) {
        Icon(
          imageVector =
            if (isExpanded) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowUp,
          contentDescription =
            stringResource(
              if (isExpanded) Res.string.web_time_series_collapse
              else Res.string.web_time_series_expand
            ),
        )
      }
    }
  }
}
