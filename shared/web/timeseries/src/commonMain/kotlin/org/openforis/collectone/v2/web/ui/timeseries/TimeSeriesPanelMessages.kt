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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.ui.common.EARTH_ENGINE_PANEL_BADGE_TAG
import org.openforis.collectone.v2.app.ui.common.PoweredByEarthEngineBadge
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_time_series_error_busy
import org.openforis.collectone.v2.web.resources.web_time_series_error_denied
import org.openforis.collectone.v2.web.resources.web_time_series_error_not_uploaded
import org.openforis.collectone.v2.web.resources.web_time_series_error_other
import org.openforis.collectone.v2.web.resources.web_time_series_error_timeout
import org.openforis.collectone.v2.web.resources.web_time_series_error_unavailable
import org.openforis.collectone.v2.web.resources.web_time_series_error_unsupported
import org.openforis.collectone.v2.web.resources.web_time_series_retry

@Composable
internal fun FailureMessage(
  failure: Loadable.Failed,
  actions: TimeSeriesActions,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    val message = stringResource(errorMessage(failure.reason))
    Text(
      text =
        if (failure.reason == TimeSeriesError.UNSUPPORTED_PLOT && failure.detail != null) {
          "$message ${failure.detail}"
        } else {
          message
        },
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    if (
      failure.reason != TimeSeriesError.DENIED && failure.reason != TimeSeriesError.UNSUPPORTED_PLOT
    ) {
      TextButton(onClick = actions::retry) {
        Text(stringResource(Res.string.web_time_series_retry))
      }
    }
  }
}

@Composable
internal fun PanelMessageWithAttribution(text: String) {
  Column(modifier = Modifier.fillMaxSize()) {
    PanelMessage(text = text, modifier = Modifier.fillMaxWidth().weight(1f))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
      PoweredByEarthEngineBadge(modifier = Modifier.testTag(EARTH_ENGINE_PANEL_BADGE_TAG))
    }
  }
}

@Composable
internal fun PanelMessage(text: String, modifier: Modifier = Modifier) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

private fun errorMessage(reason: TimeSeriesError): StringResource =
  when (reason) {
    TimeSeriesError.NOT_UPLOADED -> Res.string.web_time_series_error_not_uploaded
    TimeSeriesError.UNSUPPORTED_PLOT -> Res.string.web_time_series_error_unsupported
    TimeSeriesError.BUSY -> Res.string.web_time_series_error_busy
    TimeSeriesError.TIMEOUT -> Res.string.web_time_series_error_timeout
    TimeSeriesError.UNAVAILABLE -> Res.string.web_time_series_error_unavailable
    TimeSeriesError.DENIED -> Res.string.web_time_series_error_denied
    TimeSeriesError.OTHER -> Res.string.web_time_series_error_other
  }
