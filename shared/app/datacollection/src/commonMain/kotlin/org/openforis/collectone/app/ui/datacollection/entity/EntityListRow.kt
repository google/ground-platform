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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import org.openforis.collectone.app.domain.model.StraightLineVector
import org.openforis.collectone.app.ui.text.wayfindingBadge
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.controls.clickable

/**
 * Reusable row for a map feature (`GeospatialEntityItem`): layer marker (the entity's [layer] color
 * and icon, matching its map pin), label, optional distance and bearing subtitle ([wayfinding], in
 * [EntityListRowStyle.STANDARD]), and status balloon (`marker-symbol` on `marker-color`). Hovering
 * (web [EntityListRowStyle.COMPACT]) shows the status text in a tooltip. Records without a workflow
 * status show neither the balloon nor the tooltip. When [isSelected] is `true`, the row is
 * highlighted and scrolled into view.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EntityListRow(
  entity: GeospatialEntityItem,
  modifier: Modifier = Modifier,
  isSelected: Boolean = false,
  onClick: (() -> Unit)? = null,
  enabled: Boolean = true,
  style: EntityListRowStyle = EntityListRowStyle.STANDARD,
  compactHeight: Dp = 32.dp,
  compactStartIndent: Dp = 8.dp,
  layer: MapLayerItem? = null,
  wayfinding: StraightLineVector? = null,
) {
  val bringIntoViewRequester = remember { BringIntoViewRequester() }
  LaunchedEffect(isSelected) { if (isSelected) bringIntoViewRequester.bringIntoView() }

  val statusText = entity.workflowStatus
  val statusSemantics =
    if (statusText.isNotEmpty()) Modifier.semantics { stateDescription = statusText } else Modifier
  val rowContent: @Composable () -> Unit = {
    when (style) {
      EntityListRowStyle.COMPACT ->
        CompactEntityListRowContent(
          entity = entity,
          layer = layer,
          isSelected = isSelected,
          compactHeight = compactHeight,
          compactStartIndent = compactStartIndent,
          statusSemantics = statusSemantics,
          enabled = enabled,
          onClick = onClick,
        )
      EntityListRowStyle.STANDARD ->
        StandardEntityListRowContent(
          entity = entity,
          layer = layer,
          isSelected = isSelected,
          wayfinding = wayfinding,
          statusSemantics = statusSemantics,
          enabled = enabled,
          onClick = onClick,
        )
      EntityListRowStyle.INLINE ->
        InlineEntityListRowContent(
          entity = entity,
          layer = layer,
          statusSemantics = statusSemantics,
        )
    }
  }

  val outerModifier = modifier.bringIntoViewRequester(bringIntoViewRequester)
  if (style == EntityListRowStyle.COMPACT && statusText.isNotEmpty()) {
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
  enabled: Boolean,
  onClick: (() -> Unit)?,
) {
  val clickModifier =
    if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .height(compactHeight)
        .clip(MaterialTheme.shapes.small)
        .background(
          if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
        )
        .then(clickModifier)
        .then(statusSemantics)
        .alpha(if (enabled) 1f else SurfaceAlphas.DISABLED)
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
  wayfinding: StraightLineVector?,
  statusSemantics: Modifier,
  enabled: Boolean,
  onClick: (() -> Unit)?,
) {
  val mobileInteractionSource = remember { MutableInteractionSource() }
  val wayfindingText = wayfindingBadge(wayfinding)
  val clickModifier =
    if (onClick != null) {
      Modifier.clickable(
        interactionSource = mobileInteractionSource,
        indication = null,
        enabled = enabled,
        onClick = onClick,
      )
    } else {
      Modifier
    }
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .background(
          if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
        )
        .then(clickModifier)
        .then(statusSemantics)
        .alpha(if (enabled) 1f else SurfaceAlphas.DISABLED)
        .padding(horizontal = 4.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    EntityLayerMarker(entity = entity, layer = layer)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
      )
      if (wayfindingText.isNotEmpty()) {
        Text(
          text = wayfindingText,
          style = MaterialTheme.typography.labelSmall,
          color =
            if (isSelected) {
              MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = SurfaceAlphas.STRONG)
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    EntityStatusBalloon(entity = entity)
  }
}

@Composable
private fun InlineEntityListRowContent(
  entity: GeospatialEntityItem,
  layer: MapLayerItem?,
  statusSemantics: Modifier,
) {
  Row(
    modifier = statusSemantics,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    EntityLayerMarker(entity = entity, layer = layer, size = 16.dp)
    Text(
      text = entity.displayTitle,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
    EntityStatusBalloon(entity = entity, size = 15.dp)
  }
}
