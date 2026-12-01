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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_time_series_chart_balloon_dismiss
import org.openforis.collectone.v2.web.resources.web_time_series_chart_balloon_hint

/** Test tag of the floating helper balloon over the time series chart. */
internal const val TIME_SERIES_CHART_HINT_BALLOON_TAG = "time-series-chart-hint-balloon"

/**
 * Floating callout balloon shown over the chart before any date is selected, prompting the user to
 * click a point on the time series to inspect satellite imagery and values for that date.
 */
@Composable
internal fun ChartHintBalloon(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
  val containerColor = MaterialTheme.colorScheme.primaryContainer
  val borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier.testTag(TIME_SERIES_CHART_HINT_BALLOON_TAG),
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = containerColor,
      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      shadowElevation = 4.dp,
      border = BorderStroke(1.dp, borderColor),
    ) {
      Row(
        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.TouchApp,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = stringResource(Res.string.web_time_series_chart_balloon_hint),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.web_time_series_chart_balloon_dismiss),
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
    Canvas(modifier = Modifier.offset(y = (-1).dp).size(width = 14.dp, height = 7.dp)) {
      val fillPath =
        Path().apply {
          moveTo(0f, 0f)
          lineTo(size.width, 0f)
          lineTo(size.width / 2f, size.height)
          close()
        }
      drawPath(fillPath, color = containerColor)
      val borderPath =
        Path().apply {
          moveTo(0f, 0f)
          lineTo(size.width / 2f, size.height)
          lineTo(size.width, 0f)
        }
      drawPath(borderPath, color = borderColor, style = Stroke(width = 1.dp.toPx()))
    }
  }
}
