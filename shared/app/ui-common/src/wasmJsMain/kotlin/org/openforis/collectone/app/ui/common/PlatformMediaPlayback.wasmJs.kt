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

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import org.openforis.collectone.app.domain.repository.ResolvedMediaSource
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind

@JsFun(
  "() => typeof window !== 'undefined' && !!window.AppMediaCaptureBridge && " +
    "!!window.AppMediaCaptureBridge.extractVideoThumbnail"
)
private external fun jsHasVideoThumbnail(): Boolean

@JsFun(
  "(url, base64, mimeType, callback) => " +
    "window.AppMediaCaptureBridge.extractVideoThumbnail(url, base64, mimeType, callback)"
)
private external fun jsExtractVideoThumbnail(
  url: String,
  base64: String,
  mimeType: String,
  callback: (String) -> Unit,
)

@JsFun(
  "() => typeof window !== 'undefined' && !!window.AppMediaCaptureBridge && " +
    "!!window.AppMediaCaptureBridge.openMediaPlayer"
)
private external fun jsHasMediaPlayer(): Boolean

@JsFun(
  "(kind, title, url, base64, mimeType) => " +
    "window.AppMediaCaptureBridge.openMediaPlayer(kind, title, url, base64, mimeType)"
)
private external fun jsOpenMediaPlayer(
  kind: String,
  title: String,
  url: String,
  base64: String,
  mimeType: String,
): Boolean

actual suspend fun extractVideoThumbnailBytes(source: ResolvedMediaSource): ByteArray? {
  if (!jsHasVideoThumbnail()) return null
  val url = source.downloadUrl.orEmpty()
  val base64 = source.localBytes?.toByteString()?.base64().orEmpty()
  if (url.isEmpty() && base64.isEmpty()) return null
  return suspendCancellableCoroutine { cont ->
    jsExtractVideoThumbnail(url, base64, source.mimeType) { thumbB64 ->
      if (cont.isActive) {
        val bytes = thumbB64.takeIf { it.isNotEmpty() }?.decodeBase64()?.toByteArray()
        cont.resume(bytes)
      }
    }
  }
}

actual fun playPlatformMedia(source: ResolvedMediaSource): Boolean {
  if (!jsHasMediaPlayer()) return false
  val url = source.downloadUrl.orEmpty()
  val base64 = source.localBytes?.toByteString()?.base64().orEmpty()
  if (url.isEmpty() && base64.isEmpty()) return false
  val kind =
    when (MediaCapture.kindForMediaType(source.mimeType)) {
      MediaCaptureKind.AUDIO -> "audio"
      else -> "video"
    }
  return jsOpenMediaPlayer(kind, source.fileName, url, base64, source.mimeType)
}
