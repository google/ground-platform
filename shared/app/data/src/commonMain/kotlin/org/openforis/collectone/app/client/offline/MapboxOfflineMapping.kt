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
package org.openforis.collectone.app.client.offline

import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.model.OfflineImageryType

/**
 * Shared Mapbox TileStore constants and error mapping for the native Android and iOS
 * [OfflineRegionClient]s, keeping style URIs and failure classification identical across platforms.
 */
object MapboxOfflineMapping {
  const val SATELLITE_STYLE_URI = "mapbox://styles/mapbox/satellite-streets-v12"
  const val TERRAIN_STYLE_URI = "mapbox://styles/mapbox/outdoors-v12"

  const val ERROR_CANCELED = "canceled"
  const val ERROR_DOES_NOT_EXIST = "does_not_exist"
  const val ERROR_TILESET_DESCRIPTOR = "tileset_descriptor"
  const val ERROR_DISK_FULL = "disk_full"
  const val ERROR_TILE_COUNT_EXCEEDED = "tile_count_exceeded"
  const val ERROR_OTHER = "other"

  /** Mapbox style URI corresponding to [type], matching `SurveyBasemaps`. */
  fun styleUri(type: OfflineImageryType): String =
    when (type) {
      OfflineImageryType.SATELLITE -> SATELLITE_STYLE_URI
      OfflineImageryType.TERRAIN -> TERRAIN_STYLE_URI
    }

  /**
   * Maps a Mapbox `TileRegionError` ([code] and [message]) to a [DomainError] so the repository can
   * pause on connectivity loss ([DomainError.Network]), report tile-limit failures
   * ([DomainError.QuotaExceeded]), or surface other failures cleanly.
   */
  fun toDomainError(code: String?, message: String?, isOnline: Boolean): DomainError =
    when (code?.lowercase()) {
      ERROR_CANCELED -> DomainError.Cancelled
      ERROR_DOES_NOT_EXIST -> DomainError.NotFound
      ERROR_TILE_COUNT_EXCEEDED -> DomainError.QuotaExceeded
      ERROR_TILESET_DESCRIPTOR -> DomainError.Validation
      ERROR_DISK_FULL -> DomainError.Unknown()
      else -> classifyOtherError(message, isOnline)
    }

  private fun classifyOtherError(message: String?, isOnline: Boolean): DomainError {
    if (!isOnline) return DomainError.Network
    val lower = message.orEmpty().lowercase()
    return when {
      NETWORK_HINTS.any { it in lower } -> DomainError.Network
      AUTH_HINTS.any { it in lower } -> DomainError.PermissionDenied
      else -> DomainError.Unknown()
    }
  }

  private val NETWORK_HINTS =
    listOf(
      "offline",
      "network",
      "connection",
      "timed out",
      "timeout",
      "unable to resolve host",
      "could not resolve host",
      "dns",
      "unreachable",
      "socket",
      "internet",
    )

  private val AUTH_HINTS = listOf("401", "403", "unauthorized", "forbidden", "access token")
}
