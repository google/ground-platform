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

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.DataSize
import org.openforis.collectone.v2.app.domain.model.OfflineImageryType
import org.openforis.collectone.v2.app.domain.model.OfflineMapArea
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.core.forms.ui.AlertDialogOverlay
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.mobile.resources.Res
import org.openforis.collectone.v2.mobile.resources.mobile_cancel
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_remove_area
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_remove_area_body
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_remove_area_title
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_remove_layer_body
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_remove_satellite
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_remove_satellite_title
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_remove_terrain
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_remove_terrain_title

/** "Remove satellite" or "Remove terrain". */
internal val OfflineImageryType.removeLabelRes: StringResource
  get() =
    when (this) {
      OfflineImageryType.SATELLITE -> Res.string.mobile_offline_maps_remove_satellite
      OfflineImageryType.TERRAIN -> Res.string.mobile_offline_maps_remove_terrain
    }

@Composable
internal fun RemoveAreaDialog(area: OfflineMapArea, actions: OfflineMapsActions) {
  RemovalDialog(
    title = stringResource(Res.string.mobile_offline_maps_remove_area_title),
    body =
      stringResource(
        Res.string.mobile_offline_maps_remove_area_body,
        offlineAreaNameText(area.name).resolve(),
        area.totalSize.toUiText().resolve(),
      ),
    confirm = stringResource(Res.string.mobile_offline_maps_remove_area),
    actions = actions,
  )
}

@Composable
internal fun RemoveLayerDialog(
  area: OfflineMapArea,
  type: OfflineImageryType,
  actions: OfflineMapsActions,
) {
  val layer = area.layer(type) ?: return
  RemovalDialog(
    title =
      stringResource(
        when (type) {
          OfflineImageryType.SATELLITE -> Res.string.mobile_offline_maps_remove_satellite_title
          OfflineImageryType.TERRAIN -> Res.string.mobile_offline_maps_remove_terrain_title
        },
        offlineAreaNameText(area.name).resolve(),
      ),
    body =
      stringResource(
        Res.string.mobile_offline_maps_remove_layer_body,
        (layer.size ?: DataSize.ZERO).toUiText().resolve(),
      ),
    confirm = stringResource(type.removeLabelRes),
    actions = actions,
  )
}

/** Asks before removing an area or a layer: [title], [body], and the [confirm] button. */
@Composable
private fun RemovalDialog(
  title: String,
  body: String,
  confirm: String,
  actions: OfflineMapsActions,
) {
  AlertDialogOverlay(
    onDismissRequest = actions::dismissRemoval,
    title = { Text(text = title, style = MaterialTheme.typography.titleMedium) },
    text = {
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    confirmButton = {
      Button(
        onClick = actions::confirmRemoval,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
      ) {
        Text(confirm)
      }
    },
    dismissButton = {
      OutlinedButton(onClick = actions::dismissRemoval) {
        Text(stringResource(Res.string.mobile_cancel))
      }
    },
  )
}
