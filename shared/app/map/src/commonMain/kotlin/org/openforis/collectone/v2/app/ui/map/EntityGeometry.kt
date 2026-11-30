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
package org.openforis.collectone.v2.app.ui.map

import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.labelPosition
import org.openforis.collectone.v2.map.Geometry
import org.openforis.collectone.v2.map.LatLng
import org.openforis.collectone.v2.map.LngLatBounds

/**
 * How the map draws, frames, and labels a map feature from its stored geometry
 * ([GeospatialEntityItem.geometry]), with every part of a multi-part geometry.
 */
object EntityGeometry {
  /**
   * The vertices drawn as handles on lines and polygons, of every part (a polygon's exterior ring);
   * empty for points.
   */
  fun vertices(geometry: Geometry): List<LatLng> =
    geometry.parts.flatMap { part ->
      when (part) {
        is Geometry.LineString -> part.points
        is Geometry.Polygon -> part.rings.first()
        else -> emptyList()
      }
    }

  /** Bounds of [entity]'s geometry, or `null` for a record without one. */
  fun bounds(entity: GeospatialEntityItem): LngLatBounds? = entity.geometry?.bounds()

  /**
   * Where the name of [geometry] sits: halfway along a line, or at a point's or polygon's
   * representative point; for a multi-part geometry, on its first part.
   */
  fun labelPosition(geometry: Geometry): LatLng = geometry.labelPosition
}
