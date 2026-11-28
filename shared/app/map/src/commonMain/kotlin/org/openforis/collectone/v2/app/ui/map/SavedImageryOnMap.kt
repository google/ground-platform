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

/**
 * The layers of saved map areas a map shows. Each area in [satellite] and [terrain] is outlined
 * (dashed for satellite, solid for terrain). The basemap already uses the saved tiles of its own
 * kind, so each type is drawn only over the other basemap: satellite imagery inside its areas over
 * Terrain when [drawSatellite], and contour lines inside terrain areas over Satellite when
 * [drawTerrain].
 */
data class SavedImageryOnMap(
  val satellite: List<SavedImageryArea> = emptyList(),
  val terrain: List<SavedImageryArea> = emptyList(),
  val drawSatellite: Boolean = false,
  val drawTerrain: Boolean = false,
)
