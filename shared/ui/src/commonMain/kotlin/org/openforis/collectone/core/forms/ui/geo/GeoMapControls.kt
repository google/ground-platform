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
package org.openforis.collectone.core.forms.ui.geo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.RedoIcon
import org.openforis.collectone.core.forms.ui.RemoveIcon
import org.openforis.collectone.core.forms.ui.UndoIcon
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.OutlinedIconButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_gps_accuracy_zoom
import org.openforis.collectone.core.forms.ui.resources.forms_redo
import org.openforis.collectone.core.forms.ui.resources.forms_undo
import org.openforis.collectone.core.forms.ui.resources.forms_zoom_in
import org.openforis.collectone.core.forms.ui.resources.forms_zoom_out

/*
 * Building blocks of the built-in geo question maps shared by [GeoPointInputWidget] and
 * [GeoGeometryDrawingWidget]: the rounded map frame, the drawn basemap, the crosshair reticle, the
 * floating status chip and zoom buttons, and the undo / redo / capture buttons under the map.
 */

private val ZoomButtonShape = RoundedCornerShape(6.dp)

private const val OVERLAY_ALPHA = 0.88f

/**
 * The map's single status chip (top-left, a [MapStatusChip]), combining what used to be separate
 * mode, GPS accuracy, and recenter chips:
 * - while the map is panned away from GPS, it says so and tapping it centers the map again
 *   ([onRecenter]);
 * - while a line or polygon records the collector's walk, it shows [walkingText];
 * - otherwise it shows the GPS accuracy and the map's zoom level, with a lock icon described by
 *   [lockedDescription] while panning is not allowed.
 */
@Composable
internal fun BoxScope.GeoMapStatusChip(
  isPanned: Boolean,
  accuracyMeters: Double?,
  zoomLevel: Float,
  onRecenter: () -> Unit,
  lockedDescription: String? = null,
  walkingText: String? = null,
) {
  MapStatusChip(
    isPanned = isPanned,
    statusText =
      walkingText
        ?: stringResource(
          Res.string.forms_gps_accuracy_zoom,
          formatGeoPointAccuracy(accuracyMeters),
          ((zoomLevel * 10f).roundToInt() / 10f).toString(),
        ),
    onRecenter = onRecenter,
    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
    statusIcon =
      if (walkingText == null && lockedDescription != null) {
        Icons.Default.Lock
      } else {
        Icons.Default.LocationOn
      },
    statusIconDescription = lockedDescription,
    isStatusHighlighted = walkingText != null,
  )
}

/** Top-right zoom in / out buttons, each reporting a zoom step to [onZoomDelta]. */
@Composable
internal fun BoxScope.GeoMapZoomButtons(onZoomDelta: (Float) -> Unit) {
  Column(
    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    GeoMapZoomButton(
      icon = Icons.Default.Add,
      description = stringResource(Res.string.forms_zoom_in),
      onClick = { onZoomDelta(ZOOM_STEP) },
    )
    GeoMapZoomButton(
      icon = RemoveIcon,
      description = stringResource(Res.string.forms_zoom_out),
      onClick = { onZoomDelta(-ZOOM_STEP) },
    )
  }
}

private const val ZOOM_STEP = 0.75f

@Composable
private fun GeoMapZoomButton(icon: ImageVector, description: String, onClick: () -> Unit) {
  Surface(
    modifier = Modifier.size(28.dp).clip(ZoomButtonShape).clickable(onClick = onClick),
    shape = ZoomButtonShape,
    color = GeoMapColors.OverlaySurface.copy(alpha = OVERLAY_ALPHA),
    border = BorderStroke(1.dp, GeoMapColors.Border),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = description,
        tint = Color.White,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}

/** The Undo and Redo icon buttons that lead a geo question's action row. */
@Composable
internal fun GeoUndoRedoButtons(
  canUndo: Boolean,
  canRedo: Boolean,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
) {
  OutlinedIconButton(onClick = onUndo, enabled = canUndo) {
    Icon(
      imageVector = UndoIcon,
      contentDescription = stringResource(Res.string.forms_undo),
      modifier = Modifier.size(20.dp),
    )
  }
  OutlinedIconButton(onClick = onRedo, enabled = canRedo) {
    Icon(
      imageVector = RedoIcon,
      contentDescription = stringResource(Res.string.forms_redo),
      modifier = Modifier.size(20.dp),
    )
  }
}

/**
 * The primary button that records the crosshair ([isPanned]) or GPS position, labeled [label]. Pass
 * a weighted [modifier] so it fills the rest of the action row.
 */
@Composable
internal fun GeoCaptureButton(
  label: String,
  isPanned: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Button(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Icon(
      imageVector = if (isPanned) Icons.Default.Place else Icons.Default.LocationOn,
      contentDescription = null,
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      softWrap = false,
    )
  }
}
