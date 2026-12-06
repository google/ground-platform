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
import okio.FileSystem
import okio.Path.Companion.toPath
import org.openforis.collectone.core.forms.media.FileMediaContent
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
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask
import platform.Foundation.writeToURL
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UniformTypeIdentifiers.UTType

/**
 * The files of media capture on iOS: the capture files that the recorder writes to and that photos,
 * videos, and picked files are moved or copied into, each of which becomes the content of an
 * attachment ([FileMediaContent]) without passing through memory, and the type, size, and duration
 * of what was captured. Photos are stored upright, downscaled to `orx:max-pixels`.
 *
 * Capture files are in the app's Application Support directory rather than its temporary one, which
 * the system may empty. A capture file belongs to its attachment, which deletes it when it is
 * discarded or hands it to the device's attachment store when its form is submitted; files left
 * behind by a process that died are deleted by [purge] when the next one first captures.
 */
internal object IosMediaFiles {
  private const val CAPTURE_DIR = "media_capture"
  private const val JPEG_QUALITY = 0.9

  /** Image types every Collect One client displays; photos of other types (HEIC) become JPEG. */
  private val portableImageTypes = setOf("image/jpeg", "image/png")

  private val captureDirectory: String by lazy {
    val directories =
      NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true)
    val parent =
      (directories.firstOrNull() as? String)?.takeIf { it.isNotBlank() }
        ?: NSTemporaryDirectory().trimEnd('/')
    "$parent/$CAPTURE_DIR"
  }

  /** The URL of a new capture file (not yet created) with [extension]. */
  fun newCaptureUrl(extension: String): NSURL {
    NSFileManager.defaultManager.createDirectoryAtPath(
      captureDirectory,
      withIntermediateDirectories = true,
      attributes = null,
      error = null,
    )
    return NSURL.fileURLWithPath("$captureDirectory/capture_${NSUUID().UUIDString}.$extension")
  }

  /**
   * Deletes every capture file. Only before the first capture of a process, when no form can be
   * holding one.
   */
  fun purge() {
    NSFileManager.defaultManager.removeItemAtPath(captureDirectory, error = null)
  }

  /**
   * Turns the file at [url] into a [PickedMediaFile] whose content is a capture file, or returns
   * `null` if it can't be read. The file is moved into the capture directory when [isOurs] (a
   * temporary file the system made for this app, such as a recorded video) and copied otherwise. A
   * photo whose long edge exceeds [maxPixels] (when positive), or of a type other clients can't
   * display, is instead re-encoded as JPEG, upright and downscaled to fit.
   */
  fun import(url: NSURL, maxPixels: Int, isOurs: Boolean): PickedMediaFile? {
    val fileName = url.lastPathComponent ?: "file"
    val mimeType = mimeTypeOf(fileName)
    val kind = MediaCapture.kindForMediaType(mimeType)
    val image =
      if (kind == MediaCaptureKind.PHOTO) UIImage.imageWithContentsOfFile(url.path.orEmpty())
      else null
    // An image iOS can't decode has no size, and is attached as is.
    val size = image?.let { pixelSize(it) }
    if (image != null && size != null && !isPortable(mimeType, size, maxPixels)) {
      val jpeg = encodeJpeg(image, maxPixels, fileName.substringBeforeLast('.') + ".jpg")
      if (jpeg != null && isOurs) delete(url)
      return jpeg
    }
    val captureUrl = intoCaptureFile(url, fileName, isOurs) ?: return null
    val hasPlayback = kind == MediaCaptureKind.VIDEO || kind == MediaCaptureKind.AUDIO
    val playback = if (hasPlayback) playbackOf(captureUrl) else null
    return PickedMediaFile(
      fileName = fileName,
      mimeType = mimeType,
      content = contentOf(captureUrl),
      durationMillis = playback?.durationMillis,
      widthPx = size?.first ?: playback?.widthPx,
      heightPx = size?.second ?: playback?.heightPx,
    )
  }

  /** Whether a photo of [mimeType] and [size] can be attached as it is. */
  private fun isPortable(mimeType: String, size: Pair<Int, Int>, maxPixels: Int): Boolean =
    mimeType in portableImageTypes && fitWithinMaxPixels(size.first, size.second, maxPixels) == size

  /** Moves (when [isOurs]) or copies the file at [url] into a new capture file; null on failure. */
  private fun intoCaptureFile(url: NSURL, fileName: String, isOurs: Boolean): NSURL? {
    val captureUrl = newCaptureUrl(fileName.substringAfterLast('.', "bin").lowercase())
    val files = NSFileManager.defaultManager
    val isInPlace =
      if (isOurs) {
        files.moveItemAtURL(url, toURL = captureUrl, error = null)
      } else {
        files.copyItemAtURL(url, toURL = captureUrl, error = null)
      }
    return captureUrl.takeIf { isInPlace }
  }

  /**
   * Encodes [image] as a JPEG named [fileName] in a new capture file, upright and downscaled so
   * that its long edge fits [maxPixels] (when positive). Returns `null` if it can't be encoded.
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
    val captureUrl = newCaptureUrl("jpg")
    if (!jpeg.writeToURL(captureUrl, atomically = true)) return null
    return PickedMediaFile(
      fileName = fileName,
      mimeType = "image/jpeg",
      content = contentOf(captureUrl),
      durationMillis = null,
      widthPx = targetWidthPx,
      heightPx = targetHeightPx,
    )
  }

  /** The content of an attachment in the capture file at [captureUrl], which it then owns. */
  fun contentOf(captureUrl: NSURL): FileMediaContent =
    FileMediaContent(FileSystem.SYSTEM, captureUrl.path.orEmpty().toPath(), ownsFile = true)

  /** Deletes the file at [url], if it's still there. */
  fun delete(url: NSURL) {
    NSFileManager.defaultManager.removeItemAtURL(url, error = null)
  }

  private class Playback(val durationMillis: Long?, val widthPx: Int?, val heightPx: Int?)

  /** The duration of the audio or video at [url] and the upright frame size of a video. */
  private fun playbackOf(url: NSURL): Playback {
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
    return Playback(
      durationMillis =
        if (seconds.isFinite() && seconds > 0) (seconds * MILLIS_PER_SECOND).toLong() else null,
      widthPx = frame?.first?.takeIf { it > 0 },
      heightPx = frame?.second?.takeIf { it > 0 },
    )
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
 * Records the microphone into the capture file at [url] as AAC audio in an MPEG-4 container
 * (`audio/mp4`), the format Android, iOS, and browsers all play. The file becomes the content of
 * the recording that [stop] returns, and is deleted if there is none. Requires the microphone
 * permission.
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
      IosMediaFiles.delete(url)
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
    val content = IosMediaFiles.contentOf(url)
    if (content.sizeBytes == 0L) {
      content.discard()
      return null
    }
    return PickedMediaFile(
      fileName = "recording.m4a",
      mimeType = "audio/mp4",
      content = content,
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
