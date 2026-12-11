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
package org.openforis.collectone.app.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.painter.Painter
import org.openforis.collectone.app.domain.repository.ResolvedMediaSource
import org.openforis.collectone.app.domain.repository.SubmissionMediaLoader

/**
 * Resolves submission media attachments for thumbnails and playback in history and feature sheets.
 */
val LocalSubmissionMediaLoader =
  staticCompositionLocalOf<SubmissionMediaLoader> { SubmissionMediaLoader.None }

/**
 * In-memory LRU cache of decoded [Painter]s (photo thumbnails and extracted video frames) and
 * resolved [ResolvedMediaSource]s so scrolling history or switching tabs doesn't re-fetch or
 * re-decode media.
 */
class SubmissionMediaCache(private val maxEntries: Int = DEFAULT_MAX_ENTRIES) {
  private val sources = LinkedHashMap<String, ResolvedMediaSource>()
  private val painters = LinkedHashMap<String, Painter>()

  fun getSource(cacheKey: String): ResolvedMediaSource? =
    sources.remove(cacheKey)?.also { sources[cacheKey] = it }

  fun putSource(cacheKey: String, source: ResolvedMediaSource) {
    if (sources.size >= maxEntries) {
      sources.keys.firstOrNull()?.let(sources::remove)
    }
    sources[cacheKey] = source
  }

  fun getPainter(cacheKey: String): Painter? =
    painters.remove(cacheKey)?.also { painters[cacheKey] = it }

  fun putPainter(cacheKey: String, painter: Painter) {
    if (painters.size >= maxEntries) {
      painters.keys.firstOrNull()?.let(painters::remove)
    }
    painters[cacheKey] = painter
  }

  private companion object {
    const val DEFAULT_MAX_ENTRIES = 64
  }
}

/** Session-scoped [SubmissionMediaCache] for decoded thumbnails and resolved media URLs. */
val LocalSubmissionMediaCache = staticCompositionLocalOf { SubmissionMediaCache() }

/**
 * Extracts an upright thumbnail frame (JPEG/PNG bytes) from a video [source], or `null` if a frame
 * cannot be extracted on this platform. Honors container rotation metadata.
 */
expect suspend fun extractVideoThumbnailBytes(source: ResolvedMediaSource): ByteArray?

/**
 * Opens [source] (video or audio) for playback using the platform's native player (HTML5 overlay
 * with `<video>`/`<audio>` on web, `ACTION_VIEW` intent on Android, `AVPlayerViewController` on
 * iOS). Returns `true` if playback was launched.
 */
expect fun playPlatformMedia(source: ResolvedMediaSource): Boolean
