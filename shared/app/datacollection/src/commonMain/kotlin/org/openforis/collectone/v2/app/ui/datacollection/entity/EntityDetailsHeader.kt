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
package org.openforis.collectone.v2.app.ui.datacollection.entity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CollapseContent
import androidx.compose.material3.Icon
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
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MapLayerItem
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_back_to_all_map_features
import org.openforis.collectone.v2.app.resources.app_close_details
import org.openforis.collectone.v2.app.resources.app_collapse_details
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton

/**
 * Header of an entity's details surface: optional back button, layer marker (the entity's [layer]
 * color and icon, or its geometry icon when [layer] is `null`), label, status chip with an optional
 * [statusAccessory] next to it, optional [trailingActions], an optional collapse button, and an
 * optional close button (rendered only when [onClose] is non-null).
 * - [showStatus]: whether to show the status row (status chip and [statusAccessory]) under the
 *   label. The web details card turns it off and shows a compact status chip in its `Data` tab
 *   body.
 */
@Composable
fun EntityDetailsHeader(
  entity: GeospatialEntityItem,
  onClose: (() -> Unit)?,
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
  backContentDescription: String = stringResource(Res.string.app_back_to_all_map_features),
  onCollapse: (() -> Unit)? = null,
  showStatus: Boolean = true,
  statusAccessory: @Composable () -> Unit = {},
  trailingActions: @Composable () -> Unit = {},
  layer: MapLayerItem? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (onBack != null) {
      IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = backContentDescription,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    if (layer != null) {
      EntityLayerMarker(entity = entity, layer = layer, size = 24.dp)
    } else {
      EntityGeometryIcon(entity = entity, size = 22.dp)
    }
    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = entity.displayTitle,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (showStatus) {
          statusAccessory()
        }
      }
      if (showStatus && entity.hasWorkflowStatus) {
        Row(
          modifier = Modifier.padding(top = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          EntityStatusChip(entity = entity)
        }
      }
    }
    trailingActions()
    if (onCollapse != null) {
      IconButton(onClick = onCollapse, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = Icons.Outlined.CollapseContent,
          contentDescription = stringResource(Res.string.app_collapse_details),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(22.dp),
        )
      }
    }
    if (onClose != null) {
      IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(Res.string.app_close_details),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}
