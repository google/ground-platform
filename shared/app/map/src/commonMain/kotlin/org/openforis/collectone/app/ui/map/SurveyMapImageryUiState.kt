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
package org.openforis.collectone.app.ui.map

import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.model.ImagerySource
import org.openforis.collectone.app.domain.model.ImagerySourceType
import org.openforis.collectone.app.domain.model.OfflineImageryType

/**
 * Screen state of the survey map's basemap and the imagery drawn over it, observed as an immutable
 * snapshot: the basemap type, the imagery sources of the active survey's organizations and which of
 * them are on, the pinned historical scene, and whether saved imagery shows.
 *
 * The imagery sources come from the local data store through the repositories; the rest is session
 * state owned by `SurveyMapImageryViewModel`.
 */
data class SurveyMapImageryUiState(
  val selectedBasemapType: BasemapType = BasemapType.NORMAL,
  /** Imagery sources configured on the synthetic `"All users"` organization. */
  val allUsersImagerySources: List<ImagerySource> = emptyList(),
  /** Imagery sources configured on the active survey's (non-synthetic) organization. */
  val activeSurveyOrganizationImagerySources: List<ImagerySource> = emptyList(),
  /** IDs of organization imagery sources currently toggled ON in the basemap layers dialog. */
  val enabledImagerySourceIds: Set<String> = emptySet(),
  /** Dynamically resolved XYZ tile URL templates for server-computed layers (e.g. Earth Engine). */
  val resolvedOverlayTileUrls: Map<String, String> = emptyMap(),
  /** Historical scene shown above every other imagery layer (web dashboard time series). */
  val pinnedSceneOverlay: ImagerySource? = null,
  /** Whether saved satellite layers are outlined and drawn over the Terrain basemap. */
  val isDownloadedSatelliteVisible: Boolean = true,
  /** Whether saved terrain layers are outlined and their contours drawn over Satellite. */
  val isDownloadedTerrainVisible: Boolean = true,
) {
  /** All imagery sources toggleable for the active survey: `"All users"` sources first. */
  val availableImagerySources: List<ImagerySource>
    get() = allUsersImagerySources + activeSurveyOrganizationImagerySources

  /**
   * Currently enabled imagery sources, in layer order. Earth Engine sources carry their resolved
   * tile URL ([resolvedOverlayTileUrls]) as `urlTemplate`, or a blank one while it's resolving. The
   * [pinnedSceneOverlay], if any, comes last so it draws on top.
   */
  val enabledImagerySources: List<ImagerySource>
    get() =
      availableImagerySources
        .filter { it.id in enabledImagerySourceIds }
        .map { source ->
          if (source.type == ImagerySourceType.EARTH_ENGINE) {
            source.copy(urlTemplate = resolvedOverlayTileUrls[source.id].orEmpty())
          } else {
            source
          }
        } + listOfNotNull(pinnedSceneOverlay)

  /**
   * Whether an Earth Engine raster layer is actually drawn on the map: either an enabled
   * [ImagerySourceType.EARTH_ENGINE] imagery source whose tile URL has resolved, or a pinned
   * historical scene from the time series panel ([pinnedSceneOverlay]) that has tiles to draw.
   *
   * A source that is only configured, or that is switched on while its tile URL is still resolving
   * (or failed to resolve), draws nothing, so it doesn't count.
   */
  val isEarthEngineLayerShown: Boolean
    get() =
      pinnedSceneOverlay?.urlTemplate?.isNotBlank() == true ||
        availableImagerySources.any {
          it.type == ImagerySourceType.EARTH_ENGINE &&
            it.id in enabledImagerySourceIds &&
            !resolvedOverlayTileUrls[it.id].isNullOrBlank()
        }

  fun isImagerySourceEnabled(sourceId: String): Boolean = sourceId in enabledImagerySourceIds

  /** Whether the layers sheet's switch for downloaded imagery [type] is on. */
  fun isDownloadedVisible(type: OfflineImageryType): Boolean =
    when (type) {
      OfflineImageryType.SATELLITE -> isDownloadedSatelliteVisible
      OfflineImageryType.TERRAIN -> isDownloadedTerrainVisible
    }
}
