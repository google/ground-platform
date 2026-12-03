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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.model.OfflineImageryType

class MapboxOfflineMappingTest {
  @Test
  fun styleUriMatchesBasemaps() {
    assertEquals(
      "mapbox://styles/mapbox/satellite-streets-v12",
      MapboxOfflineMapping.styleUri(OfflineImageryType.SATELLITE),
    )
    assertEquals(
      "mapbox://styles/mapbox/outdoors-v12",
      MapboxOfflineMapping.styleUri(OfflineImageryType.TERRAIN),
    )
  }

  @Test
  fun mapsKnownTileRegionErrorCodes() {
    assertEquals(
      DomainError.Cancelled,
      MapboxOfflineMapping.toDomainError(
        MapboxOfflineMapping.ERROR_CANCELED,
        null,
        isOnline = true,
      ),
    )
    assertEquals(
      DomainError.NotFound,
      MapboxOfflineMapping.toDomainError(
        MapboxOfflineMapping.ERROR_DOES_NOT_EXIST,
        null,
        isOnline = true,
      ),
    )
    assertEquals(
      DomainError.QuotaExceeded,
      MapboxOfflineMapping.toDomainError(
        MapboxOfflineMapping.ERROR_TILE_COUNT_EXCEEDED,
        "tile limit",
        isOnline = true,
      ),
    )
    assertEquals(
      DomainError.Validation,
      MapboxOfflineMapping.toDomainError(
        MapboxOfflineMapping.ERROR_TILESET_DESCRIPTOR,
        "bad style",
        isOnline = true,
      ),
    )
    assertIs<DomainError.Unknown>(
      MapboxOfflineMapping.toDomainError(
        MapboxOfflineMapping.ERROR_DISK_FULL,
        "full",
        isOnline = true,
      )
    )
  }

  @Test
  fun classifiesNetworkAndAuthErrorsWhenCodeIsOther() {
    assertEquals(
      DomainError.Network,
      MapboxOfflineMapping.toDomainError(
        MapboxOfflineMapping.ERROR_OTHER,
        "anything",
        isOnline = false,
      ),
    )
    assertEquals(
      DomainError.Network,
      MapboxOfflineMapping.toDomainError(
        MapboxOfflineMapping.ERROR_OTHER,
        "Request timed out",
        isOnline = true,
      ),
    )
    assertEquals(
      DomainError.PermissionDenied,
      MapboxOfflineMapping.toDomainError(
        MapboxOfflineMapping.ERROR_OTHER,
        "HTTP 401 Unauthorized",
        isOnline = true,
      ),
    )
    assertIs<DomainError.Unknown>(
      MapboxOfflineMapping.toDomainError(
        MapboxOfflineMapping.ERROR_OTHER,
        "unexpected internal error",
        isOnline = true,
      )
    )
  }
}
