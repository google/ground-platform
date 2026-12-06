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
package org.openforis.collectone.app.ui.common

import kotlin.time.Clock
import okio.ByteString.Companion.decodeBase64
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_media_capture_unavailable
import org.openforis.collectone.core.forms.media.InMemoryMediaContent
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind
import org.openforis.collectone.core.forms.media.MediaContent
import org.openforis.collectone.core.forms.ui.FormUiText
import org.openforis.collectone.core.forms.ui.MediaCaptureHandler
import org.openforis.collectone.core.forms.ui.MediaCaptureRequest
import org.openforis.collectone.core.forms.ui.MediaCaptureResult
import org.openforis.collectone.core.forms.ui.MediaCaptureSource

/**
 * Raw file returned by a platform picker / camera bridge.
 *
 * Its [content] is a file on Android and iOS, where the bridges capture into files and copy picked
 * files without loading them, so a long video never has to fit in memory; and bytes in memory in
 * the browser, whose bridge can pass just strings and numbers across the JS boundary and so hands
 * over base64 (decoded once, in [browserPickResult]). A file the content owns is deleted when the
 * content is discarded, so whoever drops a picked file without attaching it discards its content.
 * [durationMillis] (audio and video) and the pixel size (photos and video) are `null` when the
 * platform didn't report them.
 */
data class PickedMediaFile(
  val fileName: String,
  val mimeType: String,
  val content: MediaContent,
  val durationMillis: Long?,
  val widthPx: Int?,
  val heightPx: Int?,
)

/** Outcome of [openPlatformMediaPicker]. */
sealed interface PlatformPickResult {
  data class Picked(val file: PickedMediaFile) : PlatformPickResult

  data object Cancelled : PlatformPickResult

  /**
   * Capture failed. [message] is English, for logs and hosts that show it as is;
   * [localizedMessage], when the bridge has one (a denied permission, no camera app, ...), is what
   * to show the user instead.
   */
  data class Failed(val message: String, val localizedMessage: FormUiText? = null) :
    PlatformPickResult
}

/**
 * Whether this platform has a real camera / file picker bridge ([openPlatformMediaPicker]): the
 * browser bridge on the web, the activity's capture host on Android, UIKit on iOS.
 */
expect val isPlatformMediaPickerAvailable: Boolean

/**
 * Whether this platform can capture photos, video, and audio in-page with a live preview
 * ([openPlatformLiveCapture]); on the web this means `getUserMedia` + `MediaRecorder` exist.
 */
internal expect val isPlatformLiveCaptureAvailable: Boolean

/**
 * Whether a capture request is better served by the platform's native camera / recorder through
 * [openPlatformMediaPicker] with a `capture` value: HTML Media Capture (`<input type="file"
 * capture>`) on mobile browsers, the system camera and the in-app audio recorder on Android and
 * iOS. On desktop browsers that attribute is ignored and would silently degrade capture to a file
 * picker.
 */
internal expect val platformPrefersFileInputCapture: Boolean

/**
 * Opens the platform camera, recorder, or file picker.
 *
 * @param accept MIME pattern(s) to accept.
 * @param capture `"environment"` / `"user"` to request live capture with the rear / front camera
 *   (or microphone for audio), or `""` to allow picking existing files.
 * @param maxPixels long-edge photo limit (`orx:max-pixels`), or `0` for none.
 */
expect fun openPlatformMediaPicker(
  accept: String,
  capture: String,
  maxPixels: Int,
  onResult: (PlatformPickResult) -> Unit,
)

/**
 * Captures live media in-page with a preview overlay (camera for [MediaCaptureKind.PHOTO] /
 * [MediaCaptureKind.VIDEO], microphone for [MediaCaptureKind.AUDIO]). Never falls back to a file
 * picker.
 *
 * @param facing `"environment"` (rear camera) or `"user"` (front camera).
 * @param maxPixels long-edge photo limit (`orx:max-pixels`), or `0` for none.
 */
internal expect fun openPlatformLiveCapture(
  kind: MediaCaptureKind,
  facing: String,
  maxPixels: Int,
  onResult: (PlatformPickResult) -> Unit,
)

/**
 * What [PlatformMediaCaptureHandler] answers with when the platform has no capture bridge at all:
 * simulated media on the JVM (unit tests, previews) and in browsers without the bridge script
 * (workbenches), and `null` on Android and iOS, where a missing bridge is reported as a failure
 * rather than attaching placeholder bytes to a real record.
 */
internal expect fun defaultMediaCaptureFallback(): MediaCaptureHandler?

/** How [PlatformMediaCaptureHandler] fulfils a [MediaCaptureRequest]; see [chooseCapturePath]. */
enum class CapturePath {
  /**
   * The native camera / recorder: `<input type="file" capture=…>` on mobile browsers, the system
   * camera and the in-app audio recorder on Android and iOS.
   */
  FILE_INPUT_CAPTURE,

