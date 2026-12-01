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
package org.openforis.collectone.v2.mobile.ui.offlinemaps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.OfflineAreaLayer
import org.openforis.collectone.v2.app.domain.model.OfflineAreaLayerStatus
import org.openforis.collectone.v2.app.domain.model.OfflineImageryType
import org.openforis.collectone.v2.app.domain.model.OfflineMapArea
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.app.ui.text.mediumDateText
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.mobile.resources.Res
import org.openforis.collectone.v2.mobile.resources.mobile_cancel
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_area_options
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_area_summary
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_layer_failed
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_layer_options
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_layer_paused
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_layer_percent
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_remove_area
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_show_on_map
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_simulated_label
import org.openforis.collectone.v2.mobile.resources.mobile_resume
import org.openforis.collectone.v2.mobile.resources.mobile_try_again

/** A saved area: its name, when it was saved, what it takes, and a row per layer. */
@Composable
internal fun OfflineAreaCard(
  area: OfflineMapArea,
  isSimulated: Boolean,
  actions: OfflineMapsActions,
  onShowOnMap: () -> Unit,
) {
  val name = offlineAreaNameText(area.name).resolve()
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text =
            stringResource(
              Res.string.mobile_offline_maps_area_summary,
              mediumDateText(area.createdAt.toLocalDateTime(TimeZone.currentSystemDefault()).date)
                .resolve(),
              area.totalSize.toUiText().resolve(),
            ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (isSimulated) SimulatedLabel()
      OverflowMenu(
        contentDescription = stringResource(Res.string.mobile_offline_maps_area_options, name),
        items =
          listOf(
            Res.string.mobile_offline_maps_show_on_map to onShowOnMap,
            Res.string.mobile_offline_maps_remove_area to { actions.promptRemoveArea(area.id) },
          ),
      )
    }
    HorizontalDivider(
      modifier = Modifier.padding(top = 8.dp),
      color = MaterialTheme.colorScheme.outlineVariant,
    )
    area.layers.forEach { layer -> OfflineLayerRow(area.id, layer, actions) }
  }
}

/** One imagery layer of a saved area: its size, its progress, or why it stopped. */
@Composable
private fun OfflineLayerRow(areaId: String, layer: OfflineAreaLayer, actions: OfflineMapsActions) {
  val typeLabel = stringResource(layer.type.labelRes)
  Column(
    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp)
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector =
          when (layer.type) {
            OfflineImageryType.SATELLITE -> Icons.Outlined.SatelliteAlt
            OfflineImageryType.TERRAIN -> Icons.Outlined.Terrain
          },
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = typeLabel,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 12.dp).weight(1f),
      )
      LayerStatus(layer)
      when (layer.status) {
        OfflineAreaLayerStatus.SAVING ->
          TextButton(onClick = { actions.cancelLayer(areaId, layer.type) }) {
            Text(stringResource(Res.string.mobile_cancel))
          }
        OfflineAreaLayerStatus.PAUSED ->
          TextButton(onClick = { actions.resumeLayer(areaId, layer.type) }) {
            Text(stringResource(Res.string.mobile_resume))
          }
        OfflineAreaLayerStatus.FAILED ->
          TextButton(onClick = { actions.resumeLayer(areaId, layer.type) }) {
            Text(stringResource(Res.string.mobile_try_again))
          }
        OfflineAreaLayerStatus.READY -> Unit
      }
      if (layer.status != OfflineAreaLayerStatus.SAVING) {
        OverflowMenu(
          contentDescription =
            stringResource(Res.string.mobile_offline_maps_layer_options, typeLabel),
          items =
            listOf(layer.type.removeLabelRes to { actions.promptRemoveLayer(areaId, layer.type) }),
        )
      }
    }
    if (layer.status == OfflineAreaLayerStatus.SAVING) {
      LinearProgressIndicator(
        progress = { layer.progress },
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 12.dp, bottom = 8.dp),
      )
    }
  }
}

/** A layer's size when saved, its percentage while saving, or Paused / Couldn't save. */
@Composable
private fun LayerStatus(layer: OfflineAreaLayer) {
  val (text, color) =
    when (layer.status) {
      OfflineAreaLayerStatus.READY ->
        (layer.size ?: layer.savedSize).toUiText().resolve() to
          MaterialTheme.colorScheme.onSurfaceVariant
      OfflineAreaLayerStatus.SAVING ->
        stringResource(
          Res.string.mobile_offline_maps_layer_percent,
          (layer.progress * 100).roundToInt(),
        ) to MaterialTheme.colorScheme.onSurfaceVariant
      OfflineAreaLayerStatus.PAUSED ->
        stringResource(Res.string.mobile_offline_maps_layer_paused) to
          MaterialTheme.colorScheme.onSurfaceVariant
      OfflineAreaLayerStatus.FAILED ->
        stringResource(Res.string.mobile_offline_maps_layer_failed) to
          MaterialTheme.colorScheme.error
    }
  Text(text = text, style = MaterialTheme.typography.labelLarge, color = color)
  if (layer.status == OfflineAreaLayerStatus.READY) Spacer(modifier = Modifier.width(4.dp))
}

/** The "Simulated" label of areas saved in the browser, where downloads are only simulated. */
@Composable
private fun SimulatedLabel() {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    shape = MaterialTheme.shapes.small,
  ) {
    Text(
      text = stringResource(Res.string.mobile_offline_maps_simulated_label),
      style = MaterialTheme.typography.labelSmall,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

/** A ⋮ button opening a menu of [items], each a label and what it does. */
@Composable
private fun OverflowMenu(
  contentDescription: String,
  items: List<Pair<StringResource, () -> Unit>>,
) {
  var expanded by remember { mutableStateOf(false) }
  IconButton(onClick = { expanded = true }) {
    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = contentDescription)
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      items.forEach { (label, onClick) ->
        DropdownMenuItem(
          text = { Text(stringResource(label)) },
          onClick = {
            expanded = false
            onClick()
          },
        )
      }
    }
  }
}
