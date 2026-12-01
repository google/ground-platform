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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.ui.common.FlatFilterChip
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.domain.model.SceneStretch
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_time_series_scene_clear
import org.openforis.collectone.v2.web.resources.web_time_series_scene_failed
import org.openforis.collectone.v2.web.resources.web_time_series_scene_loading
import org.openforis.collectone.v2.web.resources.web_time_series_stretch_nir_swir_red
import org.openforis.collectone.v2.web.resources.web_time_series_stretch_sar
import org.openforis.collectone.v2.web.resources.web_time_series_stretch_swir_nir_red
import org.openforis.collectone.v2.web.resources.web_time_series_stretch_true_color

/**
 * Floating banner over the map while a historical scene is shown: its satellite and date, the band
 * combination, and a button to remove it. When the map is too narrow for the whole banner, the
 * scene and band combinations scroll sideways between the pin and the close button, which stay in
 * view.
 */
@Composable
fun PinnedSceneBanner(
  pinnedScene: PinnedScene,
  actions: TimeSeriesActions,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shadowElevation = 4.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.PushPin,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Row(
        modifier = Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "${pinnedScene.observation.platformLabel} · ${pinnedScene.observation.date}",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        )
        when (val tiles = pinnedScene.tiles) {
          Loadable.Loading,
          Loadable.Idle -> {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            Text(
              text = stringResource(Res.string.web_time_series_scene_loading),
              style = MaterialTheme.typography.bodySmall,
            )
          }
          is Loadable.Failed ->
            Text(
              text = stringResource(Res.string.web_time_series_scene_failed),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          is Loadable.Loaded -> Unit
        }
        if (pinnedScene.stretches.size > 1) {
          pinnedScene.stretches.forEach { stretch ->
            FlatFilterChip(
              selected = stretch == pinnedScene.stretch,
              onClick = { actions.selectStretch(stretch) },
              label = { Text(stringResource(stretchLabel(stretch))) },
            )
          }
        }
      }
      IconButton(onClick = actions::clearPinnedScene, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(Res.string.web_time_series_scene_clear),
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

private fun stretchLabel(stretch: SceneStretch): StringResource =
  when (stretch) {
    SceneStretch.SWIR_NIR_RED -> Res.string.web_time_series_stretch_swir_nir_red
    SceneStretch.NIR_SWIR_RED -> Res.string.web_time_series_stretch_nir_swir_red
    SceneStretch.SAR_VV_VH_RATIO -> Res.string.web_time_series_stretch_sar
    SceneStretch.TRUE_COLOR -> Res.string.web_time_series_stretch_true_color
  }
