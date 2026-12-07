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
package org.openforis.collectone.map

/** A single change a platform renderer applies to its native map. */
sealed interface MapOp {
  /**
   * Loads [basemap]. Native SDKs drop all sources, layers, and images when the style changes, so
   * [diffMapContent] always follows this with a full re-add.
   */
  data class SetBasemap(val basemap: Basemap) : MapOp

  data class AddIcon(val icon: MapIcon) : MapOp

  data class RemoveIcon(val iconId: String) : MapOp

  data class AddSource(val source: GeoJsonSource) : MapOp

  data class SetSourceData(val source: GeoJsonSource) : MapOp

  data class RemoveSource(val sourceId: String) : MapOp

  /** Adds [layer] directly below [beforeLayerId], or on top when it is `null`. */
  data class AddLayer(val layer: MapLayer, val beforeLayerId: String?) : MapOp

  /** Replaces the layer with the same id in place, keeping its position. */
  data class UpdateLayer(val layer: MapLayer) : MapOp

  data class RemoveLayer(val layerId: String) : MapOp

  data class SetUserLocation(val location: LatLng?) : MapOp
}
