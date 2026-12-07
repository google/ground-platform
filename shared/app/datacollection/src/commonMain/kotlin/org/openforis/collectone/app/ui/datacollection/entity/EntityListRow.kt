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
package org.openforis.collectone.app.ui.datacollection.entity

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.core.forms.ui.controls.clickable

/**
 * One-line row for an entity record in the searchable list: layer marker (the entity's [layer]
 * color and icon, matching its map pin), label, and status balloon (`marker-symbol` on
 * `marker-color`). Hovering (web) or long-pressing (mobile) shows the status text in a tooltip.
 * Records without a workflow status show neither the balloon nor the tooltip. The selected row is
 * highlighted and scrolled into view, including when it was selected on the map.
 *
 * When [compact] is `true` (the web dashboard's left-hand panel), the row is a dense
 * [compactHeight]-tall row indented by [compactStartIndent] so it lines up under its dataset header
 * row and matches that row's height; otherwise it is a Material 3 one-line [ListItem] with a
 * touch-friendly height.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun EntityListRow(
  entity: GeospatialEntityItem,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
  compactHeight: Dp = 32.dp,
  compactStartIndent: Dp = 8.dp,
  layer: MapLayerItem? = null,
) {
  val bringIntoViewRequester = remember { BringIntoViewRequester() }
  LaunchedEffect(isSelected) { if (isSelected) bringIntoViewRequester.bringIntoView() }

  val statusText = entity.workflowStatus
  val statusSemantics =
    if (statusText.isNotEmpty()) Modifier.semantics { stateDescription = statusText } else Modifier
  val rowContent: @Composable () -> Unit = {
    if (compact) {
      CompactEntityListRowContent(
        entity = entity,
        layer = layer,
        isSelected = isSelected,
        compactHeight = compactHeight,
        compactStartIndent = compactStartIndent,
        statusSemantics = statusSemantics,
        onClick = onClick,
      )
    } else {
      StandardEntityListRowContent(
        entity = entity,
        layer = layer,
        isSelected = isSelected,
        statusSemantics = statusSemantics,
        onClick = onClick,
      )
    }
  }

  val outerModifier = modifier.bringIntoViewRequester(bringIntoViewRequester)
  if (compact && statusText.isNotEmpty()) {
    TooltipBox(
      positionProvider =
        TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
      tooltip = { PlainTooltip { Text(statusText) } },
      state = rememberTooltipState(),
      modifier = outerModifier,
    ) {
      rowContent()
    }
  } else {
    Box(modifier = outerModifier) { rowContent() }
  }
}

@Composable
private fun CompactEntityListRowContent(
  entity: GeospatialEntityItem,
  layer: MapLayerItem?,
  isSelected: Boolean,
  compactHeight: Dp,
  compactStartIndent: Dp,
  statusSemantics: Modifier,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .height(compactHeight)
        .clip(MaterialTheme.shapes.small)
        .background(
          if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
        )
        .clickable(onClick = onClick)
        .then(statusSemantics)
        .padding(start = compactStartIndent, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    EntityLayerMarker(entity = entity, layer = layer, size = 18.dp)
    Text(
      text = entity.displayTitle,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
      color =
        if (isSelected) {
          MaterialTheme.colorScheme.onSecondaryContainer
        } else {
          MaterialTheme.colorScheme.onSurface
        },
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    EntityStatusBalloon(entity = entity, size = 18.dp)
  }
}

@Composable
private fun StandardEntityListRowContent(
  entity: GeospatialEntityItem,
  layer: MapLayerItem?,
  isSelected: Boolean,
  statusSemantics: Modifier,
  onClick: () -> Unit,
) {
  val mobileInteractionSource = remember { MutableInteractionSource() }
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .background(
          if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
        )
        .clickable(
          interactionSource = mobileInteractionSource,
          indication = null,
          onClick = onClick,
        )
        .then(statusSemantics)
        .padding(horizontal = 4.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    EntityLayerMarker(entity = entity, layer = layer)
    Text(
      text = entity.displayTitle,
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
      color =
        if (isSelected) {
          MaterialTheme.colorScheme.onSecondaryContainer
        } else {
          MaterialTheme.colorScheme.onSurface
        },
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    EntityStatusBalloon(entity = entity)
  }
}
