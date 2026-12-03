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

import kotlin.concurrent.Volatile
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.openforis.collectone.app.domain.model.OfflineRegionMode

/** Parameters of one Mapbox `TileStore` region passed across [IosOfflineRegionBridge]. */
class IosOfflineRegionSpec(
  val regionId: String,
  val styleUri: String,
  val minZoom: Int,
  val maxZoom: Int,
  val west: Double,
  val south: Double,
  val east: Double,
  val north: Double,
)

/** Size estimate reported by [IosOfflineRegionBridge.estimate]. */
class IosOfflineRegionEstimate(
  val storageBytes: Long,
  val transferBytes: Long,
  val errorMargin: Double,
)

/** Download progress reported by [IosOfflineRegionBridge.download]. */
class IosOfflineRegionProgress(
  val completed: Long,
  val required: Long,
  val completedBytes: Long,
)

/** Handle for cancelling an in-flight estimate or download in [IosOfflineRegionBridge]. */
interface IosOfflineRegionCancelable {
  fun cancel()
}

/**
 * Swift-compatible bridge for Mapbox `TileStore` / `OfflineManager` on iOS.
 *
 * Because the Mapbox Maps iOS SDK is linked by the Swift host (`iosApp`), the host implements
 * [IosOfflineRegionBridge] in Swift and assigns it to [IosOfflineRegionRegistry.bridge] at launch.
 * When no bridge is registered, or no Mapbox access token is configured ([isAvailable] is `false`),
 * [defaultOfflineRegionClient] falls back to [UnavailableOfflineRegionClient].
 */
interface IosOfflineRegionBridge {
  /** Whether the app has a Mapbox access token and can use `TileStore`. */
  val isAvailable: Boolean

  fun estimate(
    spec: IosOfflineRegionSpec,
    onComplete:
      (estimate: IosOfflineRegionEstimate?, errorCode: String?, errorMessage: String?) -> Unit,
  ): IosOfflineRegionCancelable

  fun download(
    spec: IosOfflineRegionSpec,
    onProgress: (IosOfflineRegionProgress) -> Unit,
    onComplete: (errorCode: String?, errorMessage: String?) -> Unit,
  ): IosOfflineRegionCancelable

  fun regionIds(onComplete: (ids: List<String>?, errorCode: String?, errorMessage: String?) -> Unit)

  fun remove(regionId: String, onComplete: (errorCode: String?, errorMessage: String?) -> Unit)
}

/** Registry where `iosApp` plugs in its [IosOfflineRegionBridge] at launch. */
object IosOfflineRegionRegistry {
  @Volatile var bridge: IosOfflineRegionBridge? = null
}

/**
 * [OfflineRegionClient] that delegates to the Swift [IosOfflineRegionBridge] backed by Mapbox
 * `TileStore` and `OfflineManager` ([OfflineRegionMode.NATIVE]).
 */
class IosBridgedOfflineRegionClient(
  private val bridge: IosOfflineRegionBridge,
  private val isOnline: () -> Boolean = { true },
) : OfflineRegionClient {
  override val mode: OfflineRegionMode = OfflineRegionMode.NATIVE

  override suspend fun estimate(request: OfflineRegionRequest): OfflineRegionEstimate =
    suspendCancellableCoroutine { continuation ->
      val cancelable =
        bridge.estimate(request.toIosSpec()) { estimate, errorCode, errorMessage ->
          if (!continuation.isActive) return@estimate
          if (estimate != null) {
            continuation.resume(
              OfflineRegionEstimate(
                storageBytes = estimate.storageBytes,
                transferBytes = estimate.transferBytes,
                errorMargin = estimate.errorMargin,
              )
            )
          } else {
            continuation.resumeWithException(toException(errorCode, errorMessage))
          }
        }
      continuation.invokeOnCancellation { cancelable.cancel() }
    }

  override fun download(request: OfflineRegionRequest): Flow<OfflineRegionProgress> = callbackFlow {
    val cancelable =
      bridge.download(
        spec = request.toIosSpec(),
        onProgress = { progress ->
          trySend(
            OfflineRegionProgress(
              completed = progress.completed,
              required = progress.required,
              completedBytes = progress.completedBytes,
            )
          )
        },
        onComplete = { errorCode, errorMessage ->
          if (errorCode == null && errorMessage == null) {
            close()
          } else {
            close(toException(errorCode, errorMessage))
          }
        },
      )
    awaitClose { cancelable.cancel() }
  }

  override suspend fun regionIds(): Set<String> = suspendCancellableCoroutine { continuation ->
    bridge.regionIds { ids, errorCode, errorMessage ->
      if (!continuation.isActive) return@regionIds
      if (ids != null) {
        continuation.resume(ids.toSet())
      } else {
        continuation.resumeWithException(toException(errorCode, errorMessage))
      }
    }
  }

  override suspend fun remove(regionId: String) = suspendCancellableCoroutine { continuation ->
    bridge.remove(regionId) { errorCode, errorMessage ->
      if (!continuation.isActive) return@remove
      if (
        (errorCode == null && errorMessage == null) ||
          errorCode.equals(MapboxOfflineMapping.ERROR_DOES_NOT_EXIST, ignoreCase = true)
      ) {
        continuation.resume(Unit)
      } else {
        continuation.resumeWithException(toException(errorCode, errorMessage))
      }
    }
  }

  private fun OfflineRegionRequest.toIosSpec() =
    IosOfflineRegionSpec(
      regionId = regionId,
      styleUri = MapboxOfflineMapping.styleUri(imageryType),
      minZoom = minZoom,
      maxZoom = maxZoom,
      west = bounds.west,
      south = bounds.south,
      east = bounds.east,
      north = bounds.north,
    )

  private fun toException(errorCode: String?, errorMessage: String?): OfflineRegionException {
    val message = errorMessage?.takeIf { it.isNotBlank() } ?: "Offline map operation failed"
    return OfflineRegionException(
      error = MapboxOfflineMapping.toDomainError(errorCode, message, isOnline()),
      message = message,
    )
  }
}
