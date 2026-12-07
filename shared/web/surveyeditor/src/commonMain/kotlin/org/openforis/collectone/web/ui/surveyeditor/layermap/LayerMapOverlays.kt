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
package org.openforis.collectone.web.ui.surveyeditor.layermap

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.formatFixed
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.app.ui.text.toUiText
import org.openforis.collectone.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.map.CameraPosition
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_map_fit_to_features
import org.openforis.collectone.web.resources.surveyeditor_map_zoom_in
import org.openforis.collectone.web.resources.surveyeditor_map_zoom_level
import org.openforis.collectone.web.resources.surveyeditor_map_zoom_out

@Composable
internal fun MapOverlays(
  camera: CameraPosition,
  basemap: EditorBasemap,
  onBasemap: (EditorBasemap) -> Unit,
  hoverLatLng: LatLng?,
  hint: String,
  onZoomIn: () -> Unit,
  onZoomOut: () -> Unit,
  onFit: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val pill = RoundedCornerShape(16.dp)
  val overlayColor = colors.surface.copy(alpha = 0.92f)
  // The extra bottom space keeps the map's attribution line uncovered.
  Box(
    modifier =
      Modifier.fillMaxSize().padding(start = 10.dp, top = 10.dp, end = 10.dp, bottom = 26.dp)
  ) {
    BasemapPickerOverlay(
      basemap = basemap,
      onBasemap = onBasemap,
      shape = pill,
      overlayColor = overlayColor,
      modifier = Modifier.align(Alignment.TopStart),
    )
    MapZoomControlsOverlay(
      overlayColor = overlayColor,
      onZoomIn = onZoomIn,
      onZoomOut = onZoomOut,
      onFit = onFit,
      modifier = Modifier.align(Alignment.TopEnd),
    )
    MapScaleAndCoordsOverlay(
      camera = camera,
      hoverLatLng = hoverLatLng,
      shape = pill,
      overlayColor = overlayColor,
      modifier = Modifier.align(Alignment.BottomStart),
    )
    MapHintOverlay(
      hint = hint,
      shape = pill,
      overlayColor = overlayColor,
      modifier = Modifier.align(Alignment.BottomEnd).padding(start = 280.dp),
    )
  }
}

@Composable
private fun BasemapPickerOverlay(
  basemap: EditorBasemap,
  onBasemap: (EditorBasemap) -> Unit,
  shape: RoundedCornerShape,
  overlayColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Surface(modifier = modifier, shape = shape, color = overlayColor, shadowElevation = 2.dp) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        Icons.Outlined.Layers,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      EditorBasemap.entries.forEach { option ->
        FlatFilterChip(
          selected = basemap == option,
          onClick = { onBasemap(option) },
          label = {
            Text(
              text = option.displayLabel,
              style = MaterialTheme.typography.labelSmall,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          },
          modifier = Modifier.height(28.dp),
        )
      }
    }
  }
}

@Composable
private fun MapZoomControlsOverlay(
  overlayColor: androidx.compose.ui.graphics.Color,
  onZoomIn: () -> Unit,
  onZoomOut: () -> Unit,
  onFit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = overlayColor,
    shadowElevation = 2.dp,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      IconButton(onClick = onZoomIn, modifier = Modifier.size(36.dp)) {
        Icon(
          Icons.Outlined.Add,
          contentDescription = stringResource(Res.string.surveyeditor_map_zoom_in),
          modifier = Modifier.size(18.dp),
        )
      }
      HorizontalDivider(modifier = Modifier.width(24.dp))
      IconButton(onClick = onZoomOut, modifier = Modifier.size(36.dp)) {
        Icon(
          Icons.Outlined.Remove,
          contentDescription = stringResource(Res.string.surveyeditor_map_zoom_out),
          modifier = Modifier.size(18.dp),
        )
      }
      HorizontalDivider(modifier = Modifier.width(24.dp))
      IconButton(onClick = onFit, modifier = Modifier.size(36.dp)) {
        Icon(
          Icons.Outlined.ZoomOutMap,
          contentDescription = stringResource(Res.string.surveyeditor_map_fit_to_features),
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun MapScaleAndCoordsOverlay(
  camera: CameraPosition,
  hoverLatLng: LatLng?,
  shape: RoundedCornerShape,
  overlayColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val scale = ScaleBar.forCamera(camera)
  Surface(modifier = modifier, shape = shape, color = overlayColor, shadowElevation = 2.dp) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column {
        Text(scale.length.toUiText().resolve(), style = MaterialTheme.typography.labelSmall)
        Box(
          modifier =
            Modifier.width(scale.widthPx.toFloat().dp)
              .height(5.dp)
              .border(1.5.dp, colors.onSurface)
              .background(colors.onSurface.copy(alpha = 0.15f))
        )
      }
      Text(
        stringResource(Res.string.surveyeditor_map_zoom_level, formatFixed(camera.zoom, 1)),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
      )
      if (hoverLatLng != null) {
        Text(
          "${formatFixed(hoverLatLng.latitude, 5)}, ${formatFixed(hoverLatLng.longitude, 5)}",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = appMonospaceFontFamily(),
          color = colors.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun MapHintOverlay(
  hint: String,
  shape: RoundedCornerShape,
  overlayColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Surface(modifier = modifier, shape = shape, color = overlayColor, shadowElevation = 2.dp) {
    Text(
      hint,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
    )
  }
}