  /** In-page `getUserMedia` overlay with a live preview (desktop browsers). */
  LIVE_CAPTURE,

  /** Pick an existing file: `<input type="file">` without `capture`, or the system picker. */
  FILE_PICKER,

  /** Nothing on this platform can satisfy the request; report a failure, never a file picker. */
  UNAVAILABLE,
}

/**
 * Decides how to satisfy a media request without ever degrading a capture request into a file
 * picker (which would let collectors upload existing files on "capture only" questions).
 *
 * | source        | kind              | condition                           | path               |
 * |---------------|-------------------|-------------------------------------|--------------------|
 * | EXISTING_FILE | any               | pickerAvailable                     | FILE_PICKER        |
 * | EXISTING_FILE | any               | !pickerAvailable                    | UNAVAILABLE        |
 * | CAPTURE       | FILE              | always                              | UNAVAILABLE        |
 * | CAPTURE       | photo/video/audio | prefersFileInput && pickerAvailable | FILE_INPUT_CAPTURE |
 * | CAPTURE       | photo/video/audio | otherwise, liveAvailable            | LIVE_CAPTURE       |
 * | CAPTURE       | photo/video/audio | otherwise                           | UNAVAILABLE        |
 */
fun chooseCapturePath(
  source: MediaCaptureSource,
  kind: MediaCaptureKind,
  prefersFileInput: Boolean,
  liveAvailable: Boolean,
  pickerAvailable: Boolean,
): CapturePath =
  when {
    source == MediaCaptureSource.EXISTING_FILE ->
      if (pickerAvailable) CapturePath.FILE_PICKER else CapturePath.UNAVAILABLE
    kind == MediaCaptureKind.FILE -> CapturePath.UNAVAILABLE
    prefersFileInput && pickerAvailable -> CapturePath.FILE_INPUT_CAPTURE
    liveAvailable -> CapturePath.LIVE_CAPTURE
    else -> CapturePath.UNAVAILABLE
  }

/**
 * [MediaCaptureHandler] for the Collect One clients. On the web, capture requests open an in-page
 * live camera / microphone overlay on desktop browsers and the native camera / recorder (HTML Media
 * Capture) on mobile browsers; existing-file requests open a file picker. Capture requests are
 * never degraded to a file picker, so "capture only" questions hold on the web. On Android and iOS,
 * capture requests open the system camera or the in-app audio recorder, and existing-file requests
 * the system photo or document picker.
 *
 * Without any platform bridge it answers with [fallback] if there is one (simulated media, in tests
 * and workbenches only; see [defaultMediaCaptureFallback]) and otherwise fails every request.
 */
