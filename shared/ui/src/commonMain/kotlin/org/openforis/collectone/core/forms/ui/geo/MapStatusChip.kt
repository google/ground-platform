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
package org.openforis.collectone.core.forms.ui.geo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_map_panned_recenter
import org.openforis.collectone.core.forms.ui.resources.forms_recenter_on_gps

private const val OVERLAY_ALPHA = 0.88f

/** How large a [MapStatusChip] is drawn. */
enum class MapStatusChipSize(
  internal val minHeight: Dp,
  internal val horizontalPadding: Dp,
  internal val verticalPadding: Dp,
  internal val iconSize: Dp,
  internal val cornerRadius: Dp,
) {
  /** Small, for the map inside a geo question. */
  COMPACT(
    minHeight = 0.dp,
    horizontalPadding = 8.dp,
    verticalPadding = 4.dp,
    iconSize = 13.dp,
    cornerRadius = 8.dp,
  ),

  /** As tall as a touch target with larger text, for a full-screen map. */
  LARGE(
    minHeight = 48.dp,
    horizontalPadding = 14.dp,
    verticalPadding = 8.dp,
    iconSize = 18.dp,
    cornerRadius = 12.dp,
  ),
}

/**
 * The status chip floating over a map that follows the user's GPS position, shared by the geo
 * question maps and the Main Survey's map:
 * - while the map is panned away from GPS ([isPanned]), it says so in the highlight color instead
 *   of showing the status, and tapping it centers the map again ([onRecenter]);
 * - otherwise it shows [statusText] (for example the GPS accuracy) next to [statusIcon], in the
 *   highlight color when [isStatusHighlighted].
 */
internal val SatelliteAltIcon: ImageVector by lazy {
  materialIcon(name = "Outlined.SatelliteAlt") {
    materialPath {
      moveTo(19.0f, 3.0f)
      horizontalLineToRelative(-6.0f)
      verticalLineToRelative(2.0f)
      horizontalLineToRelative(6.0f)
      verticalLineToRelative(6.0f)
      horizontalLineToRelative(2.0f)
      verticalLineTo(5.0f)
      curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
      close()
      moveTo(17.0f, 7.0f)
      horizontalLineToRelative(-4.0f)
      verticalLineToRelative(2.0f)
      horizontalLineToRelative(2.0f)
      verticalLineToRelative(2.0f)
      horizontalLineToRelative(2.0f)
      verticalLineTo(7.0f)
      close()
      moveTo(14.3f, 13.7f)
      lineToRelative(-1.4f, 1.4f)
      lineToRelative(-4.0f, -4.0f)
      lineToRelative(1.4f, -1.4f)
      lineToRelative(4.0f, 4.0f)
      close()
      moveTo(16.42f, 12.99f)
      lineTo(13.59f, 15.82f)
      curveToRelative(-0.78f, 0.78f, -2.05f, 0.78f, -2.83f, 0.0f)
      lineToRelative(-2.59f, -2.59f)
      curveToRelative(-0.78f, -0.78f, -0.78f, -2.05f, 0.0f, -2.83f)
      lineToRelative(2.83f, -2.83f)
      lineToRelative(-2.83f, -2.83f)
      lineTo(2.52f, 10.41f)
      lineToRelative(2.83f, 2.83f)
      lineToRelative(1.41f, -1.41f)
      lineToRelative(1.41f, 1.41f)
      lineToRelative(-1.41f, 1.41f)
      lineToRelative(1.41f, 1.41f)
      lineToRelative(1.41f, -1.41f)
      lineToRelative(1.41f, 1.41f)
      lineToRelative(-1.41f, 1.41f)
      lineToRelative(2.83f, 2.83f)
      lineToRelative(5.66f, -5.66f)
      lineToRelative(-1.66f, -1.41f)
      close()
    }
  }
}

@Composable
fun MapStatusChip(
  isPanned: Boolean,
  statusText: String,
  onRecenter: () -> Unit,
  modifier: Modifier = Modifier,
  statusIcon: ImageVector = SatelliteAltIcon,
  statusIconDescription: String? = null,
  isStatusHighlighted: Boolean = false,
  size: MapStatusChipSize = MapStatusChipSize.COMPACT,
) {
  val highlighted = isPanned || isStatusHighlighted
  val recenterLabel = stringResource(Res.string.forms_recenter_on_gps)
  val shape = RoundedCornerShape(size.cornerRadius)
  Surface(
    modifier =
      modifier
        .clip(shape)
        .then(
          if (isPanned) {
            Modifier.clickable(
              onClickLabel = recenterLabel,
              role = Role.Button,
              onClick = onRecenter,
            )
          } else {
            Modifier
          }
        ),
    shape = shape,
    color = GeoMapColors.OverlaySurface.copy(alpha = OVERLAY_ALPHA),
    border = BorderStroke(1.dp, GeoMapColors.Border),
  ) {
    val textColor = if (highlighted) GeoMapColors.ActiveStatusText else GeoMapColors.StatusText
    val textStyle =
      when (size) {
        MapStatusChipSize.COMPACT -> MaterialTheme.typography.labelSmall
        MapStatusChipSize.LARGE -> MaterialTheme.typography.labelLarge
      }
    Row(
      modifier =
        Modifier.heightIn(min = size.minHeight)
          .padding(horizontal = size.horizontalPadding, vertical = size.verticalPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = if (isPanned) Icons.Default.Refresh else statusIcon,
        contentDescription = statusIconDescription.takeIf { !highlighted },
        tint = textColor,
        modifier = Modifier.size(size.iconSize),
      )
      Text(
        text = if (isPanned) stringResource(Res.string.forms_map_panned_recenter) else statusText,
        style = textStyle.copy(color = textColor, fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
