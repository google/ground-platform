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

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pentagon
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.TableRows
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.MapLayerItem
import org.openforis.collectone.v2.app.domain.model.geometryType
import org.openforis.collectone.v2.app.ui.common.displayLabel
import org.openforis.collectone.v2.app.ui.map.LayerIcons
import org.openforis.collectone.v2.map.GeometryType

private val GeometryType?.icon: ImageVector
  get() =
    when (this) {
      GeometryType.POINT -> Icons.Outlined.Place
      GeometryType.LINE_STRING -> Icons.Outlined.Timeline
      GeometryType.POLYGON -> Icons.Outlined.Pentagon
      null -> Icons.Outlined.TableRows
    }

/** Icon indicating whether [entity] has a point, line, polygon, or no geometry. */
@Composable
fun EntityGeometryIcon(
  entity: GeospatialEntityItem,
  modifier: Modifier = Modifier,
  size: Dp = 20.dp,
  tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  val type = entity.geometryType
  Icon(
    imageVector = type.icon,
    contentDescription = type.displayLabel(),
    tint = tint,
    modifier = modifier.size(size),
  )
}

/**
 * The entity's layer marker: a bare icon tinted with its map [layer]'s color — the layer's pin icon
 * for points, or the entity's geometry icon (polygon, line, or point) for lines, polygons, and
 * layers without an icon. Workflow status isn't shown here; see [EntityStatusBalloon].
 */
@Composable
internal fun EntityLayerMarker(
  entity: GeospatialEntityItem,
  layer: MapLayerItem?,
  modifier: Modifier = Modifier,
  size: Dp = 24.dp,
) {
  // Pin icons are only for points; lines and polygons show their geometry icon.
  val icon =
    LayerIcons.forName(
      layer
        ?.takeIf { it.id == entity.layerId && entity.geometryType == GeometryType.POINT }
        ?.iconName
    )
  Icon(
    imageVector = icon?.vector ?: entity.geometryType.icon,
    contentDescription = icon?.label ?: entity.geometryType.displayLabel(),
    tint = Color(entity.mapColorHex(layer)),
    modifier = modifier.size(size),
  )
}
