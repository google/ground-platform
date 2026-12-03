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

import com.mapbox.common.NetworkRestriction
import com.mapbox.common.TileRegionError
import com.mapbox.common.TileRegionErrorType
import com.mapbox.common.TileRegionLoadOptions
import com.mapbox.common.TileStore
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import com.mapbox.maps.GlyphsRasterizationMode
import com.mapbox.maps.OfflineManager
import com.mapbox.maps.StylePackLoadOptions
import com.mapbox.maps.TilesetDescriptorOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.openforis.collectone.app.client.offline.MapboxOfflineMapping
import org.openforis.collectone.app.client.offline.OfflineRegionClient
import org.openforis.collectone.app.client.offline.OfflineRegionEstimate
import org.openforis.collectone.app.client.offline.OfflineRegionException
import org.openforis.collectone.app.client.offline.OfflineRegionProgress
import org.openforis.collectone.app.client.offline.OfflineRegionRequest
import org.openforis.collectone.app.domain.model.OfflineRegionMode
import org.openforis.collectone.map.LngLatBounds

/**
 * Native Android [OfflineRegionClient] backed by the Mapbox Maps SDK's [OfflineManager] and default
 * [TileStore] (shared with `PlatformMap`).
 */
internal class MapboxAndroidOfflineRegionClient(
  private val isOnline: () -> Boolean = { true },
  tileStoreFactory: () -> TileStore = { TileStore.create() },
  offlineManagerFactory: () -> OfflineManager = { OfflineManager() },
) : OfflineRegionClient {
  override val mode: OfflineRegionMode = OfflineRegionMode.NATIVE

  private val tileStore: TileStore by lazy(tileStoreFactory)
  private val offlineManager: OfflineManager by lazy(offlineManagerFactory)

  override suspend fun estimate(request: OfflineRegionRequest): OfflineRegionEstimate =
    suspendCancellableCoroutine { continuation ->
      val cancelable =
        tileStore.estimateTileRegion(request.regionId, loadOptions(request), {}) { expected ->
          if (!continuation.isActive) return@estimateTileRegion
          expected.fold(
            { error -> continuation.resumeWithException(error.toException(isOnline())) },
            { result ->
              continuation.resume(
                OfflineRegionEstimate(
                  storageBytes = result.storageSize,
                  transferBytes = result.transferSize,
                  errorMargin = result.errorMargin,
                )
              )
            },
          )
        }
      continuation.invokeOnCancellation { cancelable.cancel() }
    }

  override fun download(request: OfflineRegionRequest): Flow<OfflineRegionProgress> = callbackFlow {
    val cancelable =
      tileStore.loadTileRegion(
        request.regionId,
        loadOptions(request),
        { progress ->
          trySend(
            OfflineRegionProgress(
              completed = progress.completedResourceCount,
              required = progress.requiredResourceCount,
              completedBytes = progress.completedResourceSize,
            )
          )
        },
      ) { expected ->
        expected.fold(
          { error -> close(error.toException(isOnline())) },
          { close() },
        )
      }
    awaitClose { cancelable.cancel() }
  }

  override suspend fun regionIds(): Set<String> = suspendCancellableCoroutine { continuation ->
    tileStore.getAllTileRegions { expected ->
      if (!continuation.isActive) return@getAllTileRegions
      expected.fold(
        { error -> continuation.resumeWithException(error.toException(isOnline())) },
        { regions -> continuation.resume(regions.mapTo(mutableSetOf()) { it.id }) },
      )
    }
  }

  override suspend fun remove(regionId: String) = suspendCancellableCoroutine { continuation ->
    tileStore.removeTileRegion(regionId) { expected ->
      if (!continuation.isActive) return@removeTileRegion
      expected.fold(
        { error ->
          if (error.type == TileRegionErrorType.DOES_NOT_EXIST) {
            continuation.resume(Unit)
          } else {
            continuation.resumeWithException(error.toException(isOnline()))
          }
        },
        { continuation.resume(Unit) },
      )
    }
  }

  private fun loadOptions(request: OfflineRegionRequest): TileRegionLoadOptions {
    val stylePackOptions =
      StylePackLoadOptions.Builder()
        .glyphsRasterizationMode(GlyphsRasterizationMode.IDEOGRAPHS_RASTERIZED_LOCALLY)
        .acceptExpired(true)
        .build()
    val descriptor =
      offlineManager.createTilesetDescriptor(
        TilesetDescriptorOptions.Builder()
          .styleURI(MapboxOfflineMapping.styleUri(request.imageryType))
          .minZoom(request.minZoom.coerceIn(0, Byte.MAX_VALUE.toInt()).toByte())
          .maxZoom(request.maxZoom.coerceIn(0, Byte.MAX_VALUE.toInt()).toByte())
          .stylePackOptions(stylePackOptions)
          .build()
      )
    return TileRegionLoadOptions.Builder()
      .geometry(boundsToPolygon(request.bounds))
      .descriptors(listOf(descriptor))
      .acceptExpired(true)
      .networkRestriction(NetworkRestriction.NONE)
      .build()
  }

  companion object {
    internal fun boundsToPolygon(bounds: LngLatBounds): Polygon {
      val ring =
        listOf(
          Point.fromLngLat(bounds.west, bounds.south),
          Point.fromLngLat(bounds.east, bounds.south),
          Point.fromLngLat(bounds.east, bounds.north),
          Point.fromLngLat(bounds.west, bounds.north),
          Point.fromLngLat(bounds.west, bounds.south),
        )
      return Polygon.fromLngLats(listOf(ring))
    }

    internal fun errorCode(type: TileRegionErrorType): String =
      when (type) {
        TileRegionErrorType.CANCELED -> MapboxOfflineMapping.ERROR_CANCELED
        TileRegionErrorType.DOES_NOT_EXIST -> MapboxOfflineMapping.ERROR_DOES_NOT_EXIST
        TileRegionErrorType.TILESET_DESCRIPTOR -> MapboxOfflineMapping.ERROR_TILESET_DESCRIPTOR
        TileRegionErrorType.DISK_FULL -> MapboxOfflineMapping.ERROR_DISK_FULL
        TileRegionErrorType.TILE_COUNT_EXCEEDED -> MapboxOfflineMapping.ERROR_TILE_COUNT_EXCEEDED
        TileRegionErrorType.OTHER -> MapboxOfflineMapping.ERROR_OTHER
      }

    internal fun TileRegionError.toException(isOnline: Boolean): OfflineRegionException {
      val message = message.takeIf { it.isNotBlank() } ?: "Offline map operation failed"
      return OfflineRegionException(
        error = MapboxOfflineMapping.toDomainError(errorCode(type), message, isOnline),
        message = message,
      )
    }
  }
}
