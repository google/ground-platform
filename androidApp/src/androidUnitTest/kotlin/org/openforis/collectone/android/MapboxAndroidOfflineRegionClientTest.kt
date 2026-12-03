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
package org.openforis.collectone.android

import com.mapbox.common.TileRegionError
import com.mapbox.common.TileRegionErrorType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.openforis.collectone.android.MapboxAndroidOfflineRegionClient.Companion.boundsToPolygon
import org.openforis.collectone.android.MapboxAndroidOfflineRegionClient.Companion.toException
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.model.OfflineRegionMode
import org.openforis.collectone.map.LngLatBounds

class MapboxAndroidOfflineRegionClientTest {
  @Test
  fun modeIsNative() {
    val client = MapboxAndroidOfflineRegionClient()
    assertEquals(OfflineRegionMode.NATIVE, client.mode)
  }

  @Test
  fun boundsToPolygonProducesClosedRing() {
    val bounds = LngLatBounds(west = 36.5, south = -1.4, east = 36.9, north = -1.1)
    val ring = boundsToPolygon(bounds).coordinates().single()
    assertEquals(5, ring.size)
    assertEquals(ring.first(), ring.last())
    assertEquals(36.5, ring[0].longitude())
    assertEquals(-1.4, ring[0].latitude())
    assertEquals(36.9, ring[1].longitude())
    assertEquals(-1.4, ring[1].latitude())
    assertEquals(36.9, ring[2].longitude())
    assertEquals(-1.1, ring[2].latitude())
    assertEquals(36.5, ring[3].longitude())
    assertEquals(-1.1, ring[3].latitude())
  }

  @Test
  fun mapsTileRegionErrorsToDomainErrors() {
    assertEquals(
      DomainError.QuotaExceeded,
      TileRegionError(TileRegionErrorType.TILE_COUNT_EXCEEDED, "limit").toException(true).error,
    )
    assertEquals(
      DomainError.NotFound,
      TileRegionError(TileRegionErrorType.DOES_NOT_EXIST, "missing").toException(true).error,
    )
    assertEquals(
      DomainError.Cancelled,
      TileRegionError(TileRegionErrorType.CANCELED, "canceled").toException(true).error,
    )
    assertEquals(
      DomainError.Validation,
      TileRegionError(TileRegionErrorType.TILESET_DESCRIPTOR, "invalid").toException(true).error,
    )
    assertEquals(
      DomainError.Network,
      TileRegionError(TileRegionErrorType.OTHER, "timeout").toException(false).error,
    )
    assertIs<DomainError.Unknown>(
      TileRegionError(TileRegionErrorType.DISK_FULL, "disk full").toException(true).error
    )
  }
}