class PlatformMediaCaptureHandler(
  private val fallback: MediaCaptureHandler? = defaultMediaCaptureFallback(),
  private val pickerAvailable: Boolean = isPlatformMediaPickerAvailable,
  private val liveAvailable: Boolean = isPlatformLiveCaptureAvailable,
  private val prefersFileInput: Boolean = platformPrefersFileInputCapture,
  /** Names and timestamps new captures. */
  private val clock: Clock = Clock.System,
  /** Opens the file picker or native capture app; [openPlatformMediaPicker] outside tests. */
  private val openPicker:
    (
      accept: String,
      capture: String,
      maxPixels: Int,
      onResult: (PlatformPickResult) -> Unit,
    ) -> Unit =
    ::openPlatformMediaPicker,
  /** Opens the in-page live capture overlay; [openPlatformLiveCapture] outside tests. */
  private val openLiveCapture:
    (
      kind: MediaCaptureKind,
      facing: String,
      maxPixels: Int,
      onResult: (PlatformPickResult) -> Unit,
    ) -> Unit =
    ::openPlatformLiveCapture,
) : MediaCaptureHandler {

  private val usesPlatform: Boolean
    get() = pickerAvailable || liveAvailable

  override val displayName: String =
    when {
      !usesPlatform -> fallback?.displayName.orEmpty()
      prefersFileInput && pickerAvailable ->
        "Uses the device camera or microphone; uploads open the device's file picker."
      liveAvailable ->
        "Captures live with the browser camera or microphone; uploads open a file picker."
      else -> "This browser can't capture media directly; only file uploads are available."
    }

  override fun supports(kind: MediaCaptureKind, source: MediaCaptureSource): Boolean {
    if (!usesPlatform) return fallback?.supports(kind, source) ?: false
    return chooseCapturePath(source, kind, prefersFileInput, liveAvailable, pickerAvailable) !=
      CapturePath.UNAVAILABLE
  }

  override fun launch(request: MediaCaptureRequest, onResult: (MediaCaptureResult) -> Unit) {
    if (!usesPlatform) {
      fallback?.launch(request, onResult)
        ?: onResult(
          MediaCaptureResult.Failed(
            "Media capture isn't available on this device.",
            FormUiText.Resource(Res.string.app_media_capture_unavailable),
          )
        )
      return
    }
    val spec = request.spec
    val facing = if (spec.preferFrontCamera) "user" else "environment"
    val maxPixels = spec.maxPixels ?: 0
    val deliver: (PlatformPickResult) -> Unit = { result ->
      onResult(
        when (result) {
          is PlatformPickResult.Cancelled -> MediaCaptureResult.Cancelled
          is PlatformPickResult.Failed ->
            MediaCaptureResult.Failed(result.message, result.localizedMessage)
          is PlatformPickResult.Picked -> toCaptureResult(request, result.file)
        }
      )
    }
    when (
      chooseCapturePath(request.source, spec.kind, prefersFileInput, liveAvailable, pickerAvailable)
    ) {
      CapturePath.FILE_PICKER -> openPicker(spec.acceptedMediaType, "", maxPixels, deliver)
      CapturePath.FILE_INPUT_CAPTURE ->
        openPicker(spec.acceptedMediaType, facing, maxPixels, deliver)
      CapturePath.LIVE_CAPTURE -> openLiveCapture(spec.kind, facing, maxPixels, deliver)
      CapturePath.UNAVAILABLE ->
        onResult(
          MediaCaptureResult.Failed(
            if (request.source == MediaCaptureSource.CAPTURE) {
              "This browser can't capture a ${spec.kind.noun} directly."
            } else {
              "This browser can't choose a ${spec.kind.noun} from the device."
            }
          )
        )
    }
  }

  private fun toCaptureResult(
    request: MediaCaptureRequest,
    file: PickedMediaFile,
  ): MediaCaptureResult {
    val mimeType = file.mimeType.ifBlank { MediaCapture.mimeTypeForFileName(file.fileName) ?: "" }
    if (!request.spec.accepts(mimeType)) {
      file.content.discard()
      return MediaCaptureResult.Failed(
        "${file.fileName} isn't a ${request.spec.kind.noun} (${mimeType.ifBlank { "unknown type" }})."
      )
    }
    val now = clock.now().toEpochMilliseconds()
    val attachment =
      MediaAttachment(
        // Name by field + capture time rather than the device's file name, which is often a
        // generic `image.jpg` and may collide across questions.
        fileName = MediaCapture.generateFileName(request.fieldPath, mimeType, now),
        mimeType = mimeType,
        content = file.content,
        capturedAtEpochMillis = now,
        durationMillis = file.durationMillis,
        widthPx = file.widthPx,
        heightPx = file.heightPx,
      )
    return MediaCaptureResult.Captured(attachment)
  }
}

/**
 * Converts the flat callback arguments of the browser bridge (`media-capture-bridge.js`) into a
 * [PlatformPickResult]. Unknown numeric metadata arrives as `-1`, and the content as base64, which
 * is decoded here.
 */
fun browserPickResult(
  fileName: String,
  mimeType: String,
  base64: String,
  durationMs: Double,
  widthPx: Double,
  heightPx: Double,
  error: String,
): PlatformPickResult =
  when {
    error.isNotEmpty() -> PlatformPickResult.Failed(error)
    fileName.isEmpty() -> PlatformPickResult.Cancelled
    else ->
      when (val bytes = base64.decodeBase64()) {
        null -> PlatformPickResult.Failed("Couldn't read $fileName.")
        else ->
          PlatformPickResult.Picked(
            PickedMediaFile(
              fileName = fileName,
              mimeType = mimeType,
              content = InMemoryMediaContent(bytes),
              durationMillis = durationMs.takeIf { it >= 0 }?.toLong(),
              widthPx = widthPx.takeIf { it > 0 }?.toInt(),
              heightPx = heightPx.takeIf { it > 0 }?.toInt(),
            )
          )
      }
  }

/**
 * The pixel size a [widthPx] × [heightPx] photo is downscaled to so that its long edge fits
 * [maxPixels] (`orx:max-pixels`), keeping its proportions. A photo that already fits, or any photo
 * when [maxPixels] is `0` (no limit), keeps its size: photos are never upscaled.
 */
fun fitWithinMaxPixels(widthPx: Int, heightPx: Int, maxPixels: Int): Pair<Int, Int> {
  val longEdge = maxOf(widthPx, heightPx)
  if (maxPixels <= 0 || longEdge <= maxPixels) return widthPx to heightPx
  fun scaled(edge: Int) = ((edge.toLong() * maxPixels + longEdge / 2) / longEdge).toInt()
  return scaled(widthPx).coerceAtLeast(1) to scaled(heightPx).coerceAtLeast(1)
}

/**
 * The MIME types and patterns of an `accept` list (`"image/png, image/jpeg"`), for platform pickers
 * that take them one by one. A blank list accepts any file.
 */
fun acceptedMediaTypes(accept: String): List<String> =
  accept
    .split(',')
    .map { it.trim().lowercase() }
    .filter { it.isNotEmpty() }
    .ifEmpty { listOf("*/*") }
