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
@file:OptIn(ExperimentalForeignApi::class)

package org.openforis.collectone.app.ui.common

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openforis.collectone.app.domain.repository.ResolvedMediaSource
import platform.AVFoundation.AVAssetImageGenerator
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.play
import platform.AVKit.AVPlayerViewController
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMTimeMake
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.posix.memcpy

actual suspend fun extractVideoThumbnailBytes(source: ResolvedMediaSource): ByteArray? =
  withContext(Dispatchers.Default) {
    val url = resolveNsUrl(source) ?: return@withContext null
    val asset = AVURLAsset.URLAssetWithURL(url, options = null)
    val generator = AVAssetImageGenerator(asset = asset)
    // Honors the track's preferredTransform so portrait videos produce upright thumbnails.
    generator.appliesPreferredTrackTransform = true
    generator.maximumSize = CGSizeMake(MAX_THUMB_EDGE_PX, MAX_THUMB_EDGE_PX)
    val cgImage =
      runCatching {
        generator.copyCGImageAtTime(CMTimeMake(0, 1), actualTime = null, error = null)
      }
        .getOrNull() ?: return@withContext null
    val uiImage = UIImage.imageWithCGImage(cgImage)
    val data = UIImageJPEGRepresentation(uiImage, THUMB_JPEG_QUALITY) ?: return@withContext null
    data.toByteArray()
  }

actual fun playPlatformMedia(source: ResolvedMediaSource): Boolean {
  val url = resolveNsUrl(source) ?: return false
  val presenter = IosMediaCapture.topViewController() ?: return false
  val player = AVPlayer(uRL = url)
  val controller = AVPlayerViewController()
  controller.player = player
  presenter.presentViewController(controller, animated = true) { player.play() }
  return true
}

private fun resolveNsUrl(source: ResolvedMediaSource): NSURL? =
  when {
    !source.localFilePath.isNullOrBlank() -> NSURL.fileURLWithPath(source.localFilePath)
    !source.downloadUrl.isNullOrBlank() -> NSURL.URLWithString(source.downloadUrl)
    else -> null
  }

private fun NSData.toByteArray(): ByteArray {
  val size = length.toInt()
  if (size <= 0) return ByteArray(0)
  val out = ByteArray(size)
  out.usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, length) }
  return out
}

private const val MAX_THUMB_EDGE_PX = 320.0
private const val THUMB_JPEG_QUALITY = 0.85
