/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openforis.collectone.app.client.places.createThumbnailHttpClient
import org.openforis.collectone.app.client.places.resolveMapboxPublicToken
import org.openforis.collectone.app.client.places.staticimages.MapboxStaticImages
import org.openforis.collectone.app.data.datasource.local.persistence.SurveyThumbnailTileStore
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnail
import org.openforis.collectone.app.domain.repository.SurveyMapThumbnailRepository

/**
 * Loads and LRU-caches Mapbox Static Images snapshots over HTTP for survey card thumbnails.
 *
 * Cache keys are the normalized Mapbox Static Images request URLs, which encode the survey's framed
 * bounds/camera and GeoJSON map feature overlays. Any change to a survey's map features or area
 * produces a new URL and naturally invalidates the previous thumbnail while keeping prior snapshots
 * bounded by [maxCacheEntries]. When [persistentStore] is provided, prefetched thumbnails for
 * downloaded surveys are persisted across sessions and served offline regardless of card
 * dimensions.
 */
class SurveyMapThumbnailRepositoryImpl(
  httpClientProvider: () -> HttpClient? = ::createThumbnailHttpClient,
  tokenProvider: () -> String? = ::resolveMapboxPublicToken,
  private val maxCacheEntries: Int = DEFAULT_MAX_CACHED_TILES,
  private val persistentStore: SurveyThumbnailTileStore? = null,
) : SurveyMapThumbnailRepository {
  private val httpClient: HttpClient? by lazy(httpClientProvider)
  private val cacheMutex = Mutex()
  private val byteCache = LinkedHashMap<String, ByteArray>()
  private val inFlight = HashMap<String, CompletableDeferred<ByteArray?>>()

  /** The public Mapbox access token (`pk.*`) that Mapbox Static Images URLs need, if configured. */
  val mapboxPublicToken: String? by lazy(tokenProvider)

  override fun imageUrl(thumbnail: SurveyThumbnail, widthPx: Int, heightPx: Int): String? =
    mapboxPublicToken
      ?.takeIf { it.isNotBlank() }
      ?.let { token ->
        MapboxStaticImages.url(
          thumbnail,
          accessToken = token,
          widthPx = widthPx,
          heightPx = heightPx,
          includeFeatureOverlay = false,
        )
      }

  override suspend fun prefetchThumbnail(thumbnail: SurveyThumbnail): Boolean {
    val url = imageUrl(thumbnail) ?: return false
    val bytes = fetchTile(url) ?: return false
    val key = canonicalCacheKey(encodeUrlPathBrackets(url))
    runCatching { persistentStore?.put(key, bytes) }
    return true
  }

  override suspend fun fetchTile(url: String): ByteArray? {
    val requestUrl = encodeUrlPathBrackets(url)
    val canonicalKey = canonicalCacheKey(requestUrl)
    val (deferred, isLeader) =
      cacheMutex.withLock {
        byteCache.remove(requestUrl)?.let { hit ->
          byteCache[requestUrl] = hit
          return hit
        }
        val existing = inFlight[requestUrl]
        if (existing != null) {
          existing to false
        } else {
          val created = CompletableDeferred<ByteArray?>()
          inFlight[requestUrl] = created
          created to true
        }
      }
    if (!isLeader) {
      return deferred.await()
    }
    return try {
      val persisted = runCatching { persistentStore?.get(canonicalKey) }.getOrNull()
      val fetched = persisted ?: httpClient?.let { fetchFromNetwork(it, requestUrl) }
      cacheMutex.withLock {
        inFlight.remove(requestUrl)
        if (fetched != null) {
          storeLocked(requestUrl, fetched)
        }
      }
      deferred.complete(fetched)
      fetched
    } catch (e: CancellationException) {
      abandon(requestUrl, deferred)
      throw e
    } catch (_: Throwable) {
      abandon(requestUrl, deferred)
      null
    }
  }

  /**
   * Gives up the fetch of [requestUrl] this caller was leading: callers waiting on [deferred] get
   * `null` and the next caller fetches again. Runs to the end even when the caller was cancelled:
   * waiting for a contended [cacheMutex] would otherwise throw and leave [deferred] in [inFlight]
   * forever, with nobody left to complete it.
   */
  private suspend fun abandon(requestUrl: String, deferred: CompletableDeferred<ByteArray?>) {
    withContext(NonCancellable) { cacheMutex.withLock { inFlight.remove(requestUrl) } }
    deferred.complete(null)
  }

  suspend fun clearCache() {
    cacheMutex.withLock { byteCache.clear() }
  }

  suspend fun cachedTileCount(): Int = cacheMutex.withLock { byteCache.size }

  private suspend fun fetchFromNetwork(client: HttpClient, requestUrl: String): ByteArray? =
    withTimeoutOrNull(IMAGE_FETCH_TIMEOUT_MS) {
      val response = client.get(requestUrl)
      if (!response.status.isSuccess()) return@withTimeoutOrNull null
      response.body<ByteArray>().takeIf { it.isNotEmpty() }
    }

  private fun storeLocked(requestUrl: String, bytes: ByteArray) {
    if (maxCacheEntries <= 0) return
    while (byteCache.size >= maxCacheEntries) {
      val oldestKey = byteCache.keys.firstOrNull() ?: break
      byteCache.remove(oldestKey)
    }
    byteCache[requestUrl] = bytes
  }

  private companion object {
    const val IMAGE_FETCH_TIMEOUT_MS = 8_000L
    const val DEFAULT_MAX_CACHED_TILES = 256

    /**
     * Percent-encodes raw `[` / `]` in the URL path before `?` so bounding-box fallback URLs
     * (`.../static/[w,s,e,n]/...`) parse cleanly across all Ktor platform engines (`NSURL`, `URI`).
     */
    fun encodeUrlPathBrackets(url: String): String {
      val queryIndex = url.indexOf('?')
      val path = if (queryIndex >= 0) url.substring(0, queryIndex) else url
      if ('[' !in path && ']' !in path) return url
      val encodedPath = path.replace("[", "%5B").replace("]", "%5D")
      return if (queryIndex >= 0) encodedPath + url.substring(queryIndex) else encodedPath
    }

    private val STATIC_SIZE_SUFFIX = Regex("""/\d+x\d+(@2x)?$""")

    /**
     * Strips query parameters (such as access tokens) and the trailing `/{w}x{h}` dimension segment
     * so a thumbnail prefetched when downloading a survey hits the offline cache at any card size.
     */
    internal fun canonicalCacheKey(requestUrl: String): String {
      val withoutQuery = requestUrl.substringBefore('?')
      return withoutQuery.replace(STATIC_SIZE_SUFFIX, "/canonical")
    }
  }
}
