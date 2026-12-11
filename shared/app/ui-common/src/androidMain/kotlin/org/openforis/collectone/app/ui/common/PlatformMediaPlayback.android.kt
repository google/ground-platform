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

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.openforis.collectone.app.domain.repository.ResolvedMediaSource

actual suspend fun extractVideoThumbnailBytes(source: ResolvedMediaSource): ByteArray? =
  withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
      when {
        !source.localFilePath.isNullOrBlank() -> retriever.setDataSource(source.localFilePath)
        !source.downloadUrl.isNullOrBlank() ->
          retriever.setDataSource(source.downloadUrl, emptyMap())
        else -> return@withContext null
      }
      // MediaMetadataRetriever automatically applies METADATA_KEY_VIDEO_ROTATION.
      val frame =
        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          ?: return@withContext null
      val scaled = scaleThumbnail(frame)
      try {
        ByteArrayOutputStream().use { out ->
          if (scaled.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)) {
            out.toByteArray()
          } else {
            null
          }
        }
      } finally {
        if (scaled !== frame) scaled.recycle()
        frame.recycle()
      }
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

actual fun playPlatformMedia(source: ResolvedMediaSource): Boolean {
  val context = AndroidMediaCaptureHost.currentContext ?: return false
  val uri =
    when {
      !source.localFilePath.isNullOrBlank() ->
        runCatching { AndroidMediaFiles.shareableUri(context, File(source.localFilePath)) }
          .getOrNull()
      !source.downloadUrl.isNullOrBlank() -> Uri.parse(source.downloadUrl)
      else -> null
    } ?: return false
  val intent =
    Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, source.mimeType.ifBlank { "*/*" })
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  return runCatching {
      context.startActivity(intent)
      true
    }
    .getOrDefault(false)
}

private fun scaleThumbnail(frame: Bitmap): Bitmap {
  val longEdge = maxOf(frame.width, frame.height)
  if (longEdge <= MAX_THUMB_EDGE_PX) return frame
  val scale = MAX_THUMB_EDGE_PX.toFloat() / longEdge
  val targetW = (frame.width * scale).toInt().coerceAtLeast(1)
  val targetH = (frame.height * scale).toInt().coerceAtLeast(1)
  return Bitmap.createScaledBitmap(frame, targetW, targetH, true)
}

private const val MAX_THUMB_EDGE_PX = 320
private const val THUMB_JPEG_QUALITY = 85
