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

import kotlin.math.roundToInt
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind
import platform.AVFAudio.AVAudioQualityHigh
import platform.AVFAudio.AVAudioRecorder
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVEncoderAudioQualityKey
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFAudio.setActive
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.naturalSize
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.tracksWithMediaType
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMTimeGetSeconds
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UniformTypeIdentifiers.UTType

/**
 * Reads captured and picked files on iOS into [PickedMediaFile]s with their type, size, and
 * duration, downscaling photos to `orx:max-pixels`.
 */
internal object IosMediaFiles {
  private const val JPEG_QUALITY = 0.9

  /** Image types every Collect One client displays; photos of other types (HEIC) become JPEG. */
  private val portableImageTypes = setOf("image/jpeg", "image/png")

  /**
   * Reads the file at [url], or returns `null` if it can't be read. A photo whose long edge exceeds
   * [maxPixels] (when positive), or of a type other clients can't display, is re-encoded as JPEG,
   * upright and downscaled to fit; any other file is returned byte for byte.
   */
  fun read(url: NSURL, maxPixels: Int): PickedMediaFile? {
    val fileName = url.lastPathComponent ?: "file"
    val mimeType = mimeTypeOf(fileName)
    val bytes = readBytes(url) ?: return null
    return when (MediaCapture.kindForMediaType(mimeType)) {
      MediaCaptureKind.PHOTO -> {
        val image = UIImage.imageWithContentsOfFile(url.path.orEmpty())
        val size = image?.let { pixelSize(it) }
        when {
          // An image type iOS can't decode: attach it as is, of unknown size.
          image == null || size == null ->
            PickedMediaFile(fileName, mimeType, bytes, null, null, null)
          mimeType in portableImageTypes &&
            fitWithinMaxPixels(size.first, size.second, maxPixels) == size ->
            PickedMediaFile(fileName, mimeType, bytes, null, size.first, size.second)
          else -> encodeJpeg(image, maxPixels, fileName.substringBeforeLast('.') + ".jpg")
        }
      }
      MediaCaptureKind.VIDEO,
      MediaCaptureKind.AUDIO -> {
        val asset = AVURLAsset.URLAssetWithURL(url, options = null)
        val seconds = CMTimeGetSeconds(asset.duration)
        val track = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack
        val frame = track?.let {
          // A quarter-turned video (portrait) stores its frames sideways.
          val isTurned = it.preferredTransform.useContents { b != 0.0 }
          it.naturalSize.useContents {
            if (isTurned) height.roundToInt() to width.roundToInt()
            else width.roundToInt() to height.roundToInt()
          }
        }
        PickedMediaFile(
          fileName = fileName,
          mimeType = mimeType,
          bytes = bytes,
          durationMillis =
            if (seconds.isFinite() && seconds > 0) (seconds * MILLIS_PER_SECOND).toLong() else null,
          widthPx = frame?.first?.takeIf { it > 0 },
          heightPx = frame?.second?.takeIf { it > 0 },
        )
      }
      MediaCaptureKind.FILE -> PickedMediaFile(fileName, mimeType, bytes, null, null, null)
    }
  }

  /**
   * Encodes [image] as a JPEG named [fileName], upright and downscaled so that its long edge fits
   * [maxPixels] (when positive). Returns `null` if it can't be encoded.
   */
  fun encodeJpeg(image: UIImage, maxPixels: Int, fileName: String): PickedMediaFile? {
    val (widthPx, heightPx) = pixelSize(image) ?: return null
    val (targetWidthPx, targetHeightPx) = fitWithinMaxPixels(widthPx, heightPx, maxPixels)
    // Drawing applies the image's orientation, so the encoded pixels are upright.
    val targetSize = CGSizeMake(targetWidthPx.toDouble(), targetHeightPx.toDouble())
    UIGraphicsBeginImageContextWithOptions(targetSize, true, 1.0)
    image.drawInRect(CGRectMake(0.0, 0.0, targetWidthPx.toDouble(), targetHeightPx.toDouble()))
    val upright = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    val jpeg = upright?.let { UIImageJPEGRepresentation(it, JPEG_QUALITY) } ?: return null
    return PickedMediaFile(
      fileName = fileName,
      mimeType = "image/jpeg",
      bytes = jpeg.toByteString(),
      durationMillis = null,
      widthPx = targetWidthPx,
      heightPx = targetHeightPx,
    )
  }

  /** Reads the file at [url], or returns `null` if it can't be read. */
  fun readBytes(url: NSURL): ByteString? = NSData.dataWithContentsOfURL(url)?.toByteString()

  /** Deletes the temporary file at [url], if it's still there. */
  fun delete(url: NSURL) {
    NSFileManager.defaultManager.removeItemAtURL(url, error = null)
  }

  /** The upright size of [image] in pixels, or `null` if it's empty. */
  private fun pixelSize(image: UIImage): Pair<Int, Int>? {
    val scale = image.scale
    return image.size
      .useContents { (width * scale).roundToInt() to (height * scale).roundToInt() }
      .takeIf { it.first > 0 && it.second > 0 }
  }

  private fun mimeTypeOf(fileName: String): String =
    UTType.typeWithFilenameExtension(fileName.substringAfterLast('.', "").lowercase())
      ?.preferredMIMEType
      ?: MediaCapture.mimeTypeForFileName(fileName)
      ?: "application/octet-stream"

  private const val MILLIS_PER_SECOND = 1000
}

/**
 * Records the microphone into the file at [url] as AAC audio in an MPEG-4 container (`audio/mp4`),
 * the format Android, iOS, and browsers all play. Requires the microphone permission; deletes the
 * file once the recording is read back or discarded.
 */
internal class IosAudioRecorder(private val url: NSURL) : PlatformAudioRecorder {
  private var recorder: AVAudioRecorder? = null

  override fun start(): Boolean {
    val session = AVAudioSession.sharedInstance()
    val isSessionReady =
      session.setCategory(AVAudioSessionCategoryPlayAndRecord, error = null) &&
        session.setActive(true, error = null)
    if (!isSessionReady) return false
    val settings =
      mapOf<Any?, Any?>(
        AVFormatIDKey to kAudioFormatMPEG4AAC.toLong(),
        AVSampleRateKey to SAMPLE_RATE_HZ,
        AVNumberOfChannelsKey to 1,
        AVEncoderAudioQualityKey to AVAudioQualityHigh,
      )
    val recorder = AVAudioRecorder(uRL = url, settings = settings, error = null)
    if (!recorder.record()) {
      session.setActive(false, error = null)
      return false
    }
    this.recorder = recorder
    return true
  }

  override suspend fun stop(): PickedMediaFile? {
    val recorder = this.recorder ?: return null
    this.recorder = null
    val durationMillis = (recorder.currentTime * MILLIS_PER_SECOND).toLong()
    recorder.stop()
    AVAudioSession.sharedInstance().setActive(false, error = null)
    val bytes = IosMediaFiles.readBytes(url)
    IosMediaFiles.delete(url)
    if (bytes == null || bytes.size == 0) return null
    return PickedMediaFile(
      fileName = "recording.m4a",
      mimeType = "audio/mp4",
      bytes = bytes,
      durationMillis = durationMillis.takeIf { it > 0 },
      widthPx = null,
      heightPx = null,
    )
  }

  override fun cancel() {
    val recorder = this.recorder ?: return
    this.recorder = null
    recorder.stop()
    AVAudioSession.sharedInstance().setActive(false, error = null)
    IosMediaFiles.delete(url)
  }

  private companion object {
    const val SAMPLE_RATE_HZ = 44_100.0
    const val MILLIS_PER_SECOND = 1000
  }
}
