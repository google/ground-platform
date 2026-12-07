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
package org.openforis.collectone.app.ui.datacollection.searchablelist

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.TableRows
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.EntityDatasetFeaturesGroup
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_collapse_dataset
import org.openforis.collectone.app.resources.app_expand_dataset
import org.openforis.collectone.app.ui.datacollection.SearchableListActions
import org.openforis.collectone.app.ui.map.LayerVisibilityToggle
import org.openforis.collectone.app.ui.map.layerNameColor
import org.openforis.collectone.app.ui.text.mapLayerDisplayName
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.clickable

/**
 * Height shared by entity dataset header rows and map feature rows in the web dashboard's left-hand
 * panel list, so both kinds of rows have the same height.
 */
internal val SidePanelListRowHeight = 40.dp

/**
 * Header row of an entity dataset: its layer swatch in the web side panel (or a pin or table icon
 * without a layer), name, and layer visibility toggle (or its feature count without a layer). In
 * the web side panel clicking it selects the layer, the chevron left of the name collapses or
 * expands its map features (enabled when [canCollapse]), and the visibility toggle appears only
 * while the row is hovered or focused, or while the layer is hidden.
 */
@Composable
internal fun EntityDatasetHeaderRow(
  group: EntityDatasetFeaturesGroup,
  isLayerSelected: Boolean,
  isCollapsed: Boolean,
  canCollapse: Boolean,
  actions: SearchableListActions,
  isSidePanel: Boolean,
) {
  val layer = group.layer
  val datasetId = group.datasetId
  val headerInteractionSource = remember { MutableInteractionSource() }
  val isHeaderHovered by headerInteractionSource.collectIsHoveredAsState()
  var isHeaderFocused by remember { mutableStateOf(false) }
  Row(
    modifier =
      if (isSidePanel) {
        Modifier.fillMaxWidth()
          .height(SidePanelListRowHeight)
          .clip(MaterialTheme.shapes.small)
          .background(
            if (isLayerSelected) {
              MaterialTheme.colorScheme.secondaryContainer
            } else {
              Color.Transparent
            }
          )
          .hoverable(headerInteractionSource)
          .onFocusChanged { isHeaderFocused = it.hasFocus }
          .clickable { actions.selectLayer(datasetId) }
          .padding(start = 2.dp, end = 2.dp)
      } else {
        Modifier.fillMaxWidth().padding(vertical = 2.dp)
      },
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (isSidePanel) 6.dp else 8.dp),
    ) {
      val rawLabel = layer?.label?.ifBlank { null } ?: group.datasetName
      val datasetLabel = if (group.isMapLayer) mapLayerDisplayName(rawLabel) else rawLabel
      if (isSidePanel) {
        DatasetCollapseChevron(
          datasetLabel = datasetLabel,
          isCollapsed = isCollapsed,
          enabled = canCollapse,
          isLayerSelected = isLayerSelected,
          onClick = { actions.toggleListDatasetCollapsed(datasetId) },
        )
      }
      // The mobile sheet names a layer without its color swatch; its features carry the color.
      if (isSidePanel || layer == null) {
        DatasetSwatch(
          layer = layer,
          isMapLayer = group.isMapLayer,
          isLayerSelected = isLayerSelected,
        )
      }
      DatasetName(
        name = datasetLabel,
        isLayerSelected = isLayerSelected,
        isLayerVisible = layer?.isVisible ?: true,
        isSidePanel = isSidePanel,
      )
    }

    if (layer != null) {
      LayerVisibilityControl(
        isVisible = layer.isVisible,
        // Web: the eye toggle appears while the header row is hovered or focused, and stays
        // visible while the layer is hidden as a state indicator.
        isRevealed = !isSidePanel || isHeaderHovered || isHeaderFocused,
        onToggle = { actions.toggleLayerVisibility(layer.id) },
        isSidePanel = isSidePanel,
      )
    } else {
      TonalBadge(text = "${group.entities.size}", tone = BadgeTone.PRIMARY)
    }
  }
}

/**
 * A dataset's [name]: on one line in the web side panel, and slightly larger on mobile, where it
 * heads its features in a touch-sized list.
 */
@Composable
private fun DatasetName(
  name: String,
  isLayerSelected: Boolean,
  isLayerVisible: Boolean,
  isSidePanel: Boolean,
) {
  Text(
    text = name,
    style =
      if (isSidePanel) {
        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
      } else {
        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
      },
    color =
      if (isLayerSelected) {
        MaterialTheme.colorScheme.onSecondaryContainer
      } else {
        layerNameColor(isVisible = isLayerVisible)
      },
    maxLines = if (isSidePanel) 1 else Int.MAX_VALUE,
    overflow = TextOverflow.Ellipsis,
  )
}

/**
 * Web chevron left of a dataset's name that collapses or expands its map features, disabled (and
 * dimmed) unless [enabled].
 */
@Composable
private fun DatasetCollapseChevron(
  datasetLabel: String,
  isCollapsed: Boolean,
  enabled: Boolean,
  isLayerSelected: Boolean,
  onClick: () -> Unit,
) {
  IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(24.dp)) {
    Icon(
      imageVector =
        if (isCollapsed) {
          Icons.AutoMirrored.Outlined.KeyboardArrowRight
        } else {
          Icons.Outlined.KeyboardArrowDown
        },
      contentDescription =
        stringResource(
          if (isCollapsed) Res.string.app_expand_dataset else Res.string.app_collapse_dataset,
          datasetLabel,
        ),
      tint =
        (if (isLayerSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          })
          .copy(alpha = if (enabled) 1f else 0.38f),
      modifier = Modifier.size(18.dp),
    )
  }
}

/** A dataset's [layer] color swatch, or a pin / table icon when the dataset has no map layer. */
@Composable
private fun DatasetSwatch(layer: MapLayerItem?, isMapLayer: Boolean, isLayerSelected: Boolean) {
  if (layer != null) {
    Box(
      modifier =
        Modifier.size(14.dp)
          .clip(MaterialTheme.shapes.extraSmall)
          .background(Color(layer.colorHex).copy(alpha = 0.25f))
          .border(2.dp, Color(layer.colorHex), MaterialTheme.shapes.extraSmall)
    )
  } else {
    Icon(
      imageVector = if (isMapLayer) Icons.Outlined.LocationOn else Icons.Outlined.TableRows,
      contentDescription = null,
      tint =
        if (isLayerSelected) {
          MaterialTheme.colorScheme.onSecondaryContainer
        } else {
          MaterialTheme.colorScheme.primary
        },
      modifier = Modifier.size(14.dp),
    )
  }
}

/**
 * A dataset header's layer visibility toggle. In the web side panel it shows only while
 * [isRevealed] or while the layer is hidden (as a state indicator), and its space is always
 * reserved so the row does not jitter on hover.
 */
@Composable
private fun LayerVisibilityControl(
  isVisible: Boolean,
  isRevealed: Boolean,
  onToggle: () -> Unit,
  isSidePanel: Boolean,
) {
  if (!isSidePanel) {
    LayerVisibilityToggle(
      isVisible = isVisible,
      onToggle = onToggle,
      buttonSize = 24.dp,
      iconSize = 20.dp,
    )
    return
  }
  Box(
    modifier = Modifier.size(SidePanelListRowHeight - 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (isRevealed || !isVisible) {
      LayerVisibilityToggle(
        isVisible = isVisible,
        onToggle = onToggle,
        buttonSize = SidePanelListRowHeight - 4.dp,
        iconSize = 18.dp,
      )
    }
  }
}
