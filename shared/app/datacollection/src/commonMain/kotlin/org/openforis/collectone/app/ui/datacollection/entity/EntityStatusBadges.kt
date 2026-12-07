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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.core.forms.ui.AppAccentColors
import org.openforis.collectone.core.forms.ui.controls.Surface

/** Readable content color (symbol and text) on top of a marker-color fill. */
private fun contentColorOnMarker(markerColor: Color): Color =
  if (markerColor.luminance() > 0.6f) AppAccentColors.MarkerDarkInk else Color.White

/**
 * Status chip for an entity's details: its `marker-symbol` and status text on a fill of its
 * `marker-color`. Draws nothing when the entity has no workflow status.
 * - [compact]: a smaller chip (tighter padding, `labelSmall` text) for dense web surfaces such as
 *   the details card body and the data table. Mobile callers keep the default size.
 */
@Composable
fun EntityStatusChip(
  entity: GeospatialEntityItem,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  if (!entity.hasWorkflowStatus) return
  val fill = Color(entity.markerColorHex)
  val content = contentColorOnMarker(fill)
  val textStyle =
    if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge
  Surface(
    modifier = modifier,
    shape = if (compact) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.small,
    color = fill,
    contentColor = content,
  ) {
    Row(
      modifier =
        if (compact) {
          Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        } else {
          Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
    ) {
      if (entity.hasMarkerSymbol) {
        Text(text = entity.markerSymbol, style = textStyle.copy(fontWeight = FontWeight.ExtraBold))
      }
      if (entity.workflowStatus.isNotEmpty()) {
        Text(text = entity.workflowStatus, style = textStyle.copy(fontWeight = FontWeight.SemiBold))
      }
    }
  }
}

/**
 * Compact status balloon for list rows: a small circle filled with the entity's `marker-color`
 * holding its `marker-symbol` (an empty dot when it has a `status` but no symbol). Draws nothing
 * when the entity has no workflow status. The status text itself isn't shown; list rows expose it
 * through their tooltip and `stateDescription`.
 */
@Composable
internal fun EntityStatusBalloon(
  entity: GeospatialEntityItem,
  modifier: Modifier = Modifier,
  size: Dp = 20.dp,
) {
  if (!entity.hasWorkflowStatus) return
  val fill = Color(entity.markerColorHex)
  Box(
    modifier = modifier.size(size).background(fill, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    if (entity.hasMarkerSymbol) {
      Text(
        text = entity.markerSymbol,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
        color = contentColorOnMarker(fill),
        maxLines = 1,
      )
    }
  }
}
